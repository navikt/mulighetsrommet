package no.nav.mulighetsrommet.api.gjennomforing.mapper

import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.admin.testing.GjennomforingFixtures
import no.nav.mulighetsrommet.api.contracts.arenamigrering.ArenaTiltaksgjennomforingStatus
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplassStatus
import java.time.Instant
import java.time.LocalDate

class ArenaMigreringTiltaksgjennomforingMapperTest : FunSpec({
    val opprettetTidspunkt = Instant.parse("2026-12-01T23:30:00Z")

    test("skiller mellom avlyst og avbrutt enkeltplass i migreringsmeldingen") {
        forAll(
            row(GjennomforingEnkeltplassStatus.IkkeAktuell, ArenaTiltaksgjennomforingStatus.AVLYST),
            row(GjennomforingEnkeltplassStatus.Avbrutt, ArenaTiltaksgjennomforingStatus.AVBRUTT),
        ) { status, forventet ->
            val gjennomforing = GjennomforingFixtures.createGjennomforingEnkeltplass().copy(status = status)

            ArenaMigreringTiltaksgjennomforingMapper.from(gjennomforing, arenaId = null).status shouldBe forventet
        }
    }

    test("beholder oppgitte datoer i migreringsmeldingen") {
        val gjennomforing = GjennomforingFixtures.createGjennomforingArena().copy(
            startDato = LocalDate.of(2027, 1, 15),
            sluttDato = LocalDate.of(2027, 6, 30),
            opprettetTidspunkt = opprettetTidspunkt,
        )

        val melding = ArenaMigreringTiltaksgjennomforingMapper.from(gjennomforing, arenaId = null)

        melding.startDato shouldBe LocalDate.of(2027, 1, 15)
        melding.sluttDato shouldBe LocalDate.of(2027, 6, 30)
    }

    test("bruker opprettet dato i norsk tid kun i migreringsmeldingen når startdato mangler") {
        forAll(
            row<Gjennomforing>(
                GjennomforingFixtures.createGjennomforingArena().copy(
                    startDato = null,
                    sluttDato = null,
                    opprettetTidspunkt = opprettetTidspunkt,
                ),
            ),
            row<Gjennomforing>(
                GjennomforingFixtures.createGjennomforingEnkeltplass(
                    startDato = null,
                    sluttDato = null,
                    opprettetTidspunkt = opprettetTidspunkt,
                ),
            ),
        ) { gjennomforing ->
            val melding = ArenaMigreringTiltaksgjennomforingMapper.from(gjennomforing, arenaId = 123)

            melding.startDato shouldBe LocalDate.of(2026, 12, 2)
            melding.sluttDato shouldBe null
            melding.arenaId shouldBe 123
            gjennomforing.startDato shouldBe null
            gjennomforing.sluttDato shouldBe null
        }
    }
})
