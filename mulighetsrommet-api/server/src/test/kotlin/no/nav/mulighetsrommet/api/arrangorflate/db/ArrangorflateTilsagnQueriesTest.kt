package no.nav.mulighetsrommet.api.arrangorflate.db

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateFilterDirection
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateTilsagnFilter
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.fixtures.MulighetsrommetTestDomain
import no.nav.mulighetsrommet.api.fixtures.TilsagnFixtures
import no.nav.mulighetsrommet.api.fixtures.setTilsagnStatus
import no.nav.mulighetsrommet.api.persistence.testing.fixture.GjennomforingDboFixtures
import no.nav.mulighetsrommet.api.shared.Pagination
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnStatus
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.database.kotest.extensions.ApiDatabaseTestListener
import no.nav.tiltak.okonomi.BestillingStatusType
import java.util.UUID

class ArrangorflateTilsagnQueriesTest : FunSpec({
    val database = extension(ApiDatabaseTestListener())

    val aft1 = GjennomforingDboFixtures.AFT1.copy(arrangorId = ArrangorFixtures.underenhet1.id)

    val vta1 = GjennomforingDboFixtures.VTA1.copy(arrangorId = ArrangorFixtures.underenhet1.id)

    val aftHosAnnenArrangor = GjennomforingDboFixtures.AFT1.copy(
        id = UUID.randomUUID(),
        arrangorId = ArrangorFixtures.underenhet2.id,
    )

    val tilsagnAft = TilsagnFixtures.createTilsagn(
        aft1.id,
        lopenummer = 1,
        type = TilsagnType.TILSAGN,
        bestillingStatus = BestillingStatusType.AKTIV,
    )
    val ekstratilsagnAft = TilsagnFixtures.createTilsagn(
        aft1.id,
        lopenummer = 2,
        type = TilsagnType.EKSTRATILSAGN,
        bestillingStatus = BestillingStatusType.AKTIV,
    ).copy(kostnadssted = NavEnhetFixtures.Gjovik.enhetsnummer)
    val investeringtilsagnAft = TilsagnFixtures.createTilsagn(
        aft1.id,
        lopenummer = 3,
        type = TilsagnType.INVESTERING,
        bestillingStatus = BestillingStatusType.AKTIV,
    ).copy(kostnadssted = NavEnhetFixtures.Oslo.enhetsnummer)
    val tilsagnIkkeGodkjent = TilsagnFixtures.createTilsagn(
        aft1.id,
        lopenummer = 6,
        type = TilsagnType.TILSAGN,
        bestillingStatus = BestillingStatusType.AKTIV,
    )
    val tilsagnVta = TilsagnFixtures.createTilsagn(
        vta1.id,
        lopenummer = 4,
        type = TilsagnType.TILSAGN,
        bestillingStatus = BestillingStatusType.AKTIV,
    ).copy(kostnadssted = NavEnhetFixtures.TiltakOslo.enhetsnummer)
    val tilsagnAnnenArrangor = TilsagnFixtures.createTilsagn(
        aftHosAnnenArrangor.id,
        lopenummer = 5,
        type = TilsagnType.TILSAGN,
        bestillingStatus = BestillingStatusType.AKTIV,
    )

    val domain = MulighetsrommetTestDomain(
        norgEnheter = listOf(
            NavEnhetFixtures.Innlandet,
            NavEnhetFixtures.Gjovik,
            NavEnhetFixtures.Oslo,
            NavEnhetFixtures.TiltakOslo,
        ),
        avtaler = listOf(AvtaleFixtures.AFT, AvtaleFixtures.VTA),
        gjennomforinger = listOf(aft1, vta1, aftHosAnnenArrangor),
        tilsagn = listOf(
            tilsagnAft,
            ekstratilsagnAft,
            investeringtilsagnAft,
            tilsagnVta,
            tilsagnAnnenArrangor,
            tilsagnIkkeGodkjent,
        ),
    ) {
        setTilsagnStatus(tilsagnAft, TilsagnStatus.GODKJENT)
        setTilsagnStatus(ekstratilsagnAft, TilsagnStatus.GODKJENT)
        setTilsagnStatus(investeringtilsagnAft, TilsagnStatus.GODKJENT)
        setTilsagnStatus(tilsagnVta, TilsagnStatus.GODKJENT)
        setTilsagnStatus(tilsagnAnnenArrangor, TilsagnStatus.GODKJENT)
    }

    beforeSpec {
        domain.initialize(database.api)
    }

    test("henter tilsagn sortert på tilsagnstype uten å feile") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                orderBy = ArrangorflateTilsagnFilter.OrderBy.TILSAGN,
            )

            result.items.map { it.type } shouldContainExactly listOf(
                TilsagnType.EKSTRATILSAGN,
                TilsagnType.INVESTERING,
                TilsagnType.TILSAGN,
                TilsagnType.TILSAGN,
            )
        }
    }

    test("sortering på tilsagnstype er synkende når direction er DESC") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                orderBy = ArrangorflateTilsagnFilter.OrderBy.TILSAGN,
                direction = ArrangorflateFilterDirection.DESC,
            )

            result.items.map { it.type } shouldContainExactly listOf(
                TilsagnType.TILSAGN,
                TilsagnType.TILSAGN,
                TilsagnType.INVESTERING,
                TilsagnType.EKSTRATILSAGN,
            )
        }
    }

    test("sortering på kostnadssted er stigende som standard") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                orderBy = ArrangorflateTilsagnFilter.OrderBy.KOSTNADSSTED,
            )

            result.items.map { it.id } shouldContainExactly listOf(
                ekstratilsagnAft.id,
                tilsagnAft.id,
                investeringtilsagnAft.id,
                tilsagnVta.id,
            )
        }
    }

    test("sortering på kostnadssted er synkende når direction er DESC") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                orderBy = ArrangorflateTilsagnFilter.OrderBy.KOSTNADSSTED,
                direction = ArrangorflateFilterDirection.DESC,
            )

            result.items.map { it.id } shouldContainExactly listOf(
                tilsagnVta.id,
                investeringtilsagnAft.id,
                tilsagnAft.id,
                ekstratilsagnAft.id,
            )
        }
    }

    test("henter kun tilsagn for arrangører man har tilgang til") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet2.organisasjonsnummer),
            )

            result.items.map { it.id } shouldContainExactlyInAnyOrder listOf(tilsagnAnnenArrangor.id)
        }
    }

    test("henter ingen tilsagn når man ikke har tilgang til noen arrangører") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(),
            )

            result.items.shouldBeEmpty()
        }
    }

    test("ekskluderer tilsagn med status som ikke er relevant for arrangørflate") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
            )

            result.items.map { it.id } shouldNotContainId tilsagnIkkeGodkjent.id
        }
    }

    test("søk filtrerer på gjennomføringens navn") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                search = "AFT",
            )

            result.items.map { it.id } shouldContainExactlyInAnyOrder listOf(
                tilsagnAft.id,
                ekstratilsagnAft.id,
                investeringtilsagnAft.id,
            )
        }
    }

    test("søk finner kostnadssted på navn og enhetsnummer") {
        database.run {
            val searchCases = listOf(
                "gJØv" to listOf(ekstratilsagnAft.id),
                "Nav Oslo" to listOf(investeringtilsagnAft.id),
                "0387" to listOf(tilsagnVta.id),
                "038" to listOf(tilsagnVta.id),
                "03" to listOf(investeringtilsagnAft.id, tilsagnVta.id),
            )

            searchCases.forEach { (search, expectedIds) ->
                val result = queries.arrangorflate.tilsagn.getFiltered(
                    arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                    search = search,
                )

                result.items.map { it.id } shouldContainExactlyInAnyOrder expectedIds
            }
        }
    }

    test("søk etter kostnadssted begrenses av arrangør og relevant status") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                search = "Innlandet",
            )

            result.items.map { it.id } shouldContainExactlyInAnyOrder listOf(tilsagnAft.id)
        }
    }

    test("blankt og manglende søk gir samme tilsagn") {
        database.run {
            val expectedIds = listOf(
                tilsagnAft.id,
                ekstratilsagnAft.id,
                investeringtilsagnAft.id,
                tilsagnVta.id,
            )
            val blankResult = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                search = "  \t ",
            )
            val nullResult = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                search = null,
            )

            blankResult.items.map { it.id } shouldContainExactlyInAnyOrder expectedIds
            nullResult.items.map { it.id } shouldContainExactlyInAnyOrder expectedIds
        }
    }

    test("søk med SQL-wildcardtegn behandler tegnene bokstavelig") {
        database.run {
            listOf("%", "_", "\\").forEach { search ->
                val result = queries.arrangorflate.tilsagn.getFiltered(
                    arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                    search = search,
                )

                result.items.map { it.id }.shouldBeEmpty()
            }
        }
    }

    test("søk beholder kostnadsstedsortering og totalCount ved paginering") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                search = "Oslo",
                pagination = Pagination.of(page = 1, size = 1),
                orderBy = ArrangorflateTilsagnFilter.OrderBy.KOSTNADSSTED,
            )

            result.items.map { it.id } shouldContainExactly listOf(investeringtilsagnAft.id)
            result.totalCount shouldBe 2
        }
    }

    test("paginering begrenser antall treff, men totalCount reflekterer alle treff") {
        database.run {
            val result = queries.arrangorflate.tilsagn.getFiltered(
                arrangorer = setOf(ArrangorFixtures.underenhet1.organisasjonsnummer),
                pagination = Pagination.of(page = 1, size = 2),
                orderBy = ArrangorflateTilsagnFilter.OrderBy.TILSAGN,
            )

            result.items.size shouldBe 2
            result.totalCount shouldBe 4
        }
    }
})

private infix fun Collection<UUID>.shouldNotContainId(id: UUID) {
    contains(id) shouldBe false
}
