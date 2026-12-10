package no.nav.mulighetsrommet.api.domain.gjennomforing

import java.util.UUID

interface GjennomforingArenaRepository {
    fun get(id: UUID): GjennomforingArena?
    fun save(gjennomforing: GjennomforingArena)
}
