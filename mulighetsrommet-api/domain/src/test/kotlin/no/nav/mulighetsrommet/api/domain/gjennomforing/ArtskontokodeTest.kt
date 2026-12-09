package no.nav.mulighetsrommet.api.domain.gjennomforing

import io.kotest.core.spec.style.FunSpec
import io.kotest.data.blocking.forAll
import io.kotest.data.row
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.domain.tiltak.PrismodellType
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.Tiltakskode

class ArtskontokodeTest : FunSpec({
    test("utleder artskontokode for Arena ut fra tiltakskode og oppstartstype") {
        forAll(
            row(
                Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
                Artskontokode.ARBEIDSMARKEDSOPPLAERING,
                Artskontokode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
            ),
            row(
                Tiltakskode.FAG_OG_YRKESOPPLAERING,
                Artskontokode.FAG_OG_YRKESOPPLAERING,
                Artskontokode.ENKELTPLASS_FAG_OG_YRKESOPPLAERING,
            ),
            row(
                Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                Artskontokode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                Artskontokode.ENKELTPLASS_NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            ),
            row(
                Tiltakskode.STUDIESPESIALISERING,
                Artskontokode.STUDIESPESIALISERING,
                Artskontokode.ENKELTPLASS_STUDIESPESIALISERING,
            ),
        ) { tiltakskode, gruppekode, enkeltplasskode ->
            utledArtskontokode(tiltakskode, GjennomforingOppstartstype.FELLES) shouldBe gruppekode
            utledArtskontokode(tiltakskode, GjennomforingOppstartstype.LOPENDE) shouldBe gruppekode
            utledArtskontokode(tiltakskode, GjennomforingOppstartstype.ENKELTPLASS) shouldBe enkeltplasskode
        }
    }

    test("prismodeller for enkeltplasser gir enkeltplass-artskontokode") {
        forAll(
            row(
                Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
                Artskontokode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
            ),
            row(
                Tiltakskode.FAG_OG_YRKESOPPLAERING,
                Artskontokode.ENKELTPLASS_FAG_OG_YRKESOPPLAERING,
            ),
            row(
                Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                Artskontokode.ENKELTPLASS_NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            ),
            row(
                Tiltakskode.STUDIESPESIALISERING,
                Artskontokode.ENKELTPLASS_STUDIESPESIALISERING,
            ),
        ) { tiltakskode, artskontokode ->
            utledArtskontokode(tiltakskode, PrismodellType.TILSAGN_PER_DELTAKER) shouldBe artskontokode
            utledArtskontokode(tiltakskode, PrismodellType.ANSKAFFET_ENKELTPLASS) shouldBe artskontokode
            utledArtskontokode(tiltakskode, PrismodellType.INGEN_KOSTNADER) shouldBe artskontokode
            utledArtskontokode(tiltakskode, PrismodellType.TILSKUDD_TIL_OPPLAERING) shouldBe artskontokode
        }
    }

    test("andre prismodeller gir artskontokode uten enkeltplass-prefiks") {
        forAll(
            row(PrismodellType.ANNEN_AVTALT_PRIS),
            row(PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_MANED),
            row(PrismodellType.FAST_SATS_PER_BENYTTET_PLASS_PER_MANED),
            row(PrismodellType.FAST_SATS_PER_AVTALT_PLASS_PER_MANED),
            row(PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_UKE),
            row(PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_HELE_UKE),
            row(PrismodellType.AVTALT_PRIS_PER_TIME_OPPFOLGING_PER_DELTAKER),
        ) { prismodellType ->
            utledArtskontokode(
                Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
                prismodellType,
            ) shouldBe Artskontokode.ARBEIDSMARKEDSOPPLAERING
            utledArtskontokode(
                Tiltakskode.FAG_OG_YRKESOPPLAERING,
                prismodellType,
            ) shouldBe Artskontokode.FAG_OG_YRKESOPPLAERING
            utledArtskontokode(
                Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                prismodellType,
            ) shouldBe Artskontokode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV
            utledArtskontokode(
                Tiltakskode.STUDIESPESIALISERING,
                prismodellType,
            ) shouldBe Artskontokode.STUDIESPESIALISERING
        }
    }

    test("returnerer null for tiltakskoder som foreløpig mangler artskontokode") {
        forAll(
            row(Tiltakskode.ARBEIDSFORBEREDENDE_TRENING),
            row(Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING),
            row(Tiltakskode.GRUPPE_ARBEIDSMARKEDSOPPLAERING),
            row(Tiltakskode.ENKELTPLASS_FAG_OG_YRKESOPPLAERING),
            row(Tiltakskode.GRUPPE_FAG_OG_YRKESOPPLAERING),
            row(Tiltakskode.HOYERE_UTDANNING),
            row(Tiltakskode.EKSPERTBISTAND),
        ) { tiltakskode ->
            utledArtskontokode(tiltakskode, GjennomforingOppstartstype.FELLES).shouldBeNull()
            utledArtskontokode(tiltakskode, GjennomforingOppstartstype.LOPENDE).shouldBeNull()
            utledArtskontokode(tiltakskode, GjennomforingOppstartstype.ENKELTPLASS).shouldBeNull()
            utledArtskontokode(tiltakskode, PrismodellType.TILSAGN_PER_DELTAKER).shouldBeNull()
            utledArtskontokode(tiltakskode, PrismodellType.ANSKAFFET_ENKELTPLASS).shouldBeNull()
            utledArtskontokode(tiltakskode, PrismodellType.INGEN_KOSTNADER).shouldBeNull()
            utledArtskontokode(tiltakskode, PrismodellType.TILSKUDD_TIL_OPPLAERING).shouldBeNull()
        }
    }
})
