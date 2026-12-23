package no.nav.tiltak.historikk.replikering

import no.nav.tiltak.historikk.db.TiltakshistorikkDatabase
import no.nav.tiltak.historikk.model.EkspertbistandDeltakelse
import org.slf4j.LoggerFactory
import java.util.UUID

class EkspertbistandDeltakelseReplikering(
    private val db: TiltakshistorikkDatabase,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun upsert(input: EkspertbistandDeltakelse): Unit = db.session {
        val deltakelse = input.copy(
            opprettetTidspunkt = input.opprettetTidspunkt.truncatedToMicros(),
            oppdatertTidspunkt = input.oppdatertTidspunkt.truncatedToMicros(),
        )
        val id = deltakelse.deltakelseId
        val stored = queries.ekspertbistandDeltakelse.get(id)

        if (stored != null && deltakelse.oppdatertTidspunkt < stored.oppdatertTidspunkt) {
            logger.info("Hopper over ekspertbistand-deltakelse med id=$id fordi innkommende oppdatertTidspunkt er eldre enn lagret")
            return@session
        }

        queries.ekspertbistandDeltakelse.upsert(deltakelse)
    }

    fun delete(id: UUID): Unit = db.session {
        queries.ekspertbistandDeltakelse.delete(id)
    }
}
