package no.nav.mulighetsrommet.admin.gjennomforing

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.nel
import arrow.core.nonEmptySetOf
import arrow.core.raise.context.Raise
import arrow.core.raise.context.ensure
import arrow.core.raise.context.ensureNotNull
import arrow.core.raise.either
import arrow.core.right
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import no.nav.mulighetsrommet.admin.AdminDatabase
import no.nav.mulighetsrommet.admin.QueryContext
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkType
import no.nav.mulighetsrommet.admin.navansatt.NavAnsattContext
import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringRequest
import no.nav.mulighetsrommet.admin.personalia.PersonaliaPort
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.admin.totrinnskontroll.toFieldErrors
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1
import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.api.domain.gjennomforing.Enkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplassStatus
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.gjennomforing.utledArtskontokode
import no.nav.mulighetsrommet.api.domain.navansatt.OkonomiAuthorization
import no.nav.mulighetsrommet.api.domain.navansatt.OkonomiAuthorizationError
import no.nav.mulighetsrommet.api.domain.navansatt.OkonomiBeslutningContext
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.opplaring.Utdanningslop
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.Agent
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.NorskIdentHasher
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.tokenprovider.AccessType
import no.nav.mulighetsrommet.tokenprovider.requireAzureAd
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.Validated
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

data class UpsertEnkeltplass(
    val id: UUID,
    val tiltakskode: Tiltakskode,
    val arrangorId: UUID,
    val ansvarligEnhet: NavEnhetNummer,
    val kategorisering: OpplaringKategoriseringRequest?,
    val prismodell: Prismodell,
) {
    sealed interface Prismodell {
        data class Anskaffelse(
            val totalbelop: Int,
        ) : UpsertEnkeltplass.Prismodell

        data class TilskuddTilOpplaering(
            val tilskudd: Map<Opplaeringtilskudd.Kode, Int>,
            val prisbetingelser: String?,
        ) : UpsertEnkeltplass.Prismodell

        data class IngenKostnader(
            val prisbetingelser: String,
        ) : UpsertEnkeltplass.Prismodell
    }
}

data class UpsertArenaEnkeltplass(
    val id: UUID,
    val tiltakskode: Tiltakskode,
    val arrangorId: UUID,
    val status: GjennomforingEnkeltplassStatus,
    val prismodell: UpsertEnkeltplass.Prismodell,
    val ansvarligEnhet: NavEnhetNummer,
    // TODO: fjerne fra modell når feltene ikke lengre trengs for å deles med arena
    val startDato: LocalDate? = null,
    val sluttDato: LocalDate? = null,
    val navn: String? = null,
    val deltidsprosent: Double = 100.0,
    val antallPlasser: Int = 1,
    val arenaTiltaksnummer: Tiltaksnummer? = null,
    val arenaAnsvarligEnhet: String? = null,
)

data class TotrinnskontrollBehandling(
    val id: UUID,
    val behandletAv: NavIdent,
    val begrunnelse: String?,
)

class GjennomforingEnkeltplassService(
    private val db: AdminDatabase,
    private val personaliaPort: PersonaliaPort,
    private val tiltakstyper: TiltakstypeService,
) {
    fun opprettUtkast(utkast: UpsertEnkeltplass, opprettetAv: NavIdent): Validated<Enkeltplass> = db.transaction {
        val enkeltplass = getEnkeltplass(utkast.id)
        if (enkeltplass != null) {
            return@transaction enkeltplass.right()
        }

        upsert(utkast.toUpsert())
            .also { upsertKategorisering(utkast.id, utkast.tiltakskode, utkast.kategorisering) }
            .also { updateFreeTextSearch(it, norskIdent = null) }
            .also { publishTiltaksgjennomforingV2ToKafka(it) }
            .let { logEndring("Opprettet utkast", it.id, opprettetAv) }
            .right()
    }

    fun soktInn(soktInn: UpsertEnkeltplass, behandling: TotrinnskontrollBehandling): Validated<Enkeltplass> = db.transaction {
        val enkeltplass = getEnkeltplass(soktInn.id)

        if (enkeltplass?.okonomi?.status == TotrinnskontrollStatus.GODKJENT) {
            return@transaction enkeltplass.right()
        }

        val gjennomforing = when (enkeltplass) {
            null -> upsert(soktInn.toUpsert())
                .also { upsertKategorisering(soktInn.id, soktInn.tiltakskode, soktInn.kategorisering) }
                .also { updateFreeTextSearch(it, norskIdent = null) }
                .also { publishTiltaksgjennomforingV2ToKafka(it) }

            else -> upsert(soktInn.toUpsert(enkeltplass.gjennomforing))
                .also { upsertKategorisering(soktInn.id, soktInn.tiltakskode, soktInn.kategorisering) }
                .also { publishTiltaksgjennomforingV2ToKafka(it) }
        }

        settOkonomiTilGodkjenning(gjennomforing, behandling, operation = "Deltaker søkt inn").right()
    }

    fun endreInnhold(
        gjennomforingId: UUID,
        kategorisering: OpplaringKategoriseringRequest?,
        behandletAv: NavIdent,
    ): Enkeltplass = db.transaction {
        val enkeltplass = getAndAcquireLock(gjennomforingId)
        upsertKategorisering(
            gjennomforingId,
            enkeltplass.gjennomforing.tiltakstype.tiltakskode,
            kategorisering,
        )
        publishTiltaksgjennomforingV2ToKafka(enkeltplass.gjennomforing)
        logEndring("Innhold endret", gjennomforingId, behandletAv)
    }

    fun endrePrisinformasjon(
        gjennomforingId: UUID,
        prisinformasjon: UpsertEnkeltplass.Prismodell,
        behandling: TotrinnskontrollBehandling,
    ): Validated<Enkeltplass> = db.transaction {
        either {
            if (queries.totrinnskontroll.findById(behandling.id) != null) {
                return@either getEnkeltplassOrError(gjennomforingId)
            }

            val enkeltplass = getAndAcquireLock(gjennomforingId)
            val prismodell = validerPrisinformasjon(prisinformasjon, enkeltplass.gjennomforing.tiltakstype.tiltakskode)
                .getOrElse { return@transaction it.left() }
            val okonomi = ensureNotNull(enkeltplass.okonomi) {
                FieldError.of("Kan ikke endre prismodell før deltaker er søkt inn").nel()
            }

            when (okonomi.status) {
                TotrinnskontrollStatus.TIL_BEHANDLING,
                TotrinnskontrollStatus.SATT_PA_VENT,
                -> {
                    val returnert = okonomi.returner(behandling.behandletAv).mapLeft { it.toFieldErrors() }.bind()
                    queries.totrinnskontroll.upsert(returnert)
                    outbox.publish(returnert)
                    publishPrisinformasjonReturnert(returnert, enkeltplass.gjennomforing.prismodell)
                    return@either endrePrismodell(gjennomforingId, prismodell, behandling)
                }

                TotrinnskontrollStatus.GODKJENT -> {
                    val godkjentPrismodell = enkeltplass.gjennomforing.prismodell
                    val foreslattPrismodell = toPrismodell(godkjentPrismodell.id, prismodell)
                    if (foreslattPrismodell.type != godkjentPrismodell.type) {
                        returnerUgyldigPrisendring(gjennomforingId, behandling, foreslattPrismodell)
                        return@transaction enkeltplass.right()
                    }

                    enkeltplass.prisendring?.let { slettEksisterendePrisendring(it) }
                    val prisendring = upsertPrisendring(gjennomforingId, prismodell, behandling)
                    publishSendtTilBehandling(prisendring.totrinnskontroll, prisendring.prismodell)
                    return@either logEndring(
                        "Prisendring sendt til godkjenning",
                        gjennomforingId,
                        behandling.behandletAv,
                    )
                }

                TotrinnskontrollStatus.RETURNERT -> endrePrismodell(gjennomforingId, prismodell, behandling)
            }
        }
    }

    fun tilbakekallPrisinformasjon(
        gjennomforingId: UUID,
        behandling: TotrinnskontrollBehandling,
    ): Either<TotrinnskontrollError, Enkeltplass> = db.transaction {
        either {
            val enkeltplass = getAndAcquireLock(gjennomforingId)

            val totrinnskontroll = queries.totrinnskontroll.findById(behandling.id)
                ?: return@either enkeltplass

            val returnert = totrinnskontroll.returner(behandling.behandletAv).bind()
            val prismodell = if (returnert.type == TotrinnskontrollType.ENKELTPLASS_PRISENDRING) {
                requireNotNull(enkeltplass.prisendring).prismodell
            } else {
                enkeltplass.gjennomforing.prismodell
            }

            queries.totrinnskontroll.upsert(returnert)
            outbox.publish(returnert)

            if (returnert.type == TotrinnskontrollType.ENKELTPLASS_PRISENDRING) {
                commands.enkeltplassPrisendring.getByGjennomforingId(gjennomforingId)?.let { pending ->
                    commands.enkeltplassPrisendring.deleteByTotrinnskontrollId(pending.totrinnskontrollId)
                    repository.prismodell.deletePrismodell(pending.prismodellId)
                }
            }
            publishPrisinformasjonReturnert(returnert, prismodell)

            logEndring("Prisendring tilbakekalt", gjennomforingId, behandling.behandletAv)
        }
    }

    suspend fun migrerEnkeltplass(
        command: MigrerEnkeltplass,
        context: NavAnsattContext,
    ): Either<MigrerEnkeltplassError, Enkeltplass> {
        if (command.begrunnelse.isBlank()) {
            return MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError("/begrunnelse", "Oppgi begrunnelse")),
            ).left()
        }
        val behandling = TotrinnskontrollBehandling(
            id = UUID.randomUUID(),
            behandletAv = context.navIdent,
            begrunnelse = command.begrunnelse.trim(),
        )

        val norskIdent = hentNorskIdentForMigrering(command.id, context.accessType).getOrElse { return it.left() }

        return db.transaction {
            commands.gjennomforing.acquireLock(command.id)
            migrerFraArena(command.id, command.prismodell, norskIdent)
                .flatMap { gjennomforing ->
                    opprettOgGodkjennOkonomi(gjennomforing, behandling, endring = "Overført fra Arena")
                }
                .mapLeft { MigrerEnkeltplassError.Valideringsfeil(it) }
        }
    }

    suspend fun migrerEnkeltplassTilGodkjenning(
        gjennomforingId: UUID,
        prismodell: UpsertEnkeltplass.Prismodell,
        behandling: TotrinnskontrollBehandling,
    ): Either<MigrerEnkeltplassError, Enkeltplass> {
        val norskIdent = hentNorskIdentForMigrering(gjennomforingId, AccessType.M2M).getOrElse { return it.left() }

        return db.transaction {
            commands.gjennomforing.acquireLock(gjennomforingId)
            migrerFraArena(gjennomforingId, prismodell, norskIdent)
                .map { gjennomforing ->
                    settOkonomiTilGodkjenning(gjennomforing, behandling, operation = "Overført fra Arena")
                }
                .mapLeft { MigrerEnkeltplassError.Valideringsfeil(it) }
        }
    }

    suspend fun updateArenaData(
        id: UUID,
        arenadata: Gjennomforing.ArenaData,
    ): Enkeltplass {
        val (eksisterende, deltaker) = db.session { getEnkeltplassOrError(id) to getDeltaker(id) }
        if (eksisterende.gjennomforing.arena == arenadata) {
            return eksisterende
        }

        // Personalia hentes før transaksjonen fordi kallet er suspend og AdminDatabase.transaction ikke er inline
        val personalia = deltaker?.let { personaliaPort.getPersonaliaAsSystem(it.id) }

        return db.transaction {
            val enkeltplass = getAndAcquireLock(id)
            if (enkeltplass.gjennomforing.arena == arenadata) {
                return@transaction enkeltplass
            }

            val arenaData = SetGjennomforingArenaData(
                id = id,
                tiltaksnummer = arenadata.tiltaksnummer,
                arenaAnsvarligEnhet = arenadata.ansvarligNavEnhet,
            )
            commands.gjennomforing.setArenaData(arenaData)

            getEnkeltplassOrError(id)
                .also { updateFreeTextSearch(it.gjennomforing, personalia?.norskIdent()) }
                .also { publishTiltaksgjennomforingV2ToKafka(it.gjennomforing) }
                .also {
                    logEndring("Oppdatert med tiltaksnummer fra Arena", it.gjennomforing.id, Tiltaksadministrasjon)
                }
        }
    }

    fun updateFromDeltaker(
        deltaker: Deltaker,
        norskIdent: NorskIdent,
    ): Enkeltplass = db.transaction {
        val enkeltplass = getAndAcquireLock(deltaker.gjennomforingId)

        getDeltaker(deltaker.gjennomforingId)?.let { eksisterende ->
            when {
                deltaker.id != eksisterende.id && deltaker.erFeilregistrert() -> return@transaction enkeltplass
                deltaker.id != eksisterende.id -> error("Enkeltplass med id=${deltaker.gjennomforingId} har allerede en annen deltaker")
                deltaker.endretTidspunkt < eksisterende.endretTidspunkt -> return@transaction enkeltplass
            }
        }

        val norskIdent = norskIdent.takeIf { !deltaker.erFeilregistrert() }
        updateFreeTextSearch(enkeltplass.gjennomforing, norskIdent)

        if (!tiltakstyper.erMigrert(enkeltplass.gjennomforing.tiltakstype.tiltakskode)) {
            return@transaction enkeltplass
        }

        val upsert = deltaker.toUpsert(enkeltplass.gjennomforing)
        if (!harEnkeltplassEndringer(upsert, enkeltplass.gjennomforing)) {
            return@transaction enkeltplass
        }

        upsert(upsert)
            .also { publishTiltaksgjennomforingV2ToKafka(it) }
            .also { haandterAvbrytendeStatus(enkeltplass, deltaker.status.type) }
            .let {
                logEndring(endringsloggFraDeltakelse(upsert, enkeltplass.gjennomforing), it.id, Tiltaksadministrasjon)
            }
    }

    fun get(id: UUID): Enkeltplass? = db.session {
        getEnkeltplass(id)
    }

    fun settOkonomiGodkjent(
        id: UUID,
        forventetTotrinnskontrollId: UUID,
        navIdent: NavIdent,
    ): Either<EnkeltplassBeslutningError, Enkeltplass> = db.transaction {
        either {
            val enkeltplass = getAndAcquireLock(id)
            kanBeslutteEnkeltplass(enkeltplass, navIdent)

            val prisendring = enkeltplass.prisendring
            if (prisendring?.totrinnskontroll?.kanBesluttes() == true) {
                if (prisendring.totrinnskontroll.id != forventetTotrinnskontrollId) {
                    ensure(!erPrisendringTrukketTilbake(id, forventetTotrinnskontrollId)) {
                        EnkeltplassBeslutningError.ForslagTrukketTilbake(
                            "Nav-veileder har trukket tilbake forslaget. Det kan ikke lenger godkjennes.",
                        )
                    }
                    raise(
                        EnkeltplassBeslutningError.Valideringsfeil(
                            FieldError.of("Grunnlaget har endret seg siden det ble hentet. Forsøk igjen.").nel(),
                        ),
                    )
                }

                return@either godkjennPrisendring(prisendring, navIdent)
                    .mapLeft(EnkeltplassBeslutningError::Valideringsfeil)
                    .bind()
            }

            val okonomi = ensureNotNull(enkeltplass.okonomi) {
                EnkeltplassBeslutningError.Valideringsfeil(
                    FieldError.of("Økonomi har ikke blitt sendt til godkjenning").nel(),
                )
            }

            if (okonomi.id != forventetTotrinnskontrollId) {
                ensure(!erPrisendringTrukketTilbake(id, forventetTotrinnskontrollId)) {
                    EnkeltplassBeslutningError.ForslagTrukketTilbake(
                        "Nav-veileder har trukket tilbake forslaget. Det kan ikke lenger godkjennes.",
                    )
                }
                raise(
                    EnkeltplassBeslutningError.Valideringsfeil(
                        FieldError.of("Grunnlaget har endret seg siden det ble hentet. Forsøk igjen.").nel(),
                    ),
                )
            }

            settOkonomiGodkjent(
                enkeltplass.gjennomforing,
                okonomi,
                navIdent,
            ).mapLeft(EnkeltplassBeslutningError::Valideringsfeil).bind()
        }
    }

    fun settOkonomiPaVent(
        id: UUID,
        forventetTotrinnskontrollId: UUID,
        navIdent: NavIdent,
        begrunnelse: String?,
    ): Either<EnkeltplassBeslutningError, Enkeltplass> = db.transaction {
        either {
            val enkeltplass = getAndAcquireLock(id)
            kanBeslutteEnkeltplass(enkeltplass, navIdent)

            val prisendring = enkeltplass.prisendring
            if (prisendring?.totrinnskontroll?.kanBesluttes() == true) {
                ensure(prisendring.totrinnskontroll.id == forventetTotrinnskontrollId) {
                    EnkeltplassBeslutningError.Valideringsfeil(
                        FieldError.of("Grunnlaget har endret seg siden det ble hentet. Forsøk igjen.").nel(),
                    )
                }

                return@either settPrisendringPaVent(
                    prisendring,
                    navIdent,
                    begrunnelse,
                ).mapLeft(EnkeltplassBeslutningError::Valideringsfeil)
                    .bind()
            }

            val okonomi = ensureNotNull(enkeltplass.okonomi)
                {
                    EnkeltplassBeslutningError.Valideringsfeil(
                        FieldError.of("Økonomi har ikke blitt sendt til godkjenning").nel(),
                    )
                }

            ensure(okonomi.id == forventetTotrinnskontrollId) {
                EnkeltplassBeslutningError.Valideringsfeil(
                    FieldError.of("Grunnlaget har endret seg siden det ble hentet. Forsøk igjen.").nel(),
                )
            }

            settOkonomiPaVent(enkeltplass.gjennomforing, okonomi, navIdent, begrunnelse)
                .mapLeft(EnkeltplassBeslutningError::Valideringsfeil)
                .bind()
        }
    }

    private fun validerPrisinformasjon(
        prisinformasjon: UpsertEnkeltplass.Prismodell,
        tiltakskode: Tiltakskode,
    ): Validated<UpsertEnkeltplass.Prismodell> = either {
        if (tiltakskode == Tiltakskode.HOYERE_UTDANNING && prisinformasjon is UpsertEnkeltplass.Prismodell.Anskaffelse) {
            return FieldError("/type", "Høyere utdanning kan ikke ha prismodellen anskaffet enkeltplass").nel().left()
        }
        when (prisinformasjon) {
            is UpsertEnkeltplass.Prismodell.Anskaffelse -> {
                val totalbelop = prisinformasjon.totalbelop.takeIf { it > 0 } ?: raise(
                    FieldError.of(
                        "Totalbeløp må være større enn 0",
                        UpsertEnkeltplass.Prismodell.Anskaffelse::totalbelop,
                    ).nel(),
                )
                UpsertEnkeltplass.Prismodell.Anskaffelse(totalbelop)
            }

            is UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering -> {
                prisinformasjon.tilskudd.forEach { (type, belop) ->
                    ensure(belop > 0) {
                        FieldError(
                            "/tilskudd/${type.name}",
                            "Tilskuddsbeløp må være større enn 0",
                        ).nel()
                    }
                }
                prisinformasjon.copy(
                    prisbetingelser = prisinformasjon.prisbetingelser?.trim()?.takeIf { it.isNotEmpty() },
                )
            }

            is UpsertEnkeltplass.Prismodell.IngenKostnader -> {
                val prisbetingelser = prisinformasjon.prisbetingelser.trim().takeIf { it.isNotEmpty() }
                    ?: raise(
                        FieldError.of(
                            "Begrunnelse må fylles ut",
                            UpsertEnkeltplass.Prismodell.IngenKostnader::prisbetingelser,
                        ).nel(),
                    )
                UpsertEnkeltplass.Prismodell.IngenKostnader(prisbetingelser)
            }
        }
    }

    private suspend fun hentNorskIdentForMigrering(
        gjennomforingId: UUID,
        accessType: AccessType,
    ): Either<MigrerEnkeltplassError, NorskIdent> = either {
        val deltakerId = db.session { repository.deltaker.getByGjennomforing(gjennomforingId).singleOrNull()?.id }
        ensureNotNull(deltakerId) {
            MigrerEnkeltplassError.Valideringsfeil(
                listOf(FieldError.of("Gjennomføringen må ha nøyaktig én deltaker")),
            )
        }
        val personalia = when (accessType) {
            AccessType.M2M -> personaliaPort.getPersonaliaAsSystem(deltakerId)
            else -> personaliaPort.getPersonalia(deltakerId, accessType.requireAzureAd())
        }
        ensure(personalia.avvistGrunn == null) {
            MigrerEnkeltplassError.ManglerTilgang(personalia.avvistGrunn!!)
        }
        requireNotNull(personalia.norskIdent())
    }

    private fun QueryContext.migrerFraArena(
        id: UUID,
        prisinformasjon: UpsertEnkeltplass.Prismodell,
        norskIdent: NorskIdent,
    ): Validated<GjennomforingEnkeltplass> = either {
        val gjennomforing = repository.gjennomforing.getGjennomforingOrError(id)
        ensure(gjennomforing is GjennomforingArena) {
            FieldError.of("Gjennomføringen er ikke av typen Arena").nel()
        }

        val prismodell = validerPrisinformasjon(prisinformasjon, gjennomforing.tiltakstype.tiltakskode).bind()
        val kandidat = validerMigreringskandidat(gjennomforing, tiltakstyper).bind()
        val upsert = UpsertArenaEnkeltplass(
            id = gjennomforing.id,
            tiltakskode = gjennomforing.tiltakstype.tiltakskode,
            arrangorId = gjennomforing.arrangor.id,
            navn = gjennomforing.navn,
            status = toGjennomforingEnkeltplassStatus(kandidat.deltaker.status.type),
            startDato = kandidat.deltaker.startDato,
            sluttDato = kandidat.deltaker.sluttDato,
            deltidsprosent = kandidat.deltaker.deltakelsesmengder.lastOrNull()?.deltakelsesprosent?.toDouble() ?: 100.0,
            antallPlasser = gjennomforing.antallPlasser,
            arenaTiltaksnummer = gjennomforing.arena?.tiltaksnummer,
            arenaAnsvarligEnhet = gjennomforing.arena?.ansvarligNavEnhet,
            ansvarligEnhet = kandidat.ansvarligEnhet,
            prismodell = prismodell,
        )
        upsert(upsert)
            .also { updateFreeTextSearch(it, norskIdent) }
            .also { publishTiltaksgjennomforingV2ToKafka(it) }
    }

    private fun endringsloggFraDeltakelse(
        upsert: UpsertArenaEnkeltplass,
        gjennomforing: GjennomforingEnkeltplass,
    ): String {
        val muligeEndringer = listOfNotNull(
            "periode".takeIf { upsert.startDato != gjennomforing.startDato || upsert.sluttDato != gjennomforing.sluttDato },
            "status".takeIf { upsert.status != gjennomforing.status },
            "deltidsprosent".takeIf { upsert.deltidsprosent != gjennomforing.deltidsprosent },
        )
        // Vi er garantert at minst en av disser er forskjellig etter harEnkeltplassEndringer-sjekken,
        // Hvis det ikke lengre er tilfellet, burde man se på dette på nytt
        require(muligeEndringer.isNotEmpty())
        val forsteEndring = muligeEndringer[0].replaceFirstChar { it.uppercase() }
        val endringer = when (muligeEndringer.size) {
            1 -> forsteEndring

            2 -> "$forsteEndring og ${muligeEndringer[1]}"

            else -> {
                val andreEndring = muligeEndringer.drop(1).dropLast(1).joinToString(", ")
                "$forsteEndring, $andreEndring og ${muligeEndringer.last()}"
            }
        }
        return "$endringer er oppdatert på deltakelsen"
    }

    private fun QueryContext.erPrisendringTrukketTilbake(
        gjennomforingId: UUID,
        totrinnskontrollId: UUID,
    ): Boolean {
        val historiskKontroll = queries.totrinnskontroll.findById(totrinnskontrollId) ?: return false
        return historiskKontroll.entityId == gjennomforingId &&
            historiskKontroll.type == TotrinnskontrollType.ENKELTPLASS_PRISENDRING &&
            historiskKontroll.status == TotrinnskontrollStatus.RETURNERT
    }

    context(errors: Raise<EnkeltplassBeslutningError>)
    private fun QueryContext.kanBeslutteEnkeltplass(enkeltplass: Enkeltplass, navIdent: NavIdent) {
        val ansatt = repository.navAnsatt.getOrError(navIdent)
        val kontekst = OkonomiBeslutningContext(
            GjennomforingType.ENKELTPLASS,
            nonEmptySetOf(enkeltplass.gjennomforing.ansvarligEnhet.enhetsnummer),
        )
        OkonomiAuthorization.erOkonomiBeslutter(ansatt, kontekst).onLeft { error ->
            when (error) {
                is OkonomiAuthorizationError.ManglerTilgang -> errors.raise(
                    EnkeltplassBeslutningError.ManglerTilgang("Du mangler tilgang til å beslutte økonomi for enkeltplassen"),
                )

                is OkonomiAuthorizationError.ManglerKontorspesifikkTilgang -> errors.raise(
                    EnkeltplassBeslutningError.ManglerTilgang("Du mangler kontorspesifikk tilgang til å beslutte økonomi for enkeltplassen"),
                )
            }
        }
    }

    private fun QueryContext.getDeltaker(gjennomforingId: UUID): Deltaker? {
        val deltakelser = repository.deltaker.getByGjennomforing(gjennomforingId)
        if (deltakelser.size > 1) {
            error("Enkeltplass med id=$gjennomforingId har ${deltakelser.size} antall deltakere (forventet kun én)")
        }
        return deltakelser.firstOrNull()
    }

    private fun QueryContext.upsert(upsert: UpsertArenaEnkeltplass): GjennomforingEnkeltplass {
        val tiltakstype = tiltakstyper.getByTiltakskode(upsert.tiltakskode)

        val prismodellId = upsertPrismodell(upsert.id, upsert.prismodell)
        val dbo = UpsertGjennomforing(
            type = GjennomforingType.ENKELTPLASS,
            id = upsert.id,
            tiltakskode = tiltakstype.tiltakskode,
            artskontokode = utledArtskontokode(tiltakstype.tiltakskode, GjennomforingOppstartstype.ENKELTPLASS),
            arrangorId = upsert.arrangorId,
            navn = upsert.navn ?: tiltakstype.navn,
            startDato = upsert.startDato,
            sluttDato = upsert.sluttDato,
            status = upsert.status.type,
            deltidsprosent = upsert.deltidsprosent,
            antallPlasser = upsert.antallPlasser,
            oppstart = GjennomforingOppstartstype.ENKELTPLASS,
            pameldingType = GjennomforingPameldingType.TRENGER_GODKJENNING,
            arenaTiltaksnummer = upsert.arenaTiltaksnummer,
            arenaAnsvarligEnhet = upsert.arenaAnsvarligEnhet,
            prismodellId = prismodellId,
            ansvarligEnhet = upsert.ansvarligEnhet,
            avtaleId = null,
        )
        commands.gjennomforing.upsert(dbo)

        return repository.gjennomforing.getGjennomforingEnkeltplassOrError(dbo.id)
    }

    private fun QueryContext.updateFreeTextSearch(
        gjennomforing: GjennomforingEnkeltplass,
        norskIdent: NorskIdent?,
    ) {
        val fts = buildList {
            addAll(listOf(gjennomforing.arrangor.navn))
            addAll(gjennomforing.lopenummer.toFreeTextSearch())
            addAll(gjennomforing.arena?.tiltaksnummer?.toFreeTextSearch().orEmpty())
            addAll(listOfNotNull(norskIdent?.let { NorskIdentHasher.hash(it) }))
            add(gjennomforing.tiltakstype.navn)
        }

        commands.gjennomforing.setFreeTextSearch(gjennomforing.id, fts)
    }

    private fun QueryContext.endrePrismodell(
        gjennomforingId: UUID,
        prismodell: UpsertEnkeltplass.Prismodell,
        behandling: TotrinnskontrollBehandling,
    ): Enkeltplass {
        upsertPrismodell(gjennomforingId, prismodell)

        val oppdatert = repository.gjennomforing.getGjennomforingEnkeltplassOrError(gjennomforingId)
        publishTiltaksgjennomforingV2ToKafka(oppdatert)

        val okonomi = Totrinnskontroll.opprett(
            id = behandling.id,
            entityId = gjennomforingId,
            type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
            behandletAv = behandling.behandletAv,
            behandletBegrunnelse = behandling.begrunnelse,
        )
        queries.totrinnskontroll.upsert(okonomi)
        outbox.publish(okonomi)
        publishSendtTilBehandling(okonomi, oppdatert.prismodell)

        return logEndring("Pris og betalingsbetingelser endret", gjennomforingId, behandling.behandletAv)
    }

    private fun QueryContext.haandterAvbrytendeStatus(
        enkeltplass: Enkeltplass,
        status: DeltakerStatusType,
    ) {
        when (status) {
            DeltakerStatusType.DELTAR,
            DeltakerStatusType.FULLFORT,
            DeltakerStatusType.HAR_SLUTTET,
            DeltakerStatusType.KLADD,
            DeltakerStatusType.PABEGYNT_REGISTRERING,
            DeltakerStatusType.SOKT_INN,
            DeltakerStatusType.UTKAST_TIL_PAMELDING,
            DeltakerStatusType.VENTELISTE,
            DeltakerStatusType.VENTER_PA_OPPSTART,
            DeltakerStatusType.VURDERES,
            DeltakerStatusType.AVBRUTT,
            -> return

            DeltakerStatusType.IKKE_AKTUELL,
            DeltakerStatusType.FEILREGISTRERT,
            DeltakerStatusType.AVBRUTT_UTKAST,
            -> {
                enkeltplass.okonomi
                    ?.takeIf { it.kanBesluttes() }
                    ?.let { okonomi ->
                        okonomi.returner(Tiltaksadministrasjon).fold(
                            { error("Systemet klarte ikke returnere enkeltplass okonomi") },
                            { returnert ->
                                queries.totrinnskontroll.upsert(returnert)
                                outbox.publish(returnert)
                                publishPrisinformasjonReturnert(returnert, enkeltplass.gjennomforing.prismodell)
                            },
                        )
                    }

                enkeltplass.prisendring
                    ?.takeIf { it.totrinnskontroll.kanBesluttes() }
                    ?.let { slettEksisterendePrisendring(it) }
            }
        }
    }

    private fun QueryContext.returnerUgyldigPrisendring(
        gjennomforingId: UUID,
        behandling: TotrinnskontrollBehandling,
        prismodell: Prismodell,
    ) {
        val returnert = Totrinnskontroll.opprett(
            id = behandling.id,
            entityId = gjennomforingId,
            type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
            behandletAv = behandling.behandletAv,
            behandletBegrunnelse = behandling.begrunnelse,
        ).returner(
            besluttetAv = Tiltaksadministrasjon,
            besluttetBegrunnelse = "Kan ikke endre prismodelltype etter at økonomien er godkjent",
        ).getOrElse {
            error("Klarte ikke returnere prisendring med endret prismodelltype")
        }
        queries.totrinnskontroll.upsert(returnert)
        outbox.publish(returnert)
        publishPrisinformasjonReturnert(returnert, prismodell)
    }

    private fun QueryContext.slettEksisterendePrisendring(prisendring: Enkeltplass.Prisendring) {
        val returnert = prisendring.totrinnskontroll.returner(Tiltaksadministrasjon).getOrElse {
            error("Klarte ikke returnere prisendring")
        }
        queries.totrinnskontroll.upsert(returnert)
        outbox.publish(returnert)
        publishPrisinformasjonReturnert(returnert, prisendring.prismodell)

        commands.enkeltplassPrisendring.getByGjennomforingId(prisendring.totrinnskontroll.entityId)?.let { pending ->
            commands.enkeltplassPrisendring.deleteByTotrinnskontrollId(pending.totrinnskontrollId)
            repository.prismodell.deletePrismodell(pending.prismodellId)
        }
    }

    private fun QueryContext.upsertPrisendring(
        gjennomforingId: UUID,
        prismodell: UpsertEnkeltplass.Prismodell,
        behandling: TotrinnskontrollBehandling,
    ): Enkeltplass.Prisendring {
        val prismodellId = UUID.randomUUID()
        val nyPrismodell = toPrismodell(prismodellId, prismodell)
        repository.prismodell.upsert(nyPrismodell)

        val prisendring = Totrinnskontroll.opprett(
            id = behandling.id,
            entityId = gjennomforingId,
            type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
            behandletAv = behandling.behandletAv,
            behandletBegrunnelse = behandling.begrunnelse,
        )
        queries.totrinnskontroll.upsert(prisendring)
        outbox.publish(prisendring)

        commands.enkeltplassPrisendring.insert(
            EnkeltplassPrisendringRef(
                totrinnskontrollId = behandling.id,
                gjennomforingId = gjennomforingId,
                prismodellId = prismodellId,
            ),
        )
        return Enkeltplass.Prisendring(nyPrismodell, prisendring)
    }

    private fun QueryContext.getEnkeltplass(id: UUID): Enkeltplass? {
        return when (val gjennomforing = repository.gjennomforing.getGjennomforing(id)) {
            null -> null

            !is GjennomforingEnkeltplass -> error("Gjennomføring med id=$id er ikke en enkeltplass")

            else -> {
                val okonomi = queries.totrinnskontroll.get(id, TotrinnskontrollType.ENKELTPLASS_OKONOMI)
                val prisendring = commands.enkeltplassPrisendring.getByGjennomforingId(id)?.let {
                    val prismodell = repository.prismodell.getOrError(it.prismodellId)
                    val totrinnskontroll = queries.totrinnskontroll.getById(it.totrinnskontrollId)
                    Enkeltplass.Prisendring(prismodell, totrinnskontroll)
                }
                Enkeltplass(gjennomforing, okonomi, prisendring)
            }
        }
    }

    private fun QueryContext.getEnkeltplassOrError(id: UUID): Enkeltplass {
        return checkNotNull(getEnkeltplass(id))
    }

    private fun QueryContext.getAndAcquireLock(id: UUID): Enkeltplass {
        commands.gjennomforing.acquireLock(id)
        return getEnkeltplassOrError(id)
    }

    private fun QueryContext.logEndring(
        operation: String,
        gjennomforingId: UUID,
        endretAv: Agent,
    ): Enkeltplass {
        val enkeltplass = getEnkeltplassOrError(gjennomforingId)
        queries.endringshistorikk.logEndring(
            EndringshistorikkType.GJENNOMFORING,
            operation,
            endretAv,
            gjennomforingId,
            LocalDateTime.now(),
        ) {
            Json.encodeToJsonElement(enkeltplass.gjennomforing)
        }
        return enkeltplass
    }

    private fun QueryContext.upsertPrismodell(
        gjennomforingId: UUID,
        prismodell: UpsertEnkeltplass.Prismodell,
    ): UUID {
        val prismodellId = queries.gjennomforing.getPrismodell(gjennomforingId)?.id ?: UUID.randomUUID()
        repository.prismodell.upsert(toPrismodell(prismodellId, prismodell))
        return prismodellId
    }

    private fun toPrismodell(id: UUID, prismodell: UpsertEnkeltplass.Prismodell): Prismodell = when (prismodell) {
        is UpsertEnkeltplass.Prismodell.Anskaffelse -> Prismodell.AnskaffetEnkeltplass(
            id = id,
            valuta = Valuta.NOK,
            totalbelop = prismodell.totalbelop.NOK,
        )

        is UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering -> Prismodell.TilskuddTilOpplaering(
            id = id,
            valuta = Valuta.NOK,
            prisbetingelser = prismodell.prisbetingelser,
            tilskudd = prismodell.tilskudd.mapValues { it.value.NOK },
        )

        is UpsertEnkeltplass.Prismodell.IngenKostnader -> Prismodell.IngenKostnader(
            id = id,
            valuta = Valuta.NOK,
            prisbetingelser = prismodell.prisbetingelser,
        )
    }

    private fun QueryContext.upsertKategorisering(
        id: UUID,
        tiltakskode: Tiltakskode,
        kategorisering: OpplaringKategoriseringRequest?,
    ) {
        val kurstyper = queries.opplaering.getKurstyper()
        val kurstypeId = when (tiltakskode) {
            Tiltakskode.STUDIESPESIALISERING,
            -> kurstyper.find { it.kode == Kurstype.Kode.STUDIESPESIALISERING }?.id

            Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
            Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
            -> kurstyper.find { it.kode == Kurstype.Kode.BRANSJE_OG_YRKESRETTET }?.id

            Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            Tiltakskode.GRUPPE_ARBEIDSMARKEDSOPPLAERING,
            -> kategorisering?.kurstypeId

            else -> null
        }
        val opplaringKategorisering = OpplaringKategorisering(
            kurstype = kurstypeId,
            bransje = kategorisering?.bransjeId,
            forerkort = kategorisering?.forerkort?.toSet() ?: emptySet(),
            sertifiseringer = kategorisering?.sertifiseringer ?: emptySet(),
            utdanningslop = kategorisering?.utdanningsprogramId?.let { programId ->
                Utdanningslop(
                    utdanningsprogram = programId,
                    utdanninger = kategorisering.larefag?.toSet() ?: emptySet(),
                )
            },
        )
        queries.opplaering.upsert(id, opplaringKategorisering)
    }

    private fun QueryContext.publishTiltaksgjennomforingV2ToKafka(gjennomforing: GjennomforingEnkeltplass) {
        outbox.publish(gjennomforing.id, TiltaksgjennomforingV2Mapper.fromGjennomforingEnkeltplass(gjennomforing))
    }

    private fun QueryContext.settOkonomiTilGodkjenning(
        gjennomforing: GjennomforingEnkeltplass,
        behandling: TotrinnskontrollBehandling,
        operation: String,
    ): Enkeltplass {
        val totrinnskontroll = Totrinnskontroll.opprett(
            id = behandling.id,
            entityId = gjennomforing.id,
            type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
            behandletAv = behandling.behandletAv,
            behandletBegrunnelse = behandling.begrunnelse,
        )
        queries.totrinnskontroll.upsert(totrinnskontroll)
        outbox.publish(totrinnskontroll)
        publishSendtTilBehandling(totrinnskontroll, gjennomforing.prismodell)
        return logEndring(operation, gjennomforing.id, behandling.behandletAv)
    }

    private fun QueryContext.settOkonomiGodkjent(
        gjennomforing: GjennomforingEnkeltplass,
        okonomi: Totrinnskontroll,
        agent: Agent,
    ): Validated<Enkeltplass> {
        return okonomi.godkjenn(agent).mapLeft { it.toFieldErrors() }.map { godkjent ->
            queries.totrinnskontroll.upsert(godkjent)
            outbox.publish(godkjent)
            publishPrisinformasjonGodkjent(godkjent, gjennomforing.prismodell)
            logEndring("Enkeltplass ble godkjent", gjennomforing.id, agent)
        }
    }

    private fun QueryContext.opprettOgGodkjennOkonomi(
        gjennomforing: GjennomforingEnkeltplass,
        behandling: TotrinnskontrollBehandling,
        endring: String,
    ): Validated<Enkeltplass> {
        return Totrinnskontroll.opprett(
            id = behandling.id,
            entityId = gjennomforing.id,
            type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
            behandletAv = behandling.behandletAv,
            behandletBegrunnelse = behandling.begrunnelse,
        ).godkjenn(Tiltaksadministrasjon).mapLeft { it.toFieldErrors() }.map { godkjent ->
            queries.totrinnskontroll.upsert(godkjent)
            publishPrisinformasjonOpprettet(godkjent, gjennomforing.prismodell)
            logEndring(endring, gjennomforing.id, behandling.behandletAv)
        }
    }

    private fun QueryContext.settOkonomiPaVent(
        gjennomforing: GjennomforingEnkeltplass,
        okonomi: Totrinnskontroll,
        agent: Agent,
        begrunnelse: String?,
    ): Validated<Enkeltplass> {
        return okonomi.settPaVent(agent, begrunnelse).mapLeft { it.toFieldErrors() }.map { paVent ->
            queries.totrinnskontroll.upsert(paVent)
            outbox.publish(paVent)
            publishPrisinformasjonSattPaVent(paVent, gjennomforing.prismodell)
            logEndring("Godkjenning ble satt på vent", gjennomforing.id, agent)
        }
    }

    private fun QueryContext.godkjennPrisendring(
        prisendring: Enkeltplass.Prisendring,
        agent: Agent,
    ): Validated<Enkeltplass> {
        return prisendring.totrinnskontroll.godkjenn(agent).mapLeft { it.toFieldErrors() }.map { godkjent ->
            val gjennomforingId = godkjent.entityId
            queries.totrinnskontroll.upsert(godkjent)
            outbox.publish(godkjent)

            val gammelPrismodellId = queries.gjennomforing.getPrismodell(gjennomforingId)?.id
            commands.gjennomforing.setPrismodellId(gjennomforingId, prisendring.prismodell.id)
            gammelPrismodellId?.let { repository.prismodell.deletePrismodell(it) }
            commands.enkeltplassPrisendring.deleteByTotrinnskontrollId(godkjent.id)

            val oppdatert = repository.gjennomforing.getGjennomforingEnkeltplassOrError(gjennomforingId)
            publishTiltaksgjennomforingV2ToKafka(oppdatert)
            publishPrisinformasjonGodkjent(godkjent, oppdatert.prismodell)
            logEndring("Prisendring ble godkjent", gjennomforingId, agent)
        }
    }

    private fun QueryContext.settPrisendringPaVent(
        prisendring: Enkeltplass.Prisendring,
        agent: Agent,
        begrunnelse: String?,
    ): Validated<Enkeltplass> {
        return prisendring.totrinnskontroll
            .settPaVent(agent, begrunnelse)
            .mapLeft { it.toFieldErrors() }
            .map { paVent ->
                queries.totrinnskontroll.upsert(paVent)
                outbox.publish(paVent)
                publishPrisinformasjonSattPaVent(paVent, prisendring.prismodell)
                logEndring("Prisendring ble satt på vent", paVent.entityId, agent)
            }
    }

    private fun QueryContext.publishSendtTilBehandling(tilBehandling: Totrinnskontroll, prismodell: Prismodell) {
        outbox.publish(
            EnkeltplassHendelseV1.PrisinformasjonTilBehandling(
                hendelseId = UUID.randomUUID(),
                gjennomforingId = tilBehandling.entityId,
                tidspunkt = tilBehandling.behandling.tidspunkt,
                payload = tilBehandling.toInnsendtHendelsePayload(prismodell),
            ),
        )
    }

    private fun QueryContext.publishPrisinformasjonSattPaVent(paVent: Totrinnskontroll, prismodell: Prismodell) {
        outbox.publish(
            EnkeltplassHendelseV1.PrisinformasjonSattPaVent(
                hendelseId = UUID.randomUUID(),
                gjennomforingId = paVent.entityId,
                tidspunkt = requireNotNull(paVent.beslutning).tidspunkt,
                payload = paVent.toBesluttetHendelsePayload(prismodell),
            ),
        )
    }

    private fun QueryContext.publishPrisinformasjonReturnert(returnert: Totrinnskontroll, prismodell: Prismodell) {
        outbox.publish(
            EnkeltplassHendelseV1.PrisinformasjonReturnert(
                hendelseId = UUID.randomUUID(),
                gjennomforingId = returnert.entityId,
                tidspunkt = requireNotNull(returnert.beslutning).tidspunkt,
                payload = returnert.toReturnertHendelsePayload(prismodell),
            ),
        )
    }

    private fun QueryContext.publishPrisinformasjonGodkjent(godkjent: Totrinnskontroll, prismodell: Prismodell) {
        outbox.publish(
            EnkeltplassHendelseV1.PrisinformasjonGodkjent(
                hendelseId = UUID.randomUUID(),
                gjennomforingId = godkjent.entityId,
                tidspunkt = requireNotNull(godkjent.beslutning).tidspunkt,
                payload = godkjent.toBesluttetHendelsePayload(prismodell),
            ),
        )
    }

    private fun QueryContext.publishPrisinformasjonOpprettet(godkjent: Totrinnskontroll, prismodell: Prismodell) {
        outbox.publish(
            EnkeltplassHendelseV1.PrisinformasjonOpprettet(
                hendelseId = UUID.randomUUID(),
                gjennomforingId = godkjent.entityId,
                tidspunkt = requireNotNull(godkjent.beslutning).tidspunkt,
                payload = godkjent.toOpprettetHendelsePayload(prismodell),
            ),
        )
    }
}

private fun UpsertEnkeltplass.toUpsert(gjennomforing: GjennomforingEnkeltplass? = null) = UpsertArenaEnkeltplass(
    id = id,
    tiltakskode = tiltakskode,
    arrangorId = arrangorId,
    ansvarligEnhet = ansvarligEnhet,
    prismodell = prismodell,
    status = gjennomforing?.status ?: GjennomforingEnkeltplassStatus.UtkastTilPamelding,
    startDato = gjennomforing?.startDato,
    sluttDato = gjennomforing?.sluttDato,
    deltidsprosent = gjennomforing?.deltidsprosent ?: 100.0,
    antallPlasser = gjennomforing?.antallPlasser ?: 1,
    navn = gjennomforing?.navn,
    arenaTiltaksnummer = gjennomforing?.arena?.tiltaksnummer,
    arenaAnsvarligEnhet = gjennomforing?.arena?.ansvarligNavEnhet,
)

private fun Deltaker.toUpsert(
    gjennomforing: GjennomforingEnkeltplass,
): UpsertArenaEnkeltplass = UpsertArenaEnkeltplass(
    id = gjennomforing.id,
    tiltakskode = gjennomforing.tiltakstype.tiltakskode,
    arrangorId = gjennomforing.arrangor.id,
    navn = gjennomforing.navn,
    prismodell = toUpsertPrismodell(gjennomforing.prismodell),
    ansvarligEnhet = gjennomforing.ansvarligEnhet.enhetsnummer,
    arenaTiltaksnummer = gjennomforing.arena?.tiltaksnummer,
    arenaAnsvarligEnhet = gjennomforing.arena?.ansvarligNavEnhet,
    antallPlasser = gjennomforing.antallPlasser,
    startDato = startDato,
    sluttDato = sluttDato,
    status = toGjennomforingEnkeltplassStatus(status.type),
    // TODO: nullable i stedet for default 100
    deltidsprosent = deltakelsesmengder.lastOrNull()?.deltakelsesprosent?.toDouble() ?: 100.0,
)

private fun toUpsertPrismodell(prismodell: Prismodell): UpsertEnkeltplass.Prismodell = when (prismodell) {
    is Prismodell.AnskaffetEnkeltplass -> UpsertEnkeltplass.Prismodell.Anskaffelse(prismodell.totalbelop.belop)

    is Prismodell.IngenKostnader -> UpsertEnkeltplass.Prismodell.IngenKostnader(
        prismodell.prisbetingelser,
    )

    is Prismodell.TilskuddTilOpplaering -> UpsertEnkeltplass.Prismodell.TilskuddTilOpplaering(
        prismodell.tilskudd.mapValues { it.value.belop },
        prismodell.prisbetingelser,
    )

    is Prismodell.AnnenAvtaltPris,
    is Prismodell.AnnenAvtaltPrisTilsagnPerDeltaker,
    is Prismodell.AvtaltPrisPerBenyttetPlassPerHeleUke,
    is Prismodell.AvtaltPrisPerBenyttetPlassPerManed,
    is Prismodell.AvtaltPrisPerTimeOppfolgingPerDeltaker,
    is Prismodell.AvtaltPrisPerBenyttetPlassPerUke,
    is Prismodell.FastSatsPerAvtaltPlassPerManed,
    is Prismodell.FastSatsPerBenyttetPlassPerManed,
    -> error("${prismodell.type} er ikke støttet for enkeltplasser")
}

/**
 * Statusen til en enkeltplass speiler statusen til deltakeren som er knyttet til gjennomføringen.
 */
private fun toGjennomforingEnkeltplassStatus(status: DeltakerStatusType): GjennomforingEnkeltplassStatus = when (status) {
    DeltakerStatusType.UTKAST_TIL_PAMELDING -> GjennomforingEnkeltplassStatus.UtkastTilPamelding

    DeltakerStatusType.SOKT_INN -> GjennomforingEnkeltplassStatus.SoktInn

    DeltakerStatusType.VENTER_PA_OPPSTART -> GjennomforingEnkeltplassStatus.VenterPaOppstart

    DeltakerStatusType.DELTAR -> GjennomforingEnkeltplassStatus.Deltar

    DeltakerStatusType.IKKE_AKTUELL -> GjennomforingEnkeltplassStatus.IkkeAktuell

    DeltakerStatusType.FULLFORT -> GjennomforingEnkeltplassStatus.Fullfort

    DeltakerStatusType.AVBRUTT -> GjennomforingEnkeltplassStatus.Avbrutt

    DeltakerStatusType.AVBRUTT_UTKAST -> GjennomforingEnkeltplassStatus.AvbruttUtkast

    DeltakerStatusType.FEILREGISTRERT -> GjennomforingEnkeltplassStatus.Feilregistrert

    DeltakerStatusType.KLADD,
    DeltakerStatusType.PABEGYNT_REGISTRERING,
    DeltakerStatusType.VURDERES,
    DeltakerStatusType.VENTELISTE,
    DeltakerStatusType.HAR_SLUTTET,
    -> error("Forventet ikke deltaker med status $status for enkeltplasser")
}

private fun harEnkeltplassEndringer(
    opprett: UpsertArenaEnkeltplass,
    gjennomforing: GjennomforingEnkeltplass,
): Boolean = opprett != UpsertArenaEnkeltplass(
    id = gjennomforing.id,
    tiltakskode = gjennomforing.tiltakstype.tiltakskode,
    arrangorId = gjennomforing.arrangor.id,
    navn = gjennomforing.navn,
    startDato = gjennomforing.startDato,
    sluttDato = gjennomforing.sluttDato,
    status = gjennomforing.status,
    prismodell = toUpsertPrismodell(gjennomforing.prismodell),
    deltidsprosent = gjennomforing.deltidsprosent,
    antallPlasser = gjennomforing.antallPlasser,
    ansvarligEnhet = gjennomforing.ansvarligEnhet.enhetsnummer,
    arenaTiltaksnummer = gjennomforing.arena?.tiltaksnummer,
    arenaAnsvarligEnhet = gjennomforing.arena?.ansvarligNavEnhet,
)
