package no.nav.tiltak.historikk.model

import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class EkspertbistandDeltakelse(
    val deltakelseId: UUID,
    val norskIdent: NorskIdent,
    val organisasjonsnummer: Organisasjonsnummer,
    val startDato: LocalDate,
    val sluttDato: LocalDate,
    val status: Status,
    val opprettetTidspunkt: Instant,
    val oppdatertTidspunkt: Instant,
) {
    enum class Status {
        KLAR_FOR_OPPSTART,
        GJENNOMFORES,
        AVSLUTTET,
        AVBRUTT,
        ANNULLERT,
    }
}
