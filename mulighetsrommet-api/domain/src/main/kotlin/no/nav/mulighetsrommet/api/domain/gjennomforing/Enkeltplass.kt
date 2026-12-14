package no.nav.mulighetsrommet.api.domain.gjennomforing

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.Agent
import no.nav.mulighetsrommet.model.NavIdent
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
            hendelser = listOf(EnkeltplassHendelse.OkonomiSendtTilGodkjenning(tilGodkjenning, gjennomforing.prismodell)),
        )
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
                hendelser = listOf(EnkeltplassHendelse.OkonomiGodkjent(godkjent, gjennomforing.prismodell)),
            )

            else -> EnkeltplassEndring(
                enkeltplass = copy(
                    gjennomforing = gjennomforing.copy(prismodell = prisendring.prismodell),
                    okonomi = godkjent,
                    prisendring = null,
                    historikk = historikk + setOfNotNull(okonomi),
                ),
                hendelser = listOf(EnkeltplassHendelse.PrisendringGodkjent(godkjent, prisendring.prismodell)),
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
                hendelser = listOf(EnkeltplassHendelse.OkonomiSattPaVent(paVent, gjennomforing.prismodell)),
            )

            else -> EnkeltplassEndring(
                enkeltplass = copy(prisendring = prisendring.copy(totrinnskontroll = paVent)),
                hendelser = listOf(EnkeltplassHendelse.PrisendringSattPaVent(paVent, prisendring.prismodell)),
            )
        }
    }

    fun totrinnskontroller(): List<Totrinnskontroll> {
        return listOfNotNull(okonomi, prisendring?.totrinnskontroll) + historikk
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
