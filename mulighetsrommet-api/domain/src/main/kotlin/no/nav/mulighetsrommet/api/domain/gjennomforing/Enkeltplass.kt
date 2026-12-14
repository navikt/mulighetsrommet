package no.nav.mulighetsrommet.api.domain.gjennomforing

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassHendelse.Rolle.OKONOMI
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassHendelse.Rolle.PRISENDRING
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.Agent
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import java.util.UUID

data class Enkeltplass(
    val gjennomforing: GjennomforingEnkeltplass,
    val okonomi: Totrinnskontroll?,
    val prisendring: Prisendring? = null,
    val historikk: Set<Totrinnskontroll> = emptySet(),
) {
    init {
        val kontroller = totrinnskontroller()
        require(kontroller.all { it.entityId == gjennomforing.id })
        require(kontroller.distinctBy { it.id }.size == kontroller.size)
        prisendring?.let {
            require(okonomi?.status == TotrinnskontrollStatus.GODKJENT)
            require(it.totrinnskontroll.kanBesluttes())
            require(it.totrinnskontroll.type == TotrinnskontrollType.ENKELTPLASS_PRISENDRING)
            require(it.prismodell.id != gjennomforing.prismodell.id)
        }
    }

    fun sendOkonomiTilGodkjenning(
        totrinnskontrollId: UUID,
        behandletAv: Agent,
        begrunnelse: String?,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        // Samme innsending kan bli behandlet flere ganger
        if (totrinnskontroller().any { it.id == totrinnskontrollId }) {
            return@either EnkeltplassEndring(this@Enkeltplass, emptyList())
        }
        ensure(okonomi == null) {
            EnkeltplassError.OkonomiAlleredeSendtTilGodkjenning
        }

        val tilGodkjenning = Totrinnskontroll.opprett(
            id = totrinnskontrollId,
            entityId = gjennomforing.id,
            type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
            behandletAv = behandletAv,
            behandletBegrunnelse = begrunnelse,
        )
        EnkeltplassEndring(
            enkeltplass = copy(okonomi = tilGodkjenning),
            hendelser = listOf(
                EnkeltplassHendelse.SendtTilGodkjenning(OKONOMI, tilGodkjenning, gjennomforing.prismodell),
            ),
        )
    }

    fun endrePrisinformasjon(
        totrinnskontrollId: UUID,
        prisinformasjon: Prismodell,
        behandletAv: Agent,
        begrunnelse: String?,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        // Samme endring kan bli behandlet flere ganger
        if (totrinnskontroller().any { it.id == totrinnskontrollId }) {
            return@either EnkeltplassEndring(this@Enkeltplass, emptyList())
        }

        val gjeldende = ensureNotNull(okonomi) {
            EnkeltplassError.OkonomiIkkeSendtTilGodkjenning
        }
        when (gjeldende.status) {
            TotrinnskontrollStatus.TIL_BEHANDLING,
            TotrinnskontrollStatus.SATT_PA_VENT,
            TotrinnskontrollStatus.RETURNERT,
            -> endreOkonomi(gjeldende, totrinnskontrollId, prisinformasjon, behandletAv, begrunnelse)

            TotrinnskontrollStatus.GODKJENT,
            -> sendPrisendringTilGodkjenning(totrinnskontrollId, prisinformasjon, behandletAv, begrunnelse)
        }.bind()
    }

    fun tilbakekall(
        totrinnskontrollId: UUID,
        behandletAv: Agent,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        when {
            okonomi != null && okonomi.id == totrinnskontrollId -> {
                val tilbakekalt = trekkTilbake(okonomi, behandletAv).bind()
                EnkeltplassEndring(
                    enkeltplass = copy(okonomi = tilbakekalt),
                    hendelser = listOf(EnkeltplassHendelse.Tilbakekalt(OKONOMI, tilbakekalt, gjennomforing.prismodell)),
                )
            }

            prisendring != null && prisendring.totrinnskontroll.id == totrinnskontrollId -> {
                val tilbakekalt = trekkTilbake(prisendring.totrinnskontroll, behandletAv).bind()
                EnkeltplassEndring(
                    enkeltplass = copy(prisendring = null, historikk = historikk + tilbakekalt),
                    hendelser = listOf(
                        EnkeltplassHendelse.Tilbakekalt(PRISENDRING, tilbakekalt, prisendring.prismodell),
                    ),
                )
            }

            else -> {
                historikk.find { it.id == totrinnskontrollId }?.let { avsluttet ->
                    raise(EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.AlleredeBesluttet(avsluttet.status)))
                }
                EnkeltplassEndring(this@Enkeltplass, emptyList())
            }
        }
    }

    fun godkjennOkonomi(
        forventetTotrinnskontrollId: UUID,
        besluttetAv: NavIdent,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val kontroll = kontrollTilBeslutning(forventetTotrinnskontrollId).bind()

        val godkjent = kontroll.godkjenn(besluttetAv)
            .mapLeft(EnkeltplassError::Totrinnskontroll)
            .bind()
        when (prisendring) {
            null -> EnkeltplassEndring(
                enkeltplass = copy(okonomi = godkjent),
                hendelser = listOf(EnkeltplassHendelse.Godkjent(OKONOMI, godkjent, gjennomforing.prismodell)),
            )

            else -> EnkeltplassEndring(
                enkeltplass = copy(
                    gjennomforing = gjennomforing.copy(prismodell = prisendring.prismodell),
                    okonomi = godkjent,
                    prisendring = null,
                    historikk = historikk + setOfNotNull(okonomi),
                ),
                hendelser = listOf(EnkeltplassHendelse.Godkjent(PRISENDRING, godkjent, prisendring.prismodell)),
            )
        }
    }

    fun settOkonomiPaVent(
        forventetTotrinnskontrollId: UUID,
        besluttetAv: NavIdent,
        begrunnelse: String?,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val kontroll = kontrollTilBeslutning(forventetTotrinnskontrollId).bind()

        val paVent = kontroll.settPaVent(besluttetAv, begrunnelse)
            .mapLeft(EnkeltplassError::Totrinnskontroll)
            .bind()
        when (prisendring) {
            null -> EnkeltplassEndring(
                enkeltplass = copy(okonomi = paVent),
                hendelser = listOf(EnkeltplassHendelse.SattPaVent(OKONOMI, paVent, gjennomforing.prismodell)),
            )

            else -> EnkeltplassEndring(
                enkeltplass = copy(prisendring = prisendring.copy(totrinnskontroll = paVent)),
                hendelser = listOf(EnkeltplassHendelse.SattPaVent(PRISENDRING, paVent, prisendring.prismodell)),
            )
        }
    }

    fun opprettGodkjentOkonomi(
        totrinnskontrollId: UUID,
        behandletAv: Agent,
        begrunnelse: String?,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        ensure(okonomi == null) {
            EnkeltplassError.OkonomiAlleredeSendtTilGodkjenning
        }

        val godkjent = Totrinnskontroll
            .opprett(
                id = totrinnskontrollId,
                entityId = gjennomforing.id,
                type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
                behandletAv = behandletAv,
                behandletBegrunnelse = begrunnelse,
            )
            .godkjenn(Tiltaksadministrasjon)
            .mapLeft(EnkeltplassError::Totrinnskontroll)
            .bind()
        EnkeltplassEndring(
            enkeltplass = copy(okonomi = godkjent),
            hendelser = listOf(EnkeltplassHendelse.OkonomiOpprettet(godkjent, gjennomforing.prismodell)),
        )
    }

    // TODO: Flytt deltakerstyrte oppdateringer inn i en aggregatkommando som også avbryter godkjenning ved behov.
    // Inntil da må tjenesten kalle denne etter statusoppdateringer, selv når ingen godkjenning skal avbrytes.
    fun avbrytGodkjenningHvisNodvendig(): Either<EnkeltplassError, EnkeltplassEndring> = either {
        if (!gjennomforing.status.avbryterGodkjenning()) {
            return@either EnkeltplassEndring(this@Enkeltplass, emptyList())
        }

        when {
            prisendring != null -> {
                val returnert = prisendring.totrinnskontroll.returner(Tiltaksadministrasjon)
                    .mapLeft(EnkeltplassError::Totrinnskontroll)
                    .bind()
                EnkeltplassEndring(
                    enkeltplass = copy(prisendring = null, historikk = historikk + returnert),
                    hendelser = listOf(EnkeltplassHendelse.Returnert(PRISENDRING, returnert, prisendring.prismodell)),
                )
            }

            okonomi != null && okonomi.kanBesluttes() -> {
                val returnert = okonomi.returner(Tiltaksadministrasjon)
                    .mapLeft(EnkeltplassError::Totrinnskontroll)
                    .bind()
                EnkeltplassEndring(
                    enkeltplass = copy(okonomi = returnert),
                    hendelser = listOf(EnkeltplassHendelse.Returnert(OKONOMI, returnert, gjennomforing.prismodell)),
                )
            }

            else -> EnkeltplassEndring(this@Enkeltplass, emptyList())
        }
    }

    fun totrinnskontroller(): List<Totrinnskontroll> {
        return listOfNotNull(okonomi, prisendring?.totrinnskontroll) + historikk
    }

    private fun endreOkonomi(
        gjeldende: Totrinnskontroll,
        totrinnskontrollId: UUID,
        prismodell: Prismodell,
        behandletAv: Agent,
        begrunnelse: String?,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val returnert = gjeldende.takeIf { it.kanBesluttes() }?.let { ventende ->
            ventende.returner(behandletAv).mapLeft(EnkeltplassError::Totrinnskontroll).bind()
        }
        val tilGodkjenning = Totrinnskontroll.opprett(
            id = totrinnskontrollId,
            entityId = gjennomforing.id,
            type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
            behandletAv = behandletAv,
            behandletBegrunnelse = begrunnelse,
        )
        EnkeltplassEndring(
            enkeltplass = copy(
                gjennomforing = gjennomforing.copy(prismodell = prismodell),
                okonomi = tilGodkjenning,
                historikk = historikk + (returnert ?: gjeldende),
            ),
            hendelser = listOfNotNull(
                returnert?.let { EnkeltplassHendelse.Returnert(OKONOMI, it, gjennomforing.prismodell) },
                EnkeltplassHendelse.OkonomiEndret(tilGodkjenning, prismodell),
            ),
        )
    }

    private fun sendPrisendringTilGodkjenning(
        totrinnskontrollId: UUID,
        prisinformasjon: Prismodell,
        behandletAv: Agent,
        begrunnelse: String?,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val tilGodkjenning = Totrinnskontroll.opprett(
            id = totrinnskontrollId,
            entityId = gjennomforing.id,
            type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
            behandletAv = behandletAv,
            behandletBegrunnelse = begrunnelse,
        )
        if (prisinformasjon.type != gjennomforing.prismodell.type) {
            val avvist = tilGodkjenning
                .returner(Tiltaksadministrasjon, "Kan ikke endre prismodelltype etter at økonomien er godkjent")
                .mapLeft(EnkeltplassError::Totrinnskontroll)
                .bind()
            return@either EnkeltplassEndring(
                enkeltplass = copy(historikk = historikk + avvist),
                hendelser = listOf(EnkeltplassHendelse.Returnert(PRISENDRING, avvist, prisinformasjon)),
            )
        }

        val returnert = prisendring?.let { ventende ->
            ventende.totrinnskontroll.returner(behandletAv).mapLeft(EnkeltplassError::Totrinnskontroll).bind()
        }
        EnkeltplassEndring(
            enkeltplass = copy(
                prisendring = Prisendring(prisinformasjon, tilGodkjenning),
                historikk = historikk + setOfNotNull(returnert),
            ),
            hendelser = listOfNotNull(
                returnert?.let { EnkeltplassHendelse.Returnert(PRISENDRING, it, prisendring.prismodell) },
                EnkeltplassHendelse.SendtTilGodkjenning(PRISENDRING, tilGodkjenning, prisinformasjon),
            ),
        )
    }

    private fun trekkTilbake(
        kontroll: Totrinnskontroll,
        behandletAv: Agent,
    ): Either<EnkeltplassError, Totrinnskontroll> = either {
        ensure(kontroll.kanBesluttes()) {
            EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.AlleredeBesluttet(kontroll.status))
        }
        kontroll.returner(behandletAv).mapLeft(EnkeltplassError::Totrinnskontroll).bind()
    }

    private fun kontrollTilBeslutning(
        forventetTotrinnskontrollId: UUID,
    ): Either<EnkeltplassError, Totrinnskontroll> = either {
        val kontroll = ensureNotNull(prisendring?.totrinnskontroll ?: okonomi) {
            EnkeltplassError.OkonomiIkkeSendtTilGodkjenning
        }
        ensure(totrinnskontroller().none { it.id == forventetTotrinnskontrollId && it.status == TotrinnskontrollStatus.RETURNERT }) {
            EnkeltplassError.ForslagTrukketTilbake
        }
        ensure(kontroll.id == forventetTotrinnskontrollId) {
            EnkeltplassError.GrunnlagEndret
        }
        kontroll
    }

    data class Prisendring(
        val prismodell: Prismodell,
        val totrinnskontroll: Totrinnskontroll,
    )
}

private fun GjennomforingEnkeltplassStatus.avbryterGodkjenning(): Boolean = when (this) {
    GjennomforingEnkeltplassStatus.IkkeAktuell,
    GjennomforingEnkeltplassStatus.Feilregistrert,
    GjennomforingEnkeltplassStatus.AvbruttUtkast,
    -> true

    GjennomforingEnkeltplassStatus.UtkastTilPamelding,
    GjennomforingEnkeltplassStatus.SoktInn,
    GjennomforingEnkeltplassStatus.VenterPaOppstart,
    GjennomforingEnkeltplassStatus.Deltar,
    GjennomforingEnkeltplassStatus.Fullfort,
    GjennomforingEnkeltplassStatus.Avbrutt,
    -> false
}
