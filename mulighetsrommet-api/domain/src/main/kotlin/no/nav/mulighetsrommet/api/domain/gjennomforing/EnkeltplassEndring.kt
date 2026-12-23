package no.nav.mulighetsrommet.api.domain.gjennomforing

import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll

data class EnkeltplassEndring(
    val enkeltplass: Enkeltplass,
    val hendelser: List<EnkeltplassHendelse>,
)

sealed interface EnkeltplassHendelse {
    enum class Rolle {
        OKONOMI,
        PRISENDRING,
    }

    data class SendtTilGodkjenning(
        val rolle: Rolle,
        val totrinnskontroll: Totrinnskontroll,
        val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class SattPaVent(
        val rolle: Rolle,
        val totrinnskontroll: Totrinnskontroll,
        val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class Godkjent(
        val rolle: Rolle,
        val totrinnskontroll: Totrinnskontroll,
        val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class Returnert(
        val rolle: Rolle,
        val totrinnskontroll: Totrinnskontroll,
        val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class Tilbakekalt(
        val rolle: Rolle,
        val totrinnskontroll: Totrinnskontroll,
        val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class OkonomiEndret(
        val totrinnskontroll: Totrinnskontroll,
        val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class OkonomiOpprettet(
        val totrinnskontroll: Totrinnskontroll,
        val prismodell: Prismodell,
    ) : EnkeltplassHendelse

    data class DeltakelseOppdatert(
        val endringer: Set<Endring>,
    ) : EnkeltplassHendelse {
        enum class Endring {
            PERIODE,
            STATUS,
            DELTIDSPROSENT,
        }
    }

    data object ArenaDataOppdatert : EnkeltplassHendelse

    data object InnholdEndret : EnkeltplassHendelse
}
