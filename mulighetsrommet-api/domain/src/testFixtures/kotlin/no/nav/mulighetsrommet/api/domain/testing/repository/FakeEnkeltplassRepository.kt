package no.nav.mulighetsrommet.api.domain.testing.repository

import no.nav.mulighetsrommet.api.domain.gjennomforing.Enkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassRepository
import java.util.UUID

class FakeEnkeltplassRepository : EnkeltplassRepository {
    private val store = mutableMapOf<UUID, Enkeltplass>()

    override fun save(enkeltplass: Enkeltplass) {
        store[enkeltplass.gjennomforing.id] = enkeltplass
    }

    override fun get(id: UUID): Enkeltplass? {
        return store[id]
    }

    override fun getOrError(id: UUID): Enkeltplass = checkNotNull(get(id)) {
        "Fant ikke enkeltplass med id=$id"
    }
}
