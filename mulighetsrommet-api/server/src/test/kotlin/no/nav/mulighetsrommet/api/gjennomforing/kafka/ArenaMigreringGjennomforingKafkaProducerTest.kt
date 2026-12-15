package no.nav.mulighetsrommet.api.gjennomforing.kafka

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotliquery.queryOf
import no.nav.common.kafka.producer.KafkaProducerClient
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.api.arenaadapter.ArenaAdapterClient
import no.nav.mulighetsrommet.api.contracts.arenamigrering.ArenaMigreringTiltaksgjennomforingDto
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto.Gruppe
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.domain.tiltak.TiltakstypeFeature
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.mulighetsrommet.model.ArenaTiltaksgjennomforingDto
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import org.apache.kafka.clients.producer.ProducerRecord
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class ArenaMigreringGjennomforingKafkaProducerTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    context("migrerte gjennomføringer") {
        val producerClient = mockk<KafkaProducerClient<ByteArray, ByteArray?>>(relaxed = true)

        MulighetsrommetTestDomain(
            tiltakstyper = listOf(TiltakstypeFixtures.Oppfolging, TiltakstypeFixtures.EnkelAmo),
            avtaler = listOf(AvtaleFixtures.oppfolging),
            gjennomforinger = listOf(GjennomforingDboFixtures.Oppfolging1, GjennomforingDboFixtures.EnkelAmo),
        ) {
            queries.gjennomforing.setNavEnheter(GjennomforingDboFixtures.Oppfolging1.id, setOf(NavEnhetNummer("0400")))
        }.initialize(database.api)

        val gruppetiltak = Gruppe(
            id = GjennomforingDboFixtures.Oppfolging1.id,
            lopenummer = Tiltaksnummer("2025/1"),
            opprettetTidspunkt = Instant.now(),
            oppdatertTidspunkt = Instant.now(),
            tiltakskode = Tiltakskode.OPPFOLGING,
            arrangor = TiltaksgjennomforingV2Dto.Arrangor(ArrangorFixtures.underenhet1.organisasjonsnummer),
            navn = "Gjennomføring",
            startDato = LocalDate.of(2025, 1, 1),
            sluttDato = null,
            status = TiltaksgjennomforingV2Dto.Status.GJENNOMFORES,
            oppstart = GjennomforingOppstartstype.LOPENDE,
            pameldingType = GjennomforingPameldingType.DIREKTE_VEDTAK,
            tilgjengeligForArrangorFraOgMedDato = null,
            apentForPamelding = true,
            antallPlasser = 10,
            deltidsprosent = 100.0,
            oppmoteSted = null,
        )
        val enkeltplass = TiltaksgjennomforingV2Dto.Enkeltplass(
            id = GjennomforingDboFixtures.EnkelAmo.id,
            lopenummer = Tiltaksnummer("2025/2"),
            opprettetTidspunkt = Instant.now(),
            oppdatertTidspunkt = Instant.now(),
            tiltakskode = Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
            arrangor = TiltaksgjennomforingV2Dto.Arrangor(ArrangorFixtures.underenhet1.organisasjonsnummer),
            status = TiltaksgjennomforingV2Dto.Status.GJENNOMFORES,
            oppstart = GjennomforingOppstartstype.ENKELTPLASS,
            pameldingType = GjennomforingPameldingType.TRENGER_GODKJENNING,
        )

        val migrert = TiltakstypeService.Config(
            mapOf(
                Tiltakskode.OPPFOLGING to setOf(TiltakstypeFeature.MIGRERT),
                Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING to setOf(TiltakstypeFeature.MIGRERT),
            ),
        )

        fun createConsumer(
            tiltakstyper: TiltakstypeService,
            arenaAdapterClient: ArenaAdapterClient,
        ) = ArenaMigreringGjennomforingKafkaProducer(
            ArenaMigreringGjennomforingKafkaProducer.Config(
                producerTopic = "producer-topic",
            ),
            database.api,
            tiltakstyper,
            arenaAdapterClient,
            producerClient,
        )

        fun configureTiltakstypeService(
            migrert: TiltakstypeService.Config = TiltakstypeService.Config(),
        ): TiltakstypeService {
            return TiltakstypeService(migrert, database.admin)
        }

        afterEach {
            clearAllMocks()
        }

        test("skal ikke publisere gjennomføringer til migreringstopic før tiltakstype er migrert") {
            val arenaAdapterClient = mockk<ArenaAdapterClient>()
            coEvery { arenaAdapterClient.hentArenadata(gruppetiltak.id) } returns null

            val tiltakstyper = configureTiltakstypeService()

            val consumer = createConsumer(tiltakstyper, arenaAdapterClient)
            consumeGjennomforing(consumer, gruppetiltak)

            verify(exactly = 0) { producerClient.sendSync(any()) }
        }

        test("skal publisere gjennomføringer til migreringstopic når tiltakstype er migrert") {
            val arenaAdapterClient = mockk<ArenaAdapterClient>()
            coEvery { arenaAdapterClient.hentArenadata(gruppetiltak.id) } returns null

            val tiltakstyper = configureTiltakstypeService(migrert)

            val consumer = createConsumer(tiltakstyper, arenaAdapterClient)
            consumeGjennomforing(consumer, gruppetiltak)

            verify(exactly = 1) {
                producerClient.sendSync(
                    match {
                        it.shouldBeArenaMigreringTiltaksgjennomforingDto(
                            id = gruppetiltak.id,
                            arenaId = null,
                            ansvarligEnhet = "0400",
                        )
                    },
                )
            }
        }

        test("skal publisere enkeltplasser til migreringstopic når tiltakstype er migrert") {
            val arenaAdapterClient = mockk<ArenaAdapterClient>()
            coEvery { arenaAdapterClient.hentArenadata(enkeltplass.id) } returns null

            val tiltakstyper = configureTiltakstypeService(migrert)

            val consumer = createConsumer(tiltakstyper, arenaAdapterClient)
            consumeGjennomforing(consumer, enkeltplass)

            verify(exactly = 1) {
                producerClient.sendSync(
                    match {
                        it.shouldBeArenaMigreringTiltaksgjennomforingDto(
                            id = enkeltplass.id,
                            arenaId = null,
                            ansvarligEnhet = "0400",
                        )
                    },
                )
            }
        }

        test("skal inkludere eksisterende arenaId når gjennomføring allerede eksisterer i Arena") {
            val arenaAdapterClient = mockk<ArenaAdapterClient>()
            coEvery { arenaAdapterClient.hentArenadata(gruppetiltak.id) } returns ArenaTiltaksgjennomforingDto(
                arenaId = 123,
                status = "AVSLU",
            )

            val tiltakstyper = configureTiltakstypeService(migrert)

            val consumer = createConsumer(tiltakstyper, arenaAdapterClient)
            consumeGjennomforing(consumer, gruppetiltak)

            verify(exactly = 1) {
                producerClient.sendSync(
                    match {
                        it.shouldBeArenaMigreringTiltaksgjennomforingDto(
                            id = gruppetiltak.id,
                            arenaId = 123,
                            ansvarligEnhet = "0400",
                        )
                    },
                )
            }
        }

        test("publiserer gjennomføringer som mangler startdato med fallback til opprettet-dato") {
            val tiltakstyper = configureTiltakstypeService(migrert)
            val gjennomforing = GjennomforingDboFixtures.ArenaEnkelAmo.copy(
                startDato = null,
                sluttDato = null,
            )
            database.run {
                queries.gjennomforing.upsert(gjennomforing)
                session.execute(
                    queryOf(
                        "update gjennomforing set created_at = ? where id = ?::uuid",
                        Instant.parse("2026-12-01T23:30:00Z"),
                        gjennomforing.id,
                    ),
                )
            }

            val arenaAdapterClient = mockk<ArenaAdapterClient>()
            coEvery { arenaAdapterClient.hentArenadata(gjennomforing.id) } returns null
            val consumer = createConsumer(tiltakstyper, arenaAdapterClient)

            consumeGjennomforing(consumer, enkeltplass.copy(id = gjennomforing.id))

            val record = slot<ProducerRecord<ByteArray, ByteArray?>>()
            verify(exactly = 1) { producerClient.sendSync(capture(record)) }
            val melding = Json.decodeFromString<ArenaMigreringTiltaksgjennomforingDto>(
                requireNotNull(record.captured.value()).decodeToString(),
            )
            melding.startDato shouldBe LocalDate.of(2026, 12, 2)
        }
    }
})

private suspend fun consumeGjennomforing(
    consumer: ArenaMigreringGjennomforingKafkaProducer,
    gjennomforing: TiltaksgjennomforingV2Dto,
) {
    consumer.consume(gjennomforing.id.toString(), Json.encodeToJsonElement(gjennomforing))
}

private fun ProducerRecord<ByteArray, ByteArray?>.shouldBeArenaMigreringTiltaksgjennomforingDto(
    id: UUID,
    arenaId: Int?,
    ansvarligEnhet: String,
): Boolean {
    val decoded = value()?.let { Json.decodeFromString<ArenaMigreringTiltaksgjennomforingDto>(it.decodeToString()) }
    return checkEquals(key().decodeToString(), id.toString()) &&
        decoded != null &&
        checkEquals(decoded.arenaId, arenaId) &&
        checkEquals(decoded.enhet, ansvarligEnhet)
}

private fun <T> checkEquals(a: T, b: T): Boolean {
    check(a == b) {
        "Expected '$a' to be equal to '$b'"
    }

    return true
}
