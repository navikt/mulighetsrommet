package no.nav.mulighetsrommet.api.utbetaling.model

import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsreferanse
import no.nav.mulighetsrommet.model.JournalpostId
import no.nav.mulighetsrommet.model.Periode
import java.time.LocalDate
import java.util.UUID

sealed class UpsertUtbetaling {
    abstract val id: UUID

    data class Generering(
        override val id: UUID,
        val periode: Periode,
        val gjennomforingId: UUID,
        val beregning: UtbetalingBeregning,
        val tilskuddstype: Tilskuddstype,
        val referanse: Betalingsreferanse?,
        val blokkeringer: Set<Utbetaling.Blokkering>,
    ) : UpsertUtbetaling()

    data class Innsending(
        override val id: UUID,
        val periode: Periode,
        val gjennomforingId: UUID,
        val beregning: UtbetalingBeregning,
        val tilskuddstype: Tilskuddstype,
        val valgteTilsagn: Set<UUID>,
        val referanse: Betalingsreferanse?,
    ) : UpsertUtbetaling()

    data class Anskaffelse(
        override val id: UUID,
        val periode: Periode,
        val gjennomforingId: UUID,
        val beregning: UtbetalingBeregning,
        val tilskuddstype: Tilskuddstype,
        val kommentar: String?,
        val referanse: Betalingsreferanse?,
        val journalpostId: JournalpostId?,
        val utbetalingsDato: LocalDate?,
    ) : UpsertUtbetaling()

    data class Korreksjon(
        override val id: UUID,
        val periode: Periode,
        val beregning: UtbetalingBeregning,
        val tilskuddstype: Tilskuddstype,
        val korreksjonGjelderUtbetalingId: UUID,
        val korreksjonBegrunnelse: String,
        val kommentar: String?,
        val referanse: Betalingsreferanse?,
    ) : UpsertUtbetaling()
}
