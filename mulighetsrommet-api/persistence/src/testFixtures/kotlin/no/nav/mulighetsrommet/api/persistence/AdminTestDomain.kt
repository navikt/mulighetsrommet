package no.nav.mulighetsrommet.api.persistence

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

data class AdminTestDomain(
    val navEnheter: List<NorgEnhet> = listOf(NavEnhetFixtures.Innlandet, NavEnhetFixtures.Gjovik),
    val kodeverk: List<NavEnhet> = navEnheter.map { it.toKodeverk() },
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
    val utdanningsprogram: List<Utdanningsprogram> = listOf(),
    val additionalSetup: (SqlQueryContext.(AdminTestDomain) -> Unit)? = null,
) {
    context(tx: SqlQueryContext)
    fun initialize(): AdminTestDomain {
        with(tx) {
            utdanningsprogram.forEach { utdanning.save(it) }
            regelverklenke.forEach { redaksjoneltInnholdLenke.upsert(it) }
            navEnheter.forEach { norgEnhet.save(it) }
            kodeverk.forEach { navEnhet.save(it) }
            ansatte.forEach { navAnsatt.save(it) }
            arrangorer.forEach { arrangor.save(it) }
            tiltakstyper.forEach { tiltakstype.save(it) }
            prismodeller.forEach { prismodell.upsert(it) }
            avtaler.forEach { avtale.save(it) }
            gjennomforinger.forEach { dbo ->
                gjennomforing.upsert(dbo)
                // Sett gjennomforing FTS, siden den er brukt i andre søk (navn/tiltaksnavn)
                val tiltakstypeNavn = tiltakstyper.first { dbo.tiltakskode == it.tiltakskode }.navn
                gjennomforing.setFreeTextSearch(dbo.id, listOf(dbo.navn, tiltakstypeNavn))
            }
            deltakere.forEach { deltaker.save(it) }
        }

        additionalSetup?.invoke(tx, this)

        return this
    }
}
