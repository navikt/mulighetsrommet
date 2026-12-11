package no.nav.mulighetsrommet.api.gjennomforing.service

import no.nav.mulighetsrommet.admin.gjennomforing.TiltaksgjennomforingV2Mapper
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import org.slf4j.LoggerFactory
import java.util.UUID

class GjennomforingArenaService(
    private val db: ApiDatabase,
    private val tiltakstyper: TiltakstypeService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun get(id: UUID): GjennomforingArena = db.session { getOrError(id) }

    fun oppdaterFraDeltaker(deltaker: Deltaker): Unit = db.transaction {
        val current = hentArenaEnkeltplassForOppdatering(deltaker.gjennomforingId) ?: return@transaction
        val deltakere = hentDeltakereForOppdatering(current) ?: return@transaction
        if (kanOppdatereFraDeltaker(current, deltaker, deltakere.singleOrNull())) {
            lagreEndring(current, current.oppdaterFraDeltaker(deltaker))
        }
    }

    fun oppdaterArenadata(id: UUID, arenadata: Gjennomforing.ArenaData): GjennomforingArena = db.transaction {
        check(queries.gjennomforing.acquireLock(id)) { "Gjennomføring med id $id finnes ikke" }
        val previous = getOrError(id)
        lagreEndring(previous, previous.oppdaterArenadata(arenadata))
    }

    private fun QueryContext.hentArenaEnkeltplassForOppdatering(id: UUID): GjennomforingArena? {
        if (!queries.gjennomforing.acquireLock(id)) return null
        val current = repository.gjennomforingArena.get(id) ?: return null
        if (current.oppstart != GjennomforingOppstartstype.ENKELTPLASS) {
            return null
        }
        return current.takeIf { tiltakstyper.erMigrert(it.tiltakstype.tiltakskode) }
    }

    private fun QueryContext.hentDeltakereForOppdatering(current: GjennomforingArena): List<Deltaker>? {
        val deltakere = repository.deltaker.getByGjennomforing(current.id)
        if (deltakere.size > 1) {
            logger.warn(
                "Lar Arena-enkeltplass med id={} og status={} stå uendret fordi den har flere deltakere",
                current.id,
                current.status.type,
            )
            return null
        }
        return deltakere
    }

    private fun QueryContext.lagreEndring(
        current: GjennomforingArena,
        updated: GjennomforingArena,
    ): GjennomforingArena {
        if (updated == current) return current

        repository.gjennomforingArena.save(updated)
        return getOrError(updated.id).also { publishTiltaksgjennomforingV2ToKafka(it) }
    }

    private fun kanOppdatereFraDeltaker(
        current: GjennomforingArena,
        deltaker: Deltaker,
        eksisterende: Deltaker?,
    ): Boolean {
        if (eksisterende == null) return true
        if (eksisterende.id != deltaker.id) {
            if (!deltaker.erFeilregistrert()) {
                logger.warn(
                    "Lar Arena-enkeltplass med id=${current.id} og status=${current.status.type} stå uendret fordi den allerede har en annen deltaker",
                )
            }
            return false
        }
        return deltaker.endretTidspunkt >= eksisterende.endretTidspunkt
    }

    private fun QueryContext.getOrError(id: UUID): GjennomforingArena {
        return checkNotNull(repository.gjennomforingArena.get(id)) { "Gjennomføring med id $id er ikke av type GjennomforingArena" }
    }

    private fun QueryContext.publishTiltaksgjennomforingV2ToKafka(gjennomforing: GjennomforingArena) {
        outbox.publish(gjennomforing.id, TiltaksgjennomforingV2Mapper.fromGjennomforingArena(gjennomforing))
    }
}
