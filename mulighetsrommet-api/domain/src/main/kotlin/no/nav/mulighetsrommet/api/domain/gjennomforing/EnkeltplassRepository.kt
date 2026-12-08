package no.nav.mulighetsrommet.api.domain.gjennomforing

import java.util.UUID

interface EnkeltplassRepository {
    fun save(enkeltplass: Enkeltplass)
    fun get(id: UUID): Enkeltplass?
    fun getOrError(id: UUID): Enkeltplass
}
