package no.nav.mulighetsrommet.api.gjennomforing.kafka

import arrow.core.getOrElse
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import no.nav.common.kafka.consumer.util.deserializer.Deserializers.uuidDeserializer
import no.nav.mulighetsrommet.admin.AdminDatabase
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorIfMissing
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorUseCase
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingEnkeltplassService
import no.nav.mulighetsrommet.admin.gjennomforing.UpsertEnkeltplass
import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringRequest
import no.nav.mulighetsrommet.api.domain.arrangor.Arrangor
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassError
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollBehandling
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError
import no.nav.mulighetsrommet.api.gjennomforing.mapper.KategoriseringMapper
import no.nav.mulighetsrommet.kafka.KafkaTopicConsumer
import no.nav.mulighetsrommet.kafka.serialization.JsonElementDeserializer
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.TiltakstypeEgenskap
import no.nav.mulighetsrommet.serialization.json.JsonIgnoreUnknownKeys
import org.slf4j.LoggerFactory
import java.util.UUID

class GjennomforingRequestKafkaConsumer(
    private val db: AdminDatabase,
    private val arrangorer: SyncArrangorUseCase,
    private val enkeltplasser: GjennomforingEnkeltplassService,
) : KafkaTopicConsumer<UUID, JsonElement>(
    uuidDeserializer(),
    JsonElementDeserializer(),
) {
    private val log = LoggerFactory.getLogger(javaClass)

    override suspend fun consume(key: UUID, message: JsonElement) {
        when (val request = JsonIgnoreUnknownKeys.decodeFromJsonElement<GjennomforingRequest>(message)) {
            is GjennomforingRequest.EnkeltplassUtkast,
            -> handterEnkeltplassUtkast(request)

            is GjennomforingRequest.EnkeltplassSoktInn,
            -> handterEnkeltplassSoktInn(request)

            is GjennomforingRequest.EnkeltplassEndreInnhold,
            -> handterEnkeltplassEndreInnhold(request)

            is GjennomforingRequest.EnkeltplassEndrePrisinformasjon,
            -> handterEnkeltplassEndrePrisinformasjon(request)

            is GjennomforingRequest.EnkeltplassTilbakekallPrisinformasjon,
            -> handterEnkeltplassTilbakekallPrisinformasjon(request)
        }
    }

    private suspend fun handterEnkeltplassUtkast(request: GjennomforingRequest.EnkeltplassUtkast) {
        val (gjennomforingId, payload) = request
        validateTiltakskode(payload.tiltakskode, gjennomforingId)

        val arrangor = getArrangor(payload.organisasjonsnummer)
        val utkast = toCommand(gjennomforingId, arrangor.id, payload, payload.kategorisering?.let(::toKategorisering))
        enkeltplasser.opprettUtkast(utkast, payload.opprettetAv)
            .onLeft { errors -> error("Klarte ikke opprette enkeltplass: $errors") }
    }

    private suspend fun handterEnkeltplassSoktInn(request: GjennomforingRequest.EnkeltplassSoktInn) {
        val (gjennomforingId, totrinnskontroll, payload) = request
        validateTiltakskode(payload.tiltakskode, gjennomforingId)

        val arrangor = getArrangor(payload.organisasjonsnummer)
        val soktInn = toCommand(gjennomforingId, arrangor.id, payload, payload.kategorisering?.let(::toKategorisering))
        val behandling = totrinnskontroll.toBehandling()
        enkeltplasser.soktInn(soktInn, behandling)
            .onLeft { errors -> error("Klarte ikke opprette enkeltplass: $errors") }
    }

    private fun validateTiltakskode(tiltakskode: Tiltakskode, gjennomforingId: UUID) {
        require(tiltakskode.harEgenskap(TiltakstypeEgenskap.STOTTER_ENKELTPLASSER)) {
            "Enkeltplass kan bare opprettes for tiltakstyper med støtte for enkeltplasser, gjennomforingId: $gjennomforingId, tiltakskode: $tiltakskode"
        }
    }

    private suspend fun getArrangor(organisasjonsnummer: Organisasjonsnummer): Arrangor = arrangorer
        .execute(SyncArrangorIfMissing(organisasjonsnummer))
        .getOrElse { error("Klarte ikke hente arrangør fra brreg $it") }
        .also { arrangor ->
            if (arrangor.slettetDato != null) {
                error("Arrangør ${arrangor.organisasjonsnummer} er slettet i brreg")
            }
        }

    private fun handterEnkeltplassEndreInnhold(request: GjennomforingRequest.EnkeltplassEndreInnhold) {
        val gjennomforing = db.session { repository.gjennomforing.getGjennomforing(request.gjennomforingId) }
        when (gjennomforing) {
            is GjennomforingArena -> {
                // TODO: Vurdere en bedre løsning dette
                // Det er ikke mulig å endre innhold på en enkeltplass uten en prismodell og vi hopper derfor over disse meldingene for type ARENA.
                // Enkeltplasser fra Arena har (i hvert fall foreløpig) et tomt kodeverk og en innholdsendring er derfor i praksis en NOOP.
                // En mulig forbedring fra dette unntaket her hadde vært at Komet lot være å sende tomme EndreInnhold-requester, men denne løsningen var raskeste vei til mål.
                log.info("Ignorerer innholdsendring for gjennomføring med id=${request.gjennomforingId} av typen ARENA")
            }

            is GjennomforingEnkeltplass -> enkeltplasser.endreInnhold(
                request.gjennomforingId,
                request.payload?.let(::toKategorisering),
                request.behandletAv,
            )

            else -> error("Gjennomføring med id=${request.gjennomforingId} er ikke en enkeltplass eller et Arena-tiltak")
        }
    }

    private fun toKategorisering(kategorisering: GjennomforingRequest.OpplaringKategorisering): OpplaringKategoriseringRequest {
        val kodeverk = db.session {
            KategoriseringMapper.Kodeverk(
                kurstyper = queries.opplaering.getKurstyper(),
                bransjer = queries.opplaering.getBransjer(),
                forerkort = queries.opplaering.getForerkortKlasser(),
            )
        }
        return KategoriseringMapper.fromKafkaPayload(kategorisering, kodeverk)
    }

    private suspend fun handterEnkeltplassEndrePrisinformasjon(request: GjennomforingRequest.EnkeltplassEndrePrisinformasjon) {
        val gjennomforing = db.session { repository.gjennomforing.getGjennomforing(request.gjennomforingId) }
        val behandling = request.totrinnskontroll.toBehandling()
        val prisinformasjon = toPrismodell(request.payload)
        val result = when (gjennomforing) {
            is GjennomforingArena -> enkeltplasser.migrerEnkeltplassTilGodkjenning(
                request.gjennomforingId,
                prisinformasjon,
                behandling,
            )

            is GjennomforingEnkeltplass -> enkeltplasser.endrePrisinformasjon(
                request.gjennomforingId,
                prisinformasjon,
                behandling,
            )

            else -> error("Gjennomføring med id=${request.gjennomforingId} er ikke en enkeltplass eller et Arena-tiltak")
        }
        result.onLeft { errors ->
            error("Klarte ikke håndtere endring av prisinformasjon: $errors")
        }
    }

    private fun handterEnkeltplassTilbakekallPrisinformasjon(
        request: GjennomforingRequest.EnkeltplassTilbakekallPrisinformasjon,
    ) {
        enkeltplasser.tilbakekallPrisinformasjon(
            gjennomforingId = request.gjennomforingId,
            behandling = request.totrinnskontroll.toBehandling(),
        ).onLeft { feil ->
            val totrinnskontrollFeil = (feil as? EnkeltplassError.Totrinnskontroll)?.error
            if (totrinnskontrollFeil is TotrinnskontrollError.AlleredeBesluttet) {
                log.info("Prisinformasjonen er allerede behandlet: ${totrinnskontrollFeil.status}")
            } else {
                error("Uventet feilscenario ved tilbakekalling av prisinformasjon: $feil")
            }
        }
    }
}

private fun toCommand(
    gjennomforingId: UUID,
    arrangorId: UUID,
    payload: GjennomforingRequest.UpsertEnkeltplass,
    kategorisering: OpplaringKategoriseringRequest?,
) = UpsertEnkeltplass(
    id = gjennomforingId,
    tiltakskode = payload.tiltakskode,
    arrangorId = arrangorId,
    ansvarligEnhet = payload.ansvarligEnhet,
    kategorisering = kategorisering,
    prismodell = toPrismodell(payload.prisinformasjon),
)

private fun toPrismodell(
    prisinformasjon: GjennomforingRequest.EnkeltplassPrisinformasjon,
): UpsertEnkeltplass.Prismodell {
    return when (prisinformasjon) {
        is GjennomforingRequest.EnkeltplassPrisinformasjon.Tilskudd -> UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering(
            tilskudd = prisinformasjon.tilskudd,
            prisbetingelser = prisinformasjon.tilleggsopplysninger,
        )

        is GjennomforingRequest.EnkeltplassPrisinformasjon.Anskaffelse -> UpsertEnkeltplass.Prismodell.Anskaffelse(
            totalbelop = prisinformasjon.pris,
        )

        is GjennomforingRequest.EnkeltplassPrisinformasjon.IngenKostnader -> UpsertEnkeltplass.Prismodell.IngenKostnader(
            prisbetingelser = prisinformasjon.tilleggsopplysninger,
        )
    }
}

private fun GjennomforingRequest.Totrinnskontroll.toBehandling(): TotrinnskontrollBehandling {
    return TotrinnskontrollBehandling(id, behandletAv, begrunnelse)
}
