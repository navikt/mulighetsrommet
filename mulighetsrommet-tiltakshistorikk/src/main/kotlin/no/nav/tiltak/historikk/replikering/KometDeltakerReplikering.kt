package no.nav.tiltak.historikk.replikering

import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.tiltak.historikk.db.TiltakshistorikkDatabase
import no.nav.tiltak.historikk.model.KometDeltaker
import org.slf4j.LoggerFactory
import java.util.UUID

class KometDeltakerReplikering(
    private val db: TiltakshistorikkDatabase,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun upsert(input: KometDeltaker) {
        val deltaker = input.copy(
            statusOpprettetTidspunkt = input.statusOpprettetTidspunkt.truncatedToMicros(),
            opprettetTidspunkt = input.opprettetTidspunkt.truncatedToMicros(),
            oppdatertTidspunkt = input.oppdatertTidspunkt.truncatedToMicros(),
        )
        val id = deltaker.id
        if (deltaker.statusType == DeltakerStatusType.FEILREGISTRERT) {
            logger.info("Sletter deltaker med id=$id fordi den var feilregistrert")
            delete(id)
            return
        }

        db.session {
            // TODO: Gjeninnfør tidsstempelsjekken etter replay og verifisering av deltakere fra Komet.
            logger.info("Forsøker å lagre deltaker med id=$id")
            queries.kometDeltaker.upsertKometDeltaker(deltaker)
        }
    }

    fun delete(id: UUID): Unit = db.session {
        queries.kometDeltaker.deleteKometDeltaker(id)
    }
}
