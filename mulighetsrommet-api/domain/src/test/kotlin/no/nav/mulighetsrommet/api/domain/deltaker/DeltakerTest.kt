package no.nav.mulighetsrommet.api.domain.deltaker

import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.model.DeltakerStatus
import no.nav.mulighetsrommet.model.DeltakerStatusType
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class DeltakerTest : FunSpec({
    test("avgjør om deltakeren har deltatt ut fra status og sluttdato") {
        val sluttDato = LocalDate.of(2027, 2, 1)
        forAll(
            row(DeltakerStatusType.VENTER_PA_OPPSTART, sluttDato, false),
            row(DeltakerStatusType.DELTAR, null, true),
            row(DeltakerStatusType.AVBRUTT, null, false),
            row(DeltakerStatusType.AVBRUTT, sluttDato, true),
            row(DeltakerStatusType.FULLFORT, sluttDato, true),
            row(DeltakerStatusType.HAR_SLUTTET, sluttDato, true),
        ) { status, sluttdato, forventet ->
            DeltakerFixtures.createDeltaker(
                gjennomforingId = UUID.randomUUID(),
                status = status,
                startDato = LocalDate.of(2027, 1, 1),
                sluttDato = sluttdato,
                endretTidspunkt = Instant.parse("2027-02-02T00:00:00Z"),
            ).harDeltatt() shouldBe forventet
        }
    }

    test("tidspunkt avkortes til mikrosekunders presisjon ved opprettelse") {
        val tidspunktMedNanosekunder = Instant.parse("2023-03-01T00:00:00.123456789Z")
        val tidspunktAvkortetTilMikrosekunder = Instant.parse("2023-03-01T00:00:00.123456Z")

        val deltaker = Deltaker.opprett(
            id = UUID.randomUUID(),
            gjennomforingId = UUID.randomUUID(),
            startDato = null,
            sluttDato = null,
            registrertTidspunkt = tidspunktMedNanosekunder,
            endretTidspunkt = tidspunktMedNanosekunder,
            status = DeltakerStatus(
                type = DeltakerStatusType.DELTAR,
                aarsak = null,
                opprettetTidspunkt = tidspunktMedNanosekunder,
            ),
            deltakelsesmengder = listOf(),
            innholdAnnet = null,
            navVeileder = null,
        )

        deltaker.registrertTidspunkt shouldBe tidspunktAvkortetTilMikrosekunder
        deltaker.endretTidspunkt shouldBe tidspunktAvkortetTilMikrosekunder
        deltaker.status.opprettetTidspunkt shouldBe tidspunktAvkortetTilMikrosekunder
    }
})
