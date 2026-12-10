package no.nav.mulighetsrommet.api.domain.gjennomforing

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.NavIdent
import java.util.UUID

data class Enkeltplass(
    val gjennomforing: GjennomforingEnkeltplass,
    val okonomi: Totrinnskontroll?,
    val prisendring: Prisendring? = null,
) {
    init {
        okonomi?.let {
            require(it.entityId == gjennomforing.id)
            require(it.type == TotrinnskontrollType.ENKELTPLASS_OKONOMI)
        }
        prisendring?.let {
            require(it.totrinnskontroll.entityId == gjennomforing.id)
            require(it.totrinnskontroll.type == TotrinnskontrollType.ENKELTPLASS_PRISENDRING)
            require(it.prismodell.id != gjennomforing.prismodell.id)
        }
    }

    fun settOkonomiPaVent(
        forventetTotrinnskontrollId: UUID,
        besluttetAv: NavIdent,
        begrunnelse: String?,
    ): Either<EnkeltplassError, Enkeltplass> = either {
        // En returnert prisendring skal ikke skygge for opprinnelig økonomi.
        val prisendringTilBeslutning = prisendring?.takeIf { it.totrinnskontroll.kanBesluttes() }
        val kontroll = ensureNotNull(prisendringTilBeslutning?.totrinnskontroll ?: okonomi) {
            EnkeltplassError.OkonomiIkkeSendtTilGodkjenning
        }
        ensure(kontroll.id == forventetTotrinnskontrollId) {
            EnkeltplassError.GrunnlagEndret
        }

        val paVent = kontroll.settPaVent(besluttetAv, begrunnelse)
            .mapLeft(EnkeltplassError::Totrinnskontroll)
            .bind()
        when (prisendringTilBeslutning) {
            null -> copy(okonomi = paVent)
            else -> copy(prisendring = prisendringTilBeslutning.copy(totrinnskontroll = paVent))
        }
    }

    fun hentTotrinnskontroll(totrinnskontrollId: UUID): Totrinnskontroll = when (totrinnskontrollId) {
        okonomi?.id -> okonomi
        prisendring?.totrinnskontroll?.id -> prisendring.totrinnskontroll
        else -> error("Totrinnskontroll med id=$totrinnskontrollId tilhører ikke enkeltplassen")
    }

    fun hentPrismodell(totrinnskontrollId: UUID): Prismodell = when (totrinnskontrollId) {
        okonomi?.id -> gjennomforing.prismodell
        prisendring?.totrinnskontroll?.id -> prisendring.prismodell
        else -> error("Totrinnskontroll med id=$totrinnskontrollId tilhører ikke enkeltplassen")
    }

    data class Prisendring(
        val prismodell: Prismodell,
        val totrinnskontroll: Totrinnskontroll,
    )
}
