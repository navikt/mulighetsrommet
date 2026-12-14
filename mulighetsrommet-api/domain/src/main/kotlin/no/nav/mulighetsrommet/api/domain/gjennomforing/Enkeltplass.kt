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
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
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
            null -> EnkeltplassEndring(
                enkeltplass = copy(okonomi = paVent),
                hendelser = listOf(EnkeltplassHendelse.OkonomiSattPaVent(paVent, gjennomforing.prismodell)),
            )

            else -> EnkeltplassEndring(
                enkeltplass = copy(prisendring = prisendringTilBeslutning.copy(totrinnskontroll = paVent)),
                hendelser = listOf(EnkeltplassHendelse.PrisendringSattPaVent(paVent, prisendringTilBeslutning.prismodell)),
            )
        }
    }

    data class Prisendring(
        val prismodell: Prismodell,
        val totrinnskontroll: Totrinnskontroll,
    )
}
