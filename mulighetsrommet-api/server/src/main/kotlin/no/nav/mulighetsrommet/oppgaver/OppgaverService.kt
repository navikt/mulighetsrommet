package no.nav.mulighetsrommet.oppgaver

import arrow.core.getOrElse
import arrow.core.nonEmptySetOf
import arrow.core.toNonEmptySetOrThrow
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingDetaljerService
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingHandling
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.avtale.AvtaleService
import no.nav.mulighetsrommet.api.avtale.api.AvtaleHandling
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsatt
import no.nav.mulighetsrommet.api.domain.navansatt.OkonomiAuthorization
import no.nav.mulighetsrommet.api.domain.navansatt.OkonomiBeslutningContext
import no.nav.mulighetsrommet.api.domain.tiltak.PrismodellType
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.api.utils.DatoUtils.tilNorskLocalDateTime
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Tiltakskode
import org.slf4j.LoggerFactory
import java.util.UUID

class OppgaverService(
    val db: ApiDatabase,
    private val personaliaService: PersonaliaService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun getOppgavetyper(ansatt: NavAnsatt): List<OppgaveTypeDto> {
        val roller = ansatt.roller.map { it.rolle }.toSet()

        return OppgaveType.entries
            .filter { it.roller.intersect(roller).isNotEmpty() }
            .map { OppgaveTypeDto(navn = it.navn, type = it) }
    }

    suspend fun oppgaver(
        oppgavetyper: Set<OppgaveType>,
        tiltakskoder: Set<Tiltakskode>,
        navEnheter: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        val oppgaver = db.transaction {
            buildList {
                if (oppgavetyper.isEmpty() || oppgavetyper.any { it.kategori == Kategori.TILSAGN }) {
                    addAll(
                        tilsagnOppgaver(
                            tiltakskoder = tiltakskoder,
                            kostnadssteder = navEnheter,
                            arrangorer = arrangorer,
                            ansatt = ansatt,
                        ),
                    )
                }
                if (oppgavetyper.isEmpty() || oppgavetyper.any { it.kategori == Kategori.UTBETALING_LINJE }) {
                    addAll(
                        utbetalingLinjeOppgaver(
                            tiltakskoder = tiltakskoder,
                            kostnadssteder = navEnheter,
                            arrangorer = arrangorer,
                            ansatt = ansatt,
                        ),
                    )
                }
                if (oppgavetyper.isEmpty() || oppgavetyper.any { it.kategori == Kategori.UTBETALING }) {
                    addAll(
                        utbetalingBehandlingOppgaver(
                            tiltakskoder = tiltakskoder,
                            kostnadssteder = navEnheter,
                            arrangorer = arrangorer,
                            ansatt = ansatt,
                        ),
                    )
                    addAll(
                        utbetalingManglerTilsangOppgaver(
                            tiltakskoder = tiltakskoder,
                            kostnadssteder = navEnheter,
                            arrangorer = arrangorer,
                            ansatt = ansatt,
                        ),
                    )
                }
                if (oppgavetyper.isEmpty() || oppgavetyper.any { it.kategori == Kategori.AVTALE }) {
                    addAll(
                        avtaleOppgaver(
                            tiltakskoder = tiltakskoder,
                            navEnheter = navEnheter,
                            arrangorer = arrangorer,
                            ansatt = ansatt,
                        ),
                    )
                }
                if (oppgavetyper.isEmpty() || oppgavetyper.any { it.kategori == Kategori.GJENNOMFORING }) {
                    addAll(
                        gjennomforingOppgaver(
                            tiltakskoder = tiltakskoder,
                            navEnheter = navEnheter,
                            arrangorer = arrangorer,
                            ansatt = ansatt,
                        ),
                    )
                }
                if (oppgavetyper.isEmpty() || oppgavetyper.any { it.kategori == Kategori.ENKELTPLASS }) {
                    addAll(
                        enkeltplassOppgaver(
                            tiltakskoder = tiltakskoder,
                            navEnheter = navEnheter,
                            arrangorer = arrangorer,
                            ansatt = ansatt,
                        ),
                    )
                }
                if (oppgavetyper.isEmpty() || oppgavetyper.any { it.kategori == Kategori.TILSKUDDBEHANDLING }) {
                    addAll(
                        tilskuddBehandlingOppgaver(
                            tiltakskoder = tiltakskoder,
                            kostnadssteder = navEnheter,
                            arrangorer = arrangorer,
                            ansatt = ansatt,
                        ),
                    )
                }
            }
        }

        val deltakerManglerTilsagnOppgaver = if (oppgavetyper.isEmpty() || OppgaveType.DELTAKER_MANGLER_TILSAGN in oppgavetyper) {
            deltakerManglerTilsagnOppgaver(
                tiltakskoder = tiltakskoder,
                kostnadssteder = navEnheter,
                arrangorer = arrangorer,
                ansatt = ansatt,
            )
        } else {
            emptyList()
        }

        return (oppgaver + deltakerManglerTilsagnOppgaver)
            .filter { oppgavetyper.isEmpty() || it.type in oppgavetyper }
    }

    private fun QueryContext.tilsagnOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        kostnadssteder: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        return queries.oppgave
            .getTilsagnOppgaveData(arrangorer = arrangorer.ifEmpty { null })
            .asSequence()
            .filter { oppgave ->
                kostnadssteder.isEmpty() || oppgave.kostnadssted.nummer in kostnadssteder
            }
            .filter { tiltakskoder.isEmpty() || it.tiltakstype.tiltakskode in tiltakskoder }
            .mapNotNull { toOppgave(it, ansatt) }
            .toList()
    }

    private fun QueryContext.utbetalingLinjeOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        kostnadssteder: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        return queries.oppgave
            .getUtbetalingLinjeOppgaveData(
                kostnadssteder = kostnadssteder.ifEmpty { null },
                tiltakskoder = tiltakskoder.ifEmpty { null },
                arrangorer = arrangorer.ifEmpty { null },
            )
            .asSequence()
            .mapNotNull { toOppgave(it, ansatt) }
            .toList()
    }

    private suspend fun deltakerManglerTilsagnOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        kostnadssteder: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        val data = db.session {
            queries.oppgave.getDeltakerManglerTilsagnOppgaveData(
                tiltakskoder = tiltakskoder.ifEmpty { null },
                arrangorer = arrangorer.ifEmpty { null },
            )
        }.filter { OkonomiAuthorization.erSaksbehandler(ansatt, it.gjennomforing.type).isRight() }

        val deltakerIds = data
            .filter { it.prismodellType == PrismodellType.TILSAGN_PER_DELTAKER }
            .mapNotNull { it.deltakerId }
            .distinct()
        val oppfolgingsenheter = personaliaService.getOppfolgingsenheter(deltakerIds).getOrElse {
            log.warn("Klarte ikke hente oppfølgingsenheter fra amt-deltaker, bruker ansvarlig enhet. Feil: $it")
            emptyMap()
        }

        return data.asSequence()
            .map { oppgave ->
                val oppfolgingsenhet = oppgave.deltakerId
                    ?.takeIf { oppgave.prismodellType == PrismodellType.TILSAGN_PER_DELTAKER }
                    ?.let { oppfolgingsenheter[it] }
                    ?: return@map oppgave
                oppgave.copy(oppgaveEnhet = OppgaveEnhet(nummer = oppfolgingsenhet.enhetsnummer, navn = oppfolgingsenhet.navn))
            }
            .filter { kostnadssteder.isEmpty() || it.oppgaveEnhet.nummer in kostnadssteder }
            .mapNotNull { toOppgave(it, ansatt) }
            .toList()
    }

    private fun QueryContext.utbetalingBehandlingOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        kostnadssteder: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        return queries.oppgave
            .getUtbetalingBehandlingOppgaveData(
                tiltakskoder = tiltakskoder.ifEmpty { null },
                arrangorer = arrangorer.ifEmpty { null },
            )
            .asSequence()
            .filter { utbetaling ->
                byKostnadssted(
                    utbetaling.kostnadssteder + utbetaling.ansvarligEnhet.nummer,
                    kostnadssteder,
                )
            }
            .mapNotNull { toOppgave(it, ansatt) }
            .toList()
    }

    private fun QueryContext.utbetalingManglerTilsangOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        kostnadssteder: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        return queries.oppgave
            .getUtbetalingManglerTilsagnOppgaveData(
                tiltakskoder = tiltakskoder.ifEmpty { null },
                arrangorer = arrangorer.ifEmpty { null },
            )
            .asSequence()
            .filter { utbetaling -> byKostnadssted(utbetaling.gjennomforingNavEnheter, kostnadssteder) }
            .mapNotNull { toOppgave(it, ansatt) }
            .toList()
    }

    private fun QueryContext.avtaleOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        navEnheter: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        return queries.oppgave
            .getAvtaleManglerAdministratorOppgaveData(tiltakskoder, navEnheter, arrangorer.ifEmpty { null })
            .mapNotNull { it.toOppgave(ansatt) }
    }

    private fun QueryContext.gjennomforingOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        navEnheter: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        return queries.oppgave
            .getGjennomforingManglerAdministratorOppgaveData(tiltakskoder, navEnheter, arrangorer.ifEmpty { null })
            .mapNotNull { it.toOppgave(ansatt) }
    }

    private fun QueryContext.enkeltplassOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        navEnheter: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        val tilGodkjenning = queries.oppgave
            .getEnkeltplassOppgaveData(
                tiltakskoder = tiltakskoder.ifEmpty { null },
                navEnheter = navEnheter.ifEmpty { null },
                arrangorer = arrangorer.ifEmpty { null },
            )
            .mapNotNull { it.toOppgave(ansatt) }

        val sattPaVent = queries.oppgave
            .getEnkeltplassSattPaVentOppgaveData(
                tiltakskoder = tiltakskoder.ifEmpty { null },
                navEnheter = navEnheter.ifEmpty { null },
                arrangorer = arrangorer.ifEmpty { null },
            )
            .mapNotNull { it.toOppgave(ansatt) }

        return tilGodkjenning + sattPaVent
    }

    private fun QueryContext.tilskuddBehandlingOppgaver(
        tiltakskoder: Set<Tiltakskode>,
        kostnadssteder: Set<NavEnhetNummer>,
        arrangorer: Set<UUID>,
        ansatt: NavAnsatt,
    ): List<Oppgave> {
        return queries.oppgave
            .getTilskuddBehandlingOppgaveData(
                tiltakskoder = tiltakskoder.ifEmpty { null },
                kostnadssteder = kostnadssteder.ifEmpty { null },
                arrangorer = arrangorer.ifEmpty { null },
            )
            .mapNotNull { toTilskuddBehandlingOppgave(it, ansatt) }
    }

    private fun byKostnadssted(
        kostnadssteder: List<NavEnhetNummer>,
        kostnadsstedFilter: Set<NavEnhetNummer>,
    ): Boolean = when {
        kostnadsstedFilter.isEmpty() -> true

        else -> {
            kostnadssteder.isEmpty() || kostnadssteder.any { it in kostnadsstedFilter }
        }
    }
}

private fun QueryContext.toOppgave(data: TilsagnOppgaveData, ansatt: NavAnsatt): Oppgave? {
    val tiltakstype = OppgaveTiltakstype(
        tiltakskode = data.tiltakstype.tiltakskode,
        navn = data.tiltakstype.navn,
    )

    val link = OppgaveLink(
        linkText = "Se tilsagn",
        link = "/gjennomforinger/${data.gjennomforing.id}/tilsagn/${data.id}",
    )

    val opprettelse = queries.totrinnskontroll.getOrError(data.id, TotrinnskontrollType.TILSAGN_OPPRETTELSE)
    val annullering = queries.totrinnskontroll.get(data.id, TotrinnskontrollType.TILSAGN_ANNULLERING)
    val tilOppgjor = queries.totrinnskontroll.get(data.id, TotrinnskontrollType.TILSAGN_OPPGJOR)

    val erBeslutter = OkonomiAuthorization.erBeslutterTilsagn(
        ansatt,
        OkonomiBeslutningContext(
            data.gjennomforing.type,
            nonEmptySetOf(data.kostnadssted.nummer),
        ),
    ).isRight()
    val title = getOkonomiOppgaveTitle(data.tiltakstype, data.gjennomforing)
    return when (data.status) {
        TilsagnStatus.TIL_GODKJENNING -> {
            Oppgave(
                id = data.id,
                type = OppgaveType.TILSAGN_TIL_GODKJENNING,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.TILSAGN_TIL_GODKJENNING.navn,
                enheter = listOf(data.kostnadssted),
                title = title,
                description = "Tilsagnet ${data.bestillingsnummer} er sendt til godkjenning",
                tiltakstype = tiltakstype,
                link = link,
                createdAt = opprettelse.behandling.tidspunkt.tilNorskLocalDateTime(),
                arrangor = data.arrangor,
            ).takeIf {
                erBeslutter && opprettelse.behandling.utfortAv != ansatt.navIdent
            }
        }

        TilsagnStatus.RETURNERT -> {
            val besluttetTidspunkt = requireNotNull(opprettelse.beslutning).tidspunkt
            Oppgave(
                id = data.id,
                type = OppgaveType.TILSAGN_RETURNERT,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.TILSAGN_RETURNERT.navn,
                enheter = listOf(data.kostnadssted),
                title = title,
                description = "Tilsagnet ${data.bestillingsnummer} er returnert",
                tiltakstype = tiltakstype,
                link = link,
                createdAt = besluttetTidspunkt.tilNorskLocalDateTime(),
                arrangor = data.arrangor,
            ).takeIf {
                OkonomiAuthorization.erSaksbehandler(ansatt, data.gjennomforing.type).isRight()
            }
        }

        TilsagnStatus.TIL_ANNULLERING -> {
            requireNotNull(annullering)
            Oppgave(
                id = data.id,
                type = OppgaveType.TILSAGN_TIL_ANNULLERING,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.TILSAGN_TIL_ANNULLERING.navn,
                enheter = listOf(data.kostnadssted),
                title = title,
                description = "Tilsagnet ${data.bestillingsnummer} er sendt til annullering",
                tiltakstype = tiltakstype,
                link = link,
                createdAt = annullering.behandling.tidspunkt.tilNorskLocalDateTime(),
                arrangor = data.arrangor,
            ).takeIf {
                erBeslutter && annullering.behandling.utfortAv != ansatt.navIdent
            }
        }

        TilsagnStatus.TIL_OPPGJOR -> {
            requireNotNull(tilOppgjor)
            Oppgave(
                id = data.id,
                type = OppgaveType.TILSAGN_TIL_OPPGJOR,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.TILSAGN_TIL_OPPGJOR.navn,
                enheter = listOf(data.kostnadssted),
                title = title,
                description = "Tilsagnet ${data.bestillingsnummer} er klar til oppgjør",
                tiltakstype = tiltakstype,
                link = link,
                createdAt = tilOppgjor.behandling.tidspunkt.tilNorskLocalDateTime(),
                arrangor = data.arrangor,
            ).takeIf {
                erBeslutter && tilOppgjor.behandling.utfortAv != ansatt.navIdent
            }
        }

        TilsagnStatus.ANNULLERT, TilsagnStatus.GODKJENT, TilsagnStatus.OPPGJORT -> null
    }
}

private fun toOppgave(data: UtbetalingLinjeOppgaveData, ansatt: NavAnsatt): Oppgave? {
    val link = OppgaveLink(
        linkText = "Se utbetaling",
        link = "/gjennomforinger/${data.gjennomforing.id}/utbetalinger/${data.utbetalingId}",
    )

    return when (data.status) {
        UtbetalingLinjeStatus.TIL_GODKJENNING -> {
            Oppgave(
                id = data.id,
                type = OppgaveType.UTBETALING_TIL_GODKJENNING,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.UTBETALING_TIL_GODKJENNING.navn,
                enheter = listOf(data.kostnadssted),
                title = getOkonomiOppgaveTitle(data.tiltakstype, data.gjennomforing),
                description = "Utbetaling for perioden ${data.periode.formatPeriode()} er klar til godkjenning",
                tiltakstype = data.tiltakstype,
                link = link,
                createdAt = data.opprettelse.behandletTidspunkt,
                arrangor = data.arrangor,
            ).takeIf {
                val erAttestant = OkonomiAuthorization.erAttestantUtbetaling(
                    ansatt,
                    OkonomiBeslutningContext(
                        data.gjennomforing.type,
                        nonEmptySetOf(data.kostnadssted.nummer),
                    ),
                ).isRight()

                erAttestant && data.opprettelse.behandletAv != ansatt.navIdent
            }
        }

        UtbetalingLinjeStatus.RETURNERT -> {
            Oppgave(
                id = data.id,
                type = OppgaveType.UTBETALING_RETURNERT,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.UTBETALING_RETURNERT.navn,
                enheter = listOf(data.kostnadssted),
                title = getOkonomiOppgaveTitle(data.tiltakstype, data.gjennomforing),
                description = "Utbetaling for perioden ${data.periode.formatPeriode()} er returnert",
                tiltakstype = data.tiltakstype,
                link = link,
                createdAt = requireNotNull(data.opprettelse.besluttetTidspunkt),
                arrangor = data.arrangor,
            ).takeIf {
                OkonomiAuthorization.erSaksbehandler(ansatt, data.gjennomforing.type).isRight()
            }
        }

        else -> null
    }
}

private fun toOppgave(data: UtbetalingBehandlingOppgaveData, ansatt: NavAnsatt): Oppgave? {
    return when (data.status) {
        UtbetalingStatusType.GENERERT,
        UtbetalingStatusType.RETURNERT,
        UtbetalingStatusType.TIL_GODKJENNING,
        UtbetalingStatusType.FERDIG_BEHANDLET,
        UtbetalingStatusType.DELVIS_UTBETALT,
        UtbetalingStatusType.UTBETALT,
        UtbetalingStatusType.AVBRUTT,
        -> null

        UtbetalingStatusType.TIL_AVBRYTELSE ->
            tilAvbrytelseOppgave(data, ansatt)

        UtbetalingStatusType.TIL_BEHANDLING ->
            Oppgave(
                id = data.id,
                type = OppgaveType.UTBETALING_TIL_BEHANDLING,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.UTBETALING_TIL_BEHANDLING.navn,
                enheter = data.arrangorValgtTilsagnKostnadssted,
                title = getOkonomiOppgaveTitle(data.tiltakstype, data.gjennomforing),
                description = "Utbetaling for perioden ${data.periode.formatPeriode()} er klar til behandling",
                tiltakstype = data.tiltakstype,
                link = OppgaveLink(
                    linkText = "Se utbetaling",
                    link = "/gjennomforinger/${data.gjennomforing.id}/utbetalinger/${data.id}",
                ),
                createdAt = data.godkjentAvArrangorTidspunkt ?: data.createdAt,
                arrangor = data.arrangor,
            ).takeIf {
                OkonomiAuthorization.erSaksbehandler(ansatt, data.gjennomforing.type).isRight()
            }
    }
}

private fun toOppgave(data: UtbetalingManglerTilsagnOppgaveData, ansatt: NavAnsatt) = Oppgave(
    id = data.id,
    type = OppgaveType.UTBETALING_MANGLER_TILSAGN,
    tags = data.gjennomforing.toOppgaveTags(),
    navn = OppgaveType.UTBETALING_MANGLER_TILSAGN.navn,
    enheter = emptyList(),
    title = getOkonomiOppgaveTitle(data.tiltakstype, data.gjennomforing),
    description = "Utbetaling for perioden ${data.periode.formatPeriode()} mangler tilsagn",
    tiltakstype = data.tiltakstype,
    link = OppgaveLink(
        linkText = "Se utbetaling",
        link = "/gjennomforinger/${data.gjennomforing.id}/utbetalinger/${data.id}",
    ),
    createdAt = data.godkjentAvArrangorTidspunkt ?: data.createdAt,
    arrangor = data.arrangor,
).takeIf {
    OkonomiAuthorization.erSaksbehandler(ansatt, data.gjennomforing.type).isRight()
}

private fun toOppgave(data: DeltakerManglerTilsagnOppgaveData, ansatt: NavAnsatt) = Oppgave(
    id = data.id,
    type = OppgaveType.DELTAKER_MANGLER_TILSAGN,
    tags = data.gjennomforing.toOppgaveTags(),
    navn = OppgaveType.DELTAKER_MANGLER_TILSAGN.navn,
    enheter = listOf(data.oppgaveEnhet),
    title = getOkonomiOppgaveTitle(data.tiltakstype, data.gjennomforing),
    description = "Det er ikke opprettet tilsagn for deltaker med periode ${data.periode.formatPeriode()}",
    tiltakstype = data.tiltakstype,
    link = OppgaveLink(
        linkText = "Opprett tilsagn",
        link = getTilsagnUrlWithQueryParams(data),
    ),
    createdAt = data.createdAt,
    arrangor = data.arrangor,
).takeIf {
    OkonomiAuthorization.erSaksbehandler(ansatt, data.gjennomforing.type).isRight()
}

private fun tilAvbrytelseOppgave(data: UtbetalingBehandlingOppgaveData, ansatt: NavAnsatt): Oppgave? = Oppgave(
    id = data.id,
    type = OppgaveType.UTBETALING_TIL_AVBRYTELSE,
    tags = data.gjennomforing.toOppgaveTags(),
    navn = OppgaveType.UTBETALING_TIL_AVBRYTELSE.navn,
    enheter = emptyList(),
    title = getOkonomiOppgaveTitle(data.tiltakstype, data.gjennomforing),
    description = "Utbetaling for perioden ${data.periode.formatPeriode()} er sendt til avbrytelse",
    tiltakstype = data.tiltakstype,
    link = OppgaveLink(
        linkText = "Se utbetaling",
        link = "/gjennomforinger/${data.gjennomforing.id}/utbetalinger/${data.id}",
    ),
    createdAt = data.avbrytelseBehandletTidspunkt ?: data.createdAt,
    arrangor = data.arrangor,
).takeIf {
    data.avbrytelseBehandletAv != ansatt.navIdent && OkonomiAuthorization.erAttestantUtbetaling(
        ansatt,
        OkonomiBeslutningContext(
            gjennomforingType = data.gjennomforing.type,
            kostnadssteder = nonEmptySetOf(data.ansvarligEnhet.nummer),
        ),
    ).isRight()
}

private fun AvtaleManglerAdministratorOppgaveData.toOppgave(ansatt: NavAnsatt) = Oppgave(
    id = id,
    type = OppgaveType.AVTALE_MANGLER_ADMINISTRATOR,
    tags = emptySet(),
    navn = OppgaveType.AVTALE_MANGLER_ADMINISTRATOR.navn,
    enheter = (
        kontorstruktur.firstOrNull()?.region?.let {
            listOf(
                OppgaveEnhet(
                    nummer = it.enhetsnummer,
                    navn = it.navn,
                ),
            )
        }
        ) ?: emptyList(),
    title = navn,
    description = """Gå til avtalen og sett deg som administrator hvis du eier avtalen.""",
    tiltakstype = tiltakstype,
    link = OppgaveLink(
        linkText = "Se avtale",
        link = "/avtaler/$id",
    ),
    createdAt = oppdatertTidspunkt,
    arrangor = arrangor,
).takeIf {
    AvtaleService.tilgangTilHandling(AvtaleHandling.REDIGER, ansatt)
}

private fun GjennomforingManglerAdministratorOppgaveData.toOppgave(ansatt: NavAnsatt) = Oppgave(
    id = id,
    type = OppgaveType.GJENNOMFORING_MANGLER_ADMINISTRATOR,
    tags = emptySet(),
    navn = OppgaveType.GJENNOMFORING_MANGLER_ADMINISTRATOR.navn,
    enheter = listOf(ansvarligEnhet),
    title = navn,
    description = """Gå til gjennomføringen og sett deg som administrator hvis du eier gjennomføringen.""",
    tiltakstype = tiltakstype,
    link = OppgaveLink(
        linkText = "Se gjennomføring",
        link = "/gjennomforinger/$id",
    ),
    createdAt = oppdatertTidspunkt,
    arrangor = arrangor,
).takeIf {
    GjennomforingDetaljerService.tilgangTilHandling(ansatt, GjennomforingHandling.REDIGER, GjennomforingType.AVTALE)
}

private fun EnkeltplassOppgaveData.toOppgave(ansatt: NavAnsatt): Oppgave? {
    return Oppgave(
        id = gjennomforing.id,
        type = OppgaveType.ENKELTPLASS_TIL_GODKJENNING,
        tags = gjennomforing.toOppgaveTags(),
        navn = OppgaveType.ENKELTPLASS_TIL_GODKJENNING.navn,
        enheter = listOf(ansvarligEnhet),
        title = getOkonomiOppgaveTitle(tiltakstype, gjennomforing),
        description = "Enkeltplassen er sendt til godkjenning",
        tiltakstype = tiltakstype,
        link = OppgaveLink(
            linkText = "Se enkeltplass",
            link = "/gjennomforinger/${gjennomforing.id}",
        ),
        createdAt = behandletTidspunkt,
        arrangor = arrangor,
    ).takeIf {
        behandletAv != ansatt.navIdent && GjennomforingDetaljerService.tilgangTilHandling(
            ansatt,
            GjennomforingHandling.GODKJENN_ENKELTPLASS_OKONOMI,
            GjennomforingType.ENKELTPLASS,
            setOf(ansvarligEnhet.nummer),
        )
    }
}

private fun EnkeltplassSattPaVentOppgaveData.toOppgave(ansatt: NavAnsatt): Oppgave? {
    return Oppgave(
        id = gjennomforing.id,
        type = OppgaveType.ENKELTPLASS_SATT_PA_VENT,
        tags = gjennomforing.toOppgaveTags(),
        navn = OppgaveType.ENKELTPLASS_SATT_PA_VENT.navn,
        enheter = listOf(ansvarligEnhet),
        title = getOkonomiOppgaveTitle(tiltakstype, gjennomforing),
        description = "Enkeltplassen er satt på vent av beslutter",
        tiltakstype = tiltakstype,
        link = OppgaveLink(
            linkText = "Se enkeltplass",
            link = "/gjennomforinger/${gjennomforing.id}",
        ),
        createdAt = besluttetTidspunkt,
        arrangor = arrangor,
    ).takeIf {
        GjennomforingDetaljerService.tilgangTilHandling(
            ansatt,
            GjennomforingHandling.SETT_PA_VENT_ENKELTPLASS_OKONOMI,
            GjennomforingType.ENKELTPLASS,
            setOf(ansvarligEnhet.nummer),
        )
    }
}

private fun toTilskuddBehandlingOppgave(data: TilskuddBehandlingOppgaveData, ansatt: NavAnsatt): Oppgave? {
    val link = OppgaveLink(
        linkText = "Se tilskuddsbehandling",
        link = "/gjennomforinger/${data.gjennomforing.id}/tilskudd-behandling/${data.id}",
    )

    val title = getOkonomiOppgaveTitle(data.tiltakstype, data.gjennomforing)

    return when (data.status) {
        TilskuddBehandlingStatus.TIL_GODKJENNING -> {
            Oppgave(
                id = data.id,
                type = OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.TILSKUDDBEHANDLING_TIL_GODKJENNING.navn,
                enheter = listOf(data.kostnadssteder.first()),
                title = title,
                description = "Tilskuddsbehandling for perioden ${data.periode.formatPeriode()} er sendt til godkjenning",
                tiltakstype = data.tiltakstype,
                link = link,
                createdAt = data.opprettelse.behandletTidspunkt,
                arrangor = data.arrangor,
            ).takeIf {
                data.opprettelse.behandletAv != ansatt.navIdent && OkonomiAuthorization.erOkonomiBeslutter(
                    ansatt,
                    OkonomiBeslutningContext(
                        data.gjennomforing.type,
                        data.kostnadssteder.map { it.nummer }.toNonEmptySetOrThrow(),
                    ),
                ).isRight()
            }
        }

        TilskuddBehandlingStatus.RETURNERT -> {
            requireNotNull(data.opprettelse.besluttetTidspunkt)
            Oppgave(
                id = data.id,
                type = OppgaveType.TILSKUDDBEHANDLING_RETURNERT,
                tags = data.gjennomforing.toOppgaveTags(),
                navn = OppgaveType.TILSKUDDBEHANDLING_RETURNERT.navn,
                enheter = listOf(data.kostnadssteder.first()),
                title = title,
                description = "Tilskuddsbehandling for perioden ${data.periode.formatPeriode()} er returnert",
                tiltakstype = data.tiltakstype,
                link = link,
                createdAt = data.opprettelse.besluttetTidspunkt,
                arrangor = data.arrangor,
            ).takeIf {
                OkonomiAuthorization.erSaksbehandler(ansatt, data.gjennomforing.type).isRight()
            }
        }

        TilskuddBehandlingStatus.FERDIG_BEHANDLET -> null
    }
}

private fun getOkonomiOppgaveTitle(tiltakstype: OppgaveTiltakstype, gjennomforing: OppgaveGjennomforing): String {
    return when (gjennomforing) {
        is OppgaveGjennomforing.Gruppetiltak -> "${gjennomforing.navn} (${gjennomforing.lopenummer})"
        is OppgaveGjennomforing.Enkeltplass -> "${tiltakstype.navn} (${gjennomforing.lopenummer})"
    }
}

private fun getTilsagnUrlWithQueryParams(oppgave: DeltakerManglerTilsagnOppgaveData): String {
    return when (val gjennomforing = oppgave.gjennomforing) {
        is OppgaveGjennomforing.Gruppetiltak ->
            "/gjennomforinger/${gjennomforing.id}/tilsagn/opprett-tilsagn" +
                "?type=TILSAGN" +
                "&periodeStart=${oppgave.periode.start}" +
                "&periodeSlutt=${oppgave.periode.getLastInclusiveDate()}" +
                "&deltakerId=${requireNotNull(oppgave.deltakerId) { "Deltaker mangler for oppgave på gruppetiltak" }}" +
                "&kostnadssted=${oppgave.oppgaveEnhet.nummer}"

        is OppgaveGjennomforing.Enkeltplass ->
            "/gjennomforinger/${gjennomforing.id}/tilsagn/opprett-tilsagn" +
                "?type=TILSAGN"
    }
}

private val OppgaveGjennomforing.type: GjennomforingType
    get() = when (this) {
        is OppgaveGjennomforing.Gruppetiltak -> GjennomforingType.AVTALE
        is OppgaveGjennomforing.Enkeltplass -> GjennomforingType.ENKELTPLASS
    }

private fun OppgaveGjennomforing.toOppgaveTags(): Set<OppgaveTag> = when (this) {
    is OppgaveGjennomforing.Gruppetiltak -> emptySet()
    is OppgaveGjennomforing.Enkeltplass -> setOf(OppgaveTag.ENKELTPLASS)
}
