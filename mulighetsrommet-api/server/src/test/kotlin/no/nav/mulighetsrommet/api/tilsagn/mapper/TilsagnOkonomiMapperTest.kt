package no.nav.mulighetsrommet.api.tilsagn.mapper

import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.admin.testing.GjennomforingFixtures
import no.nav.mulighetsrommet.api.domain.gjennomforing.Artskontokode
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.tiltak.okonomi.Artskonto
import java.time.LocalDate

class TilsagnOkonomiMapperTest : FunSpec({
    val periode2026 = Periode(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1))
    val periode2027 = Periode(LocalDate.of(2027, 1, 1), LocalDate.of(2028, 1, 1))

    test("gjennomføringer med tilsagn per deltaker benytter enkeltplass-artskonto fra og med 2027") {
        forAll(
            row(
                Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
                Artskonto.ARBEIDSMARKEDSOPPLAERING,
                Artskonto.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
            ),
            row(
                Tiltakskode.FAG_OG_YRKESOPPLAERING,
                Artskonto.FAG_OG_YRKESOPPLAERING,
                Artskonto.ENKELTPLASS_FAG_OG_YRKESOPPLAERING,
            ),
            row(
                Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                Artskonto.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                Artskonto.ENKELTPLASS_NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            ),
            row(
                Tiltakskode.STUDIESPESIALISERING,
                Artskonto.STUDIESPESIALISERING,
                Artskonto.ENKELTPLASS_STUDIESPESIALISERING,
            ),
        ) { tiltakskode, artskonto2026, artskonto2027 ->
            val gjennomforing = GjennomforingFixtures.createGjennomforingAvtale(
                tiltakskode = tiltakskode,
                prismodell = PrismodellFixtures.AnnenAvtaltPrisTilsagnPerDeltaker,
            )

            TilsagnOkonomiMapper.toArtskonto(gjennomforing, periode2026) shouldBe artskonto2026
            TilsagnOkonomiMapper.toArtskonto(gjennomforing, periode2027) shouldBe artskonto2027
            TilsagnOkonomiMapper.toArtskonto(
                gjennomforing,
                Periode(LocalDate.of(2028, 1, 1), LocalDate.of(2029, 1, 1)),
            ) shouldBe artskonto2027
        }
    }

    test("andre prismodeller på avtalte gjennomføringer beholder artskonto i 2027") {
        forAll(
            row(Tiltakskode.ARBEIDSMARKEDSOPPLAERING, Artskonto.ARBEIDSMARKEDSOPPLAERING),
            row(Tiltakskode.FAG_OG_YRKESOPPLAERING, Artskonto.FAG_OG_YRKESOPPLAERING),
            row(Tiltakskode.STUDIESPESIALISERING, Artskonto.STUDIESPESIALISERING),
        ) { tiltakskode, artskonto ->
            val gjennomforing = GjennomforingFixtures.createGjennomforingAvtale(
                tiltakskode = tiltakskode,
                prismodell = PrismodellFixtures.AnnenAvtaltPris,
            )

            TilsagnOkonomiMapper.toArtskonto(gjennomforing, periode2026) shouldBe artskonto
            TilsagnOkonomiMapper.toArtskonto(gjennomforing, periode2027) shouldBe artskonto
        }
    }

    test("enkeltplasser med andre prismodeller beholder enkeltplass-artskonto begge år") {
        val gjennomforing = GjennomforingFixtures.createGjennomforingEnkeltplass(
            tiltakskode = Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            prismodell = PrismodellFixtures.TilskuddTilOpplaering,
        )

        TilsagnOkonomiMapper.toArtskonto(
            gjennomforing,
            periode2026,
        ) shouldBe Artskonto.ENKELTPLASS_NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV
        TilsagnOkonomiMapper.toArtskonto(
            gjennomforing,
            periode2027,
        ) shouldBe Artskonto.ENKELTPLASS_NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV
    }

    test("lagret artskontokode endrer ikke artskonto for tilsagnsperioden") {
        val gjennomforing = GjennomforingFixtures.createGjennomforingAvtale(
            tiltakskode = Tiltakskode.STUDIESPESIALISERING,
            prismodell = PrismodellFixtures.AnnenAvtaltPrisTilsagnPerDeltaker,
        ).copy(artskontokode = Artskontokode.ENKELTPLASS_STUDIESPESIALISERING)

        TilsagnOkonomiMapper.toArtskonto(gjennomforing, periode2026) shouldBe Artskonto.STUDIESPESIALISERING
        TilsagnOkonomiMapper.toArtskonto(gjennomforing, periode2027) shouldBe Artskonto.ENKELTPLASS_STUDIESPESIALISERING
    }
})
