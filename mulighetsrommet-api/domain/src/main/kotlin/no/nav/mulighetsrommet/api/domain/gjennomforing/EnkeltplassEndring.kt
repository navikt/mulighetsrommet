package no.nav.mulighetsrommet.api.domain.gjennomforing

import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll

data class EnkeltplassEndring(
    val enkeltplass: Enkeltplass,
    val hendelser: List<EnkeltplassHendelse>,
)

sealed interface EnkeltplassHendelse {
    val totrinnskontroll: Totrinnskontroll
    val prismodell: Prismodell

    data class OkonomiSendtTilGodkjenning(
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class OkonomiGodkjent(
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class OkonomiSattPaVent(
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class PrisendringGodkjent(
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class PrisendringSattPaVent(
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse
}
