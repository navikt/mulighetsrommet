package no.nav.mulighetsrommet.api.gjennomforing.service

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import no.nav.mulighetsrommet.api.ApplicationConfigTest
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures.ArenaEnkelAmo
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.Tiltaksnummer

class GjennomforingArenaServiceTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    afterEach {
        database.truncateAll()
    }

    test("oppdaterer Arena-data og publiserer bare når de endres") {
        MulighetsrommetTestDomain(gjennomforinger = listOf(ArenaEnkelAmo)).initialize(database.api)
        val service = GjennomforingArenaService(database.api)
        val arenadata = Gjennomforing.ArenaData(Tiltaksnummer("2026#123"), "0400")

        service.updateArenaData(ArenaEnkelAmo.id, arenadata)
        service.updateArenaData(ArenaEnkelAmo.id, arenadata)

        service.get(ArenaEnkelAmo.id).arena shouldBe arenadata
        val record = database.run { queries.kafkaProducerRecord.getRecords(10) }.single()
        record.topic shouldBe ApplicationConfigTest.kafka.topics.sisteTiltaksgjennomforingerV2Topic
        record.key.decodeToString() shouldBe ArenaEnkelAmo.id.toString()
        val published = Json.decodeFromString<TiltaksgjennomforingV2Dto>(record.value.decodeToString())
        published.id shouldBe ArenaEnkelAmo.id
    }
})
