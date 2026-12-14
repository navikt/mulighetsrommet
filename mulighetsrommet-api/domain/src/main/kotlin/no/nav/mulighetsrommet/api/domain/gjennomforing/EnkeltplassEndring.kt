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

    enum class Rolle {
        OKONOMI,
        PRISENDRING,
    }

    data class SendtTilGodkjenning(
        val rolle: Rolle,
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class SattPaVent(
        val rolle: Rolle,
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class Godkjent(
        val rolle: Rolle,
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class Returnert(
        val rolle: Rolle,
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class Tilbakekalt(
        val rolle: Rolle,
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class OkonomiEndret(
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class OkonomiOpprettet(
        override val totrinnskontroll: Totrinnskontroll,
        override val prismodell: Prismodell,
    ) : EnkeltplassHendelse
}
