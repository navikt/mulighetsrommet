package no.nav.mulighetsrommet.api.fixtures

import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.QueryContext
import no.nav.mulighetsrommet.api.domain.arrangor.Arrangor
import no.nav.mulighetsrommet.api.domain.avtale.Avtale
import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsatt
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhet
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhet
import no.nav.mulighetsrommet.api.domain.redaksjoneltinnhold.RedaksjoneltInnholdLenke
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.toKodeverk
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.tiltak.Tiltakstype
import no.nav.mulighetsrommet.api.domain.utdanning.Utdanningsprogram
import no.nav.mulighetsrommet.api.persistence.gjennomforing.GjennomforingDbo
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnDbo
import no.nav.mulighetsrommet.api.utbetaling.db.UtbetalingDbo
import no.nav.mulighetsrommet.api.utbetaling.db.UtbetalingLinjeDbo

data class MulighetsrommetTestDomain(
    val norgEnheter: List<NorgEnhet> = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
    val navEnheter: List<NavEnhet> = norgEnheter.map { it.toKodeverk() },
    val ansatte: List<NavAnsatt> = listOf(NavAnsattFixture.DonaldDuck, NavAnsattFixture.MikkeMus),
    val arrangorer: List<Arrangor> = listOf(
        ArrangorFixtures.hovedenhet,
        ArrangorFixtures.underenhet1,
        ArrangorFixtures.underenhet2,
    ),
    val tiltakstyper: List<Tiltakstype> = listOf(
        TiltakstypeFixtures.Oppfolging,
        TiltakstypeFixtures.Arbeidstrening,
        TiltakstypeFixtures.VTA,
        TiltakstypeFixtures.Jobbklubb,
        TiltakstypeFixtures.AFT,
        TiltakstypeFixtures.EnkelAmo,
        TiltakstypeFixtures.GruppeFagOgYrkesopplaering,
        TiltakstypeFixtures.GruppeAmo,
        TiltakstypeFixtures.DigitalOppfolging,
        TiltakstypeFixtures.ArbeidsrettetRehabilitering,
        TiltakstypeFixtures.NorskGrunnFOV,
        TiltakstypeFixtures.EnkelFagOgYrke,
    ),
    val regelverklenke: List<RedaksjoneltInnholdLenke> = listOf(),
    val prismodeller: List<Prismodell> = listOf(
        PrismodellFixtures.AnnenAvtaltPris,
        PrismodellFixtures.AnskaffetEnkeltplass,
        PrismodellFixtures.AvtaltPrisPerTimeOppfolging,
        PrismodellFixtures.ForhandsgodkjentAft,
        PrismodellFixtures.ForhandsgodkjentVtas,
    ),
    val avtaler: List<Avtale> = listOf(),
    val gjennomforinger: List<GjennomforingDbo> = listOf(),
    val deltakere: List<Deltaker> = listOf(),
    val tilsagn: List<TilsagnDbo> = listOf(),
    val utbetalinger: List<UtbetalingDbo> = listOf(),
    val utbetalingLinjer: List<UtbetalingLinjeDbo> = listOf(),
    val utdanningsprogram: List<Utdanningsprogram> = listOf(),
    val additionalSetup: (QueryContext.(MulighetsrommetTestDomain) -> Unit)? = null,
) {
    fun initialize(database: ApiDatabase): MulighetsrommetTestDomain = database.transaction {
        initialize()
    }

    context(tx: QueryContext)
    fun initialize(): MulighetsrommetTestDomain {
        with(tx) {
            utdanningsprogram.forEach { queries.utdanning.save(it) }
            norgEnheter.forEach { queries.enhet.save(it) }
            navEnheter.forEach { queries.navEnhet.save(it) }
            ansatte.forEach { queries.ansatt.save(it) }
            arrangorer.forEach { repository.arrangor.save(it) }
            tiltakstyper.forEach { repository.tiltakstype.save(it) }
            prismodeller.forEach { queries.prismodell.upsert(it) }
            regelverklenke.forEach { queries.regelverklenke.upsert(it) }
            avtaler.forEach { repository.avtale.save(it) }
            gjennomforinger.forEach { gjennomforing ->
                queries.gjennomforing.upsert(gjennomforing)
                // Sett gjennomforing FTS, siden den er brukt i andre søk (navn/tiltaksnavn)
                val tiltakstypeNavn = tiltakstyper.first { gjennomforing.tiltakskode == it.tiltakskode }.navn
                queries.gjennomforing.setFreeTextSearch(gjennomforing.id, listOf(gjennomforing.navn, tiltakstypeNavn))
            }
            deltakere.forEach { repository.deltaker.save(it) }
            tilsagn.forEach { queries.tilsagn.upsert(it) }
            utbetalinger.forEach { queries.utbetaling.upsert(it) }
            utbetalingLinjer.forEach { queries.utbetalingLinje.upsert(it) }
        }

        additionalSetup?.invoke(tx, this)

        return this
    }
}
