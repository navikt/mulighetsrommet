package no.nav.mulighetsrommet.api.gjennomforing.service

import no.nav.mulighetsrommet.admin.gjennomforing.TiltaksgjennomforingV2Mapper
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.persistence.gjennomforing.GjennomforingArenaDataDbo
import java.util.UUID

class GjennomforingArenaService(
    private val db: ApiDatabase,
) {
    fun get(id: UUID): GjennomforingArena = db.session { getOrError(id) }

    fun updateArenaData(id: UUID, arenadata: Gjennomforing.ArenaData): GjennomforingArena = db.transaction {
        val previous = getOrError(id)
        if (previous.arena == arenadata) {
            return previous
        }

        queries.gjennomforing.setArenaData(
            GjennomforingArenaDataDbo(
                id = id,
                tiltaksnummer = arenadata.tiltaksnummer,
                arenaAnsvarligEnhet = arenadata.ansvarligNavEnhet,
            ),
        )

        getOrError(id).also { publishTiltaksgjennomforingV2ToKafka(it) }
    }

    private fun QueryContext.getOrError(id: UUID): GjennomforingArena {
        return queries.gjennomforing.getGjennomforingArenaOrError(id)
    }

    private fun QueryContext.publishTiltaksgjennomforingV2ToKafka(gjennomforing: GjennomforingArena) {
        outbox.publish(gjennomforing.id, TiltaksgjennomforingV2Mapper.fromGjennomforingArena(gjennomforing))
    }
}
