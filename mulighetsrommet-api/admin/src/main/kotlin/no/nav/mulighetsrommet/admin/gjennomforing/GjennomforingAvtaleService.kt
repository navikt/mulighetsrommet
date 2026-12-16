package no.nav.mulighetsrommet.admin.gjennomforing

import arrow.core.Either
import arrow.core.NonEmptyList
import arrow.core.left
import arrow.core.nel
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import arrow.core.right
import arrow.core.toNonEmptyListOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import no.nav.mulighetsrommet.admin.AdminDatabase
import no.nav.mulighetsrommet.admin.QueryContext
import no.nav.mulighetsrommet.admin.aarsakerbegrunnelse.AarsakerOgBegrunnelseRequest
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.admin.navansatt.service.NavAnsattService
import no.nav.mulighetsrommet.admin.navenhet.validateTilgjengeligeEnheter
import no.nav.mulighetsrommet.api.domain.gjennomforing.AvbrytGjennomforingAarsak
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtale
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleDetaljer
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingAvtaleStatus
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.domain.navansatt.Rolle
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetEgenskap
import no.nav.mulighetsrommet.model.Agent
import no.nav.mulighetsrommet.model.Arena
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.formaterDatoTilEuropeiskDatoformat
import no.nav.mulighetsrommet.validation.FieldError
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class GjennomforingAvtaleService(
    private val db: AdminDatabase,
    private val navAnsattService: NavAnsattService,
) {
    suspend fun create(
        request: GjennomforingRequest,
        navIdent: NavIdent,
        today: LocalDate = LocalDate.now(),
    ): Either<List<FieldError>, GjennomforingAvtale> = either {
        val ctx = db.session {
            ensure(repository.gjennomforing.getGjennomforing(request.id) == null) {
                FieldError.of("Gjennomføringen finnes allerede").nel()
            }
            val avtale = repository.avtale.getOrError(request.avtaleId)
            val arrangor = request.detaljer.arrangorId?.let { queries.arrangor.getById(it) }
            val kategorisering = GjennomforingValidator.Context.Kategorisering(
                kurstyper = queries.opplaering.getKurstyper(),
                bransjer = queries.opplaering.getBransjer(),
                forerkort = queries.opplaering.getForerkortKlasser(),
                innholdElementer = queries.opplaering.getInnholdElementer(),
                utdanninger = queries.opplaering.getUtdanningslop(),
            )
            GjennomforingValidator.Context(today, avtale, kategorisering, arrangor)
        }
        val result = GjennomforingValidator.validateCreateGjennomforing(ctx, request.id, request.detaljer).bind()

        val veilederinfoResult = validateVeilederinfo(request.avtaleId, request.veilederinformasjon).bind()

        db.transaction {
            repository.navEnhet.validateTilgjengeligeEnheter(listOf(result.detaljer.detaljer.ansvarligEnhet), "/ansvarligEnhet").bind()
            commands.gjennomforing.upsert(result.gjennomforing)
            setDetaljer(request.id, result.detaljer, navIdent)
            setVeilederinfo(request.id, veilederinfoResult, request.veilederinformasjon)

            logEndring("Opprettet gjennomføring", request.id, navIdent)
                .also { updateFreeTextSearch(it) }
                .also { publishToKafka(it) }
        }
    }

    fun updateDetaljer(
        id: UUID,
        request: GjennomforingDetaljerRequest,
        navIdent: NavIdent,
        today: LocalDate = LocalDate.now(),
    ): Either<List<FieldError>, GjennomforingAvtale> = either {
        val ctx = db.session {
            val previous = ensureNotNull(getGjennomforingAvtale(id)) {
                FieldError.of("Gjennomføringen finnes ikke").nel()
            }
            val avtale = repository.avtale.getOrError(previous.avtaleId)
            val arrangor = request.arrangorId?.let { queries.arrangor.getById(it) }
            val antallDeltakere = repository.deltaker.getByGjennomforing(id).size
            val kategorisering = GjennomforingValidator.Context.Kategorisering(
                kurstyper = queries.opplaering.getKurstyper(),
                bransjer = queries.opplaering.getBransjer(),
                forerkort = queries.opplaering.getForerkortKlasser(),
                innholdElementer = queries.opplaering.getInnholdElementer(),
                utdanninger = queries.opplaering.getUtdanningslop(),
            )
            GjennomforingValidator.Context(
                today = today,
                avtale = avtale,
                kategorisering = kategorisering,
                arrangor = arrangor,
                previous = GjennomforingValidator.Context.Gjennomforing(
                    arrangorId = previous.arrangor.id,
                    status = previous.status.type,
                    oppstart = previous.oppstart,
                    pameldingType = previous.pameldingType,
                    antallDeltakere = antallDeltakere,
                    harDeltakereEllerTilsagn = antallDeltakere > 0 || queries.gjennomforing.harTilsagn(id),
                    prismodell = previous.prismodell,
                ),
            )
        }
        val result = GjennomforingValidator.validateUpdateDetaljer(ctx, id, request).bind()

        db.transaction {
            repository.navEnhet.validateTilgjengeligeEnheter(listOf(result.detaljer.ansvarligEnhet), "/ansvarligEnhet").bind()
            setDetaljer(id, result, navIdent)

            logEndring("Detaljer redigert", id, navIdent)
                .also { updateFreeTextSearch(it) }
                .also { publishToKafka(it) }
        }
    }

    suspend fun updateVeilederinfo(
        id: UUID,
        request: GjennomforingVeilederinfoRequest,
        navIdent: NavIdent,
    ): Either<List<FieldError>, GjennomforingAvtale> = either {
        val previous = db.session { getGjennomforingAvtale(id) }
            ?: raise(listOf(FieldError.of("Gjennomføringen finnes ikke")))

        val veilederinfoResult = validateVeilederinfo(previous.avtaleId, request).bind()

        db.transaction {
            setVeilederinfo(id, veilederinfoResult, request)

            logEndring("Informasjon for veiledere redigert", id, navIdent)
                .also { publishToKafka(it) }
        }
    }

    fun updateArenaData(id: UUID, arenadata: Gjennomforing.ArenaData): GjennomforingAvtale = db.transaction {
        val previous = getOrError(id)
        if (previous.arena == arenadata) {
            return@transaction previous
        }

        commands.gjennomforing.setArenaData(
            SetGjennomforingArenaData(
                id = id,
                tiltaksnummer = arenadata.tiltaksnummer,
                arenaAnsvarligEnhet = arenadata.ansvarligNavEnhet,
            ),
        )

        val operation = if (previous.arena?.tiltaksnummer == null) {
            "Oppdatert med tiltaksnummer fra Arena"
        } else {
            "Endret i Arena"
        }
        logEndring(operation, id, Arena)
            .also { updateFreeTextSearch(it) }
            .also { publishToKafka(it) }
    }

    fun getGjennomforingAvtale(id: UUID): GjennomforingAvtale? {
        val gjennomforing = db.session { repository.gjennomforing.getGjennomforing(id) } ?: return null
        return when (gjennomforing) {
            is GjennomforingAvtale -> gjennomforing

            is GjennomforingEnkeltplass,
            is GjennomforingArena,
            -> throw IllegalArgumentException("Gjennomføring med id $id er ikke av typen GjennomforingAvtale")
        }
    }

    fun setPublisert(id: UUID, publisert: Boolean, navIdent: NavIdent): Unit = db.transaction {
        commands.gjennomforing.setPublisert(id, publisert)
        val operation = if (publisert) {
            "Tiltak publisert"
        } else {
            "Tiltak avpublisert"
        }
        logEndring(operation, id, navIdent)
    }

    fun setTilgjengeligForArrangorDato(
        id: UUID,
        tilgjengeligForArrangorDato: LocalDate?,
        navIdent: NavIdent,
    ): Either<List<FieldError>, GjennomforingAvtale> = db.transaction {
        val gjennomforing = getOrError(id)

        GjennomforingValidator
            .validateTilgjengeligForArrangorDato(
                tilgjengeligForArrangorDato,
                gjennomforing.startDato,
            )
            .map { dato ->
                commands.gjennomforing.setTilgjengeligForArrangorDato(id, dato)
                val operation = "Endret dato for tilgang til Deltakeroversikten"
                logEndring(operation, id, navIdent).also { publishToKafka(it) }
            }
    }

    fun gjenapneGjennomforing(
        id: UUID,
        nySluttDato: LocalDate,
        navIdent: NavIdent,
        today: LocalDate = LocalDate.now(),
    ): Either<List<FieldError>, GjennomforingAvtale> = db.transaction {
        val gjennomforing = getOrError(id)

        if (gjennomforing.status !is GjennomforingAvtaleStatus.Avsluttet) {
            return@transaction FieldError.of("Gjennomføringen må være avsluttet for å kunne gjenåpnes").nel().left()
        }

        if (nySluttDato.isBefore(today)) {
            return@transaction FieldError.of("Ny sluttdato må være i dag eller i fremtiden").nel().left()
        }

        commands.gjennomforing.setStatus(
            id = id,
            status = GjennomforingStatusType.GJENNOMFORES,
            sluttDato = nySluttDato,
            aarsaker = null,
            forklaring = null,
        )

        logEndring("Gjennomføringen ble gjenåpnet", id, navIdent)
            .also { publishToKafka(it) }
            .right()
    }

    fun avsluttGjennomforing(
        id: UUID,
        avsluttetTidspunkt: LocalDateTime,
        endretAv: Agent,
    ): Either<List<FieldError>, GjennomforingAvtale> = db.transaction {
        val gjennomforing = getOrError(id)

        if (gjennomforing.status !is GjennomforingAvtaleStatus.Gjennomfores) {
            return@transaction FieldError.of("Gjennomføringen må være aktiv for å kunne avsluttes").nel().left()
        }

        val tidspunktForSlutt = gjennomforing.sluttDato?.plusDays(1)?.atStartOfDay()
        if (tidspunktForSlutt == null || avsluttetTidspunkt.isBefore(tidspunktForSlutt)) {
            return@transaction FieldError.of("Gjennomføringen kan ikke avsluttes før sluttdato").nel().left()
        }

        commands.gjennomforing.setStatus(
            id = id,
            status = GjennomforingStatusType.AVSLUTTET,
            sluttDato = null,
            aarsaker = null,
            forklaring = null,
        )
        commands.gjennomforing.setPublisert(id, false)
        commands.gjennomforing.setApentForPamelding(id, false)

        logEndring("Gjennomføringen ble avsluttet", id, endretAv)
            .also { publishToKafka(it) }
            .right()
    }

    fun avbrytGjennomforing(
        id: UUID,
        avbruttAv: Agent,
        sluttDato: LocalDate,
        aarsakerOgBegrunnelse: AarsakerOgBegrunnelseRequest<AvbrytGjennomforingAarsak>,
    ): Either<List<FieldError>, GjennomforingAvtale> = db.transaction {
        val gjennomforing = getOrError(id)

        when (gjennomforing.status) {
            is GjennomforingAvtaleStatus.Gjennomfores -> Unit

            is GjennomforingAvtaleStatus.Avlyst, is GjennomforingAvtaleStatus.Avbrutt ->
                return@transaction FieldError.of("Gjennomføringen er allerede avbrutt").nel().left()

            is GjennomforingAvtaleStatus.Avsluttet ->
                return@transaction FieldError.of("Gjennomføringen er allerede avsluttet").nel().left()
        }

        val (status, nySluttDato) = if (sluttDato.isBefore(gjennomforing.startDato)) {
            GjennomforingStatusType.AVLYST to null
        } else if (gjennomforing.sluttDato == null || sluttDato.isBefore(gjennomforing.sluttDato)) {
            GjennomforingStatusType.AVBRUTT to sluttDato
        } else {
            return@transaction FieldError.of("Ny sluttdato må være før gjeldende sluttdato").nel().left()
        }

        commands.gjennomforing.setStatus(
            id = id,
            status = status,
            sluttDato = nySluttDato,
            aarsaker = aarsakerOgBegrunnelse.aarsaker,
            forklaring = aarsakerOgBegrunnelse.begrunnelse,
        )
        commands.gjennomforing.setPublisert(id, false)
        commands.gjennomforing.setApentForPamelding(id, false)

        logEndring("Gjennomføringen ble avbrutt", id, avbruttAv)
            .also { publishToKafka(it) }
            .right()
    }

    fun setEstimertVentetid(
        id: UUID,
        ventetid: GjennomforingAvtaleDetaljer.EstimertVentetid?,
        navIdent: NavIdent,
    ): Unit = db.transaction {
        commands.gjennomforing.setEstimertVentetid(id, ventetid?.verdi, ventetid?.enhet)

        val operation = if (ventetid != null) {
            "Satte estimert ventetid"
        } else {
            "Fjernet estimert ventetid"
        }
        logEndring(operation, id, navIdent)
    }

    fun setApentForPamelding(id: UUID, apentForPamelding: Boolean, agent: Agent): Unit = db.transaction {
        commands.gjennomforing.setApentForPamelding(id, apentForPamelding)

        val operation = if (apentForPamelding) {
            "Åpnet for påmelding"
        } else {
            "Stengte for påmelding"
        }
        logEndring(operation, id, agent).also { publishToKafka(it) }
    }

    fun setStengtHosArrangor(
        id: UUID,
        periode: Periode,
        beskrivelse: String,
        navIdent: NavIdent,
    ): Either<NonEmptyList<FieldError>, GjennomforingAvtale> = db.transaction {
        return@transaction commands.gjennomforing.setStengtHosArrangor(id, periode, beskrivelse).mapLeft {
            FieldError.of(
                "Perioden kan ikke overlappe med andre perioder",
                SetStengtHosArrangorRequest::periodeStart,
            ).nel()
        }.map {
            val operation = listOf(
                "Registrerte stengt hos arrangør i perioden",
                periode.start.formaterDatoTilEuropeiskDatoformat(),
                "-",
                periode.getLastInclusiveDate().formaterDatoTilEuropeiskDatoformat(),
            ).joinToString(separator = " ")
            logEndring(operation, id, navIdent).also { publishToKafka(it) }
        }
    }

    fun deleteStengtHosArrangor(id: UUID, periodeId: Int, navIdent: NavIdent) = db.transaction {
        commands.gjennomforing.deleteStengtHosArrangor(periodeId)

        logEndring("Fjernet periode med stengt hos arrangør", id, navIdent).also { publishToKafka(it) }
    }

    fun frikobleKontaktpersonFraGjennomforing(
        kontaktpersonId: UUID,
        gjennomforingId: UUID,
        navIdent: NavIdent,
    ): Unit = db.transaction {
        commands.gjennomforing.frikobleKontaktpersonFraGjennomforing(
            kontaktpersonId = kontaktpersonId,
            gjennomforingId = gjennomforingId,
        )

        logEndring("Kontaktperson ble fjernet fra gjennomføringen", gjennomforingId, navIdent)
    }

    fun updateFreeTextSearch(id: UUID) = db.transaction {
        val gjennomforing = repository.gjennomforing.getGjennomforingAvtaleOrError(id)
        updateFreeTextSearch(gjennomforing)
    }

    private suspend fun validateVeilederinfo(
        avtaleId: UUID,
        request: GjennomforingVeilederinfoRequest,
    ): Either<List<FieldError>, GjennomforingValidator.VeilederinfoResult> {
        val avtale = db.session { repository.avtale.getOrError(avtaleId) }
        val kontaktpersoner = db.session {
            request.kontaktpersoner.mapNotNull { repository.navAnsatt.get(it.navIdent) }
        }
        request.kontaktpersoner.forEach {
            navAnsattService.addUserToKontaktpersoner(it.navIdent)
        }
        val tilgjengeligeEnheter = db.session {
            repository.navEnhet.getAll()
                .filter { !it.utilgjengelig && NavEnhetEgenskap.TILGJENGELIG_I_MODIA in it.egenskaper }
                .mapTo(mutableSetOf()) { it.enhetsnummer }
        }
        return GjennomforingValidator.validateVeilederinfo(request, avtale, kontaktpersoner, tilgjengeligeEnheter)
    }

    private fun QueryContext.setDetaljer(
        id: UUID,
        result: GjennomforingValidator.DetaljerResult,
        navIdent: NavIdent,
    ) {
        commands.gjennomforing.updateDetaljer(result.detaljer)
        setAdministratorer(id, result.administratorer, navIdent, result.detaljer.navn)
        commands.gjennomforing.setArrangorKontaktpersoner(id, result.arrangorKontaktpersoner)
        queries.opplaering.upsert(id, result.kategorisering)
    }

    private fun QueryContext.setVeilederinfo(
        id: UUID,
        result: GjennomforingValidator.VeilederinfoResult,
        request: GjennomforingVeilederinfoRequest,
    ) {
        commands.gjennomforing.setNavEnheter(id, result.navEnheter)
        commands.gjennomforing.setRedaksjoneltInnhold(id, request.beskrivelse, request.faneinnhold)
        commands.gjennomforing.setKontaktpersoner(id, result.kontaktpersoner)
    }

    private fun QueryContext.updateFreeTextSearch(gjennomforing: GjennomforingAvtale) {
        val fts = listOf(gjennomforing.navn, gjennomforing.arrangor.navn) +
            gjennomforing.lopenummer.toFreeTextSearch() +
            gjennomforing.arena?.tiltaksnummer?.toFreeTextSearch().orEmpty() +
            gjennomforing.tiltakstype.tiltakskode.gruppe?.tittel.orEmpty() +
            gjennomforing.tiltakstype.navn

        commands.gjennomforing.setFreeTextSearch(gjennomforing.id, fts)
    }

    private fun QueryContext.getOrError(id: UUID): GjennomforingAvtale {
        return repository.gjennomforing.getGjennomforingAvtaleOrError(id)
    }

    private fun QueryContext.setAdministratorer(
        id: UUID,
        administratorer: Set<NavIdent>,
        navIdent: NavIdent,
        navn: String,
    ) {
        val validAdministratorer = administratorer
            .mapNotNull { repository.navAnsatt.get(it) }
            .filter { it.skalSlettesDato == null && it.hasGenerellRolle(Rolle.TILTAKSGJENNOMFORINGER_SKRIV) }
            .mapTo(mutableSetOf()) { it.navIdent }

        val currentAdministratorer = queries.gjennomforing.getAdministratorer(id).orEmpty()
            .map { it.navIdent }
            .toSet()

        commands.gjennomforing.setAdministratorer(id, validAdministratorer)

        val administratorsToNotify = (validAdministratorer - currentAdministratorer - navIdent)
            .toNonEmptyListOrNull()
            ?: return

        commands.notifications.schedule(
            title = "Du har blitt satt som administrator på gjennomføringen \"${navn}\"",
            targets = administratorsToNotify,
            createdAt = Instant.now(),
        )
    }

    private fun QueryContext.logEndring(
        operation: String,
        gjennomforingId: UUID,
        endretAv: Agent,
    ): GjennomforingAvtale {
        val gjennomforing = getOrError(gjennomforingId)
        queries.endringshistorikk.logEndring(
            EndringshistorikkType.GJENNOMFORING,
            operation,
            endretAv,
            gjennomforingId,
            LocalDateTime.now(),
        ) {
            Json.encodeToJsonElement(gjennomforing)
        }
        return gjennomforing
    }

    private fun QueryContext.publishToKafka(gjennomforing: GjennomforingAvtale) {
        val detaljer = queries.gjennomforing.getGjennomforingAvtaleDetaljerOrError(gjennomforing.id)
        val gjennomforingV2 = TiltaksgjennomforingV2Mapper.fromGjennomforingAvtale(gjennomforing, detaljer)
        outbox.publish(gjennomforing.id, gjennomforingV2)
    }
}
