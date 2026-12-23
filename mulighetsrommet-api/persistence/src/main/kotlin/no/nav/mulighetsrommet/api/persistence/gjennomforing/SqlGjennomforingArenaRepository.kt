package no.nav.mulighetsrommet.api.persistence.gjennomforing

import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArenaRepository
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import java.util.UUID

class SqlGjennomforingArenaRepository(private val queries: GjennomforingQueries) : GjennomforingArenaRepository {
    override fun get(id: UUID): GjennomforingArena? = queries.getGjennomforingArena(id)

    override fun save(gjennomforing: GjennomforingArena) {
        queries.upsert(gjennomforing.toDbo())
    }

    private fun GjennomforingArena.toDbo() = GjennomforingDbo(
        id = id,
        type = GjennomforingType.ARENA,
        tiltakskode = tiltakstype.tiltakskode,
        artskontokode = artskontokode,
        arrangorId = arrangor.id,
        navn = navn,
        startDato = startDato,
        sluttDato = sluttDato,
        status = status.type,
        deltidsprosent = deltidsprosent,
        antallPlasser = antallPlasser,
        oppstart = oppstart,
        pameldingType = pameldingType,
        avtaleId = null,
        prismodellId = null,
        ansvarligEnhet = ansvarligEnhet,
        arenaTiltaksnummer = arena.tiltaksnummer,
        arenaAnsvarligEnhet = arena.ansvarligNavEnhet,
    )
}
