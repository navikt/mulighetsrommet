package no.nav.mulighetsrommet.api.gjennomforing.service

import no.nav.mulighetsrommet.admin.gjennomforing.TiltaksgjennomforingV2Mapper
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.domain.gjennomforing.toDeltakelse
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import org.slf4j.LoggerFactory
import java.util.UUID

class GjennomforingArenaService(
    private val db: ApiDatabase,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun get(id: UUID): GjennomforingArena = db.session { getOrError(id) }

    fun oppdaterFraDeltaker(deltaker: Deltaker): Unit = db.transaction {
        val gjennomforing = getAndAcquireLock(deltaker.gjennomforingId) {
            return@transaction
        }

        val deltakelse = deltaker.takeIf { kanOppdatereFraDeltaker(gjennomforing, it) }
            ?.toDeltakelse()
            ?: return@transaction

        val oppdatert = gjennomforing.oppdaterFraDeltakelse(deltakelse)
        lagreEndring(gjennomforing, oppdatert)
    }

    fun oppdaterArenadata(id: UUID, arenadata: Gjennomforing.ArenaData): GjennomforingArena = db.transaction {
        val previous = getAndAcquireLock(id) { error(it) }
        lagreEndring(previous, previous.oppdaterArenadata(arenadata))
    }

    private inline fun QueryContext.getAndAcquireLock(id: UUID, onError: (String) -> Nothing): GjennomforingArena {
        if (!queries.gjennomforing.acquireLock(id)) {
            onError("Gjennomføring med id $id finnes ikke")
        }
        return repository.gjennomforingArena.get(id)
            ?: onError("Gjennomføring med id $id er ikke av type GjennomforingArena")
    }

    private fun QueryContext.kanOppdatereFraDeltaker(
        gjennomforing: GjennomforingArena,
        deltaker: Deltaker,
    ): Boolean {
        if (gjennomforing.oppstart != GjennomforingOppstartstype.ENKELTPLASS) {
            return false
        }

        val deltakere = repository.deltaker.getByGjennomforing(gjennomforing.id)
        if (deltakere.size > 1) {
            logger.warn(
                "Lar Arena-enkeltplass med id={} og status={} stå uendret fordi den har flere deltakere",
                gjennomforing.id,
                gjennomforing.status.type,
            )
            return false
        }

        val eksisterende = deltakere.singleOrNull() ?: return true
        if (eksisterende.id != deltaker.id) {
            if (!deltaker.erFeilregistrert()) {
                logger.warn(
                    "Lar Arena-enkeltplass med id={} og status={} stå uendret fordi den allerede har en annen deltaker",
                    gjennomforing.id,
                    gjennomforing.status.type,
                )
            }
            return false
        }

        return deltaker.endretTidspunkt >= eksisterende.endretTidspunkt
    }

    private fun QueryContext.lagreEndring(
        current: GjennomforingArena,
        updated: GjennomforingArena,
    ): GjennomforingArena {
        if (updated == current) {
            return current
        }

        repository.gjennomforingArena.save(updated)
        return getOrError(updated.id).also { publishTiltaksgjennomforingV2ToKafka(it) }
    }

    private fun QueryContext.getOrError(id: UUID): GjennomforingArena {
        return checkNotNull(repository.gjennomforingArena.get(id)) {
            "Gjennomføring med id $id er ikke av type GjennomforingArena"
        }
    }

    private fun QueryContext.publishTiltaksgjennomforingV2ToKafka(gjennomforing: GjennomforingArena) {
        outbox.publish(gjennomforing.id, TiltaksgjennomforingV2Mapper.fromGjennomforingArena(gjennomforing))
    }
}
