package no.nav.mulighetsrommet.api.domain.testing.fixture

import no.nav.mulighetsrommet.api.domain.gjennomforing.Enkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplassStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.NOK
import java.util.UUID

object EnkeltplassFixtures {
    val gjennomforing = Enkeltplass.Gjennomforing(
        id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a01"),
        tiltakskode = TiltakstypeFixtures.Amo.tiltakskode,
        artskontokode = null,
        arrangorId = ArrangorFixtures.underenhet1.id,
        ansvarligEnhet = NavEnhetFixtures.Innlandet.enhetsnummer,
        navn = TiltakstypeFixtures.Amo.navn,
        status = GjennomforingEnkeltplassStatus.SoktInn,
        startDato = null,
        sluttDato = null,
        deltidsprosent = 100.0,
        antallPlasser = 1,
        arena = null,
    )

    val prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(
        id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a02"),
        totalbelop = 1000.NOK,
    )

    val okonomi = Totrinnskontroll.opprett(
        id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a03"),
        entityId = gjennomforing.id,
        type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
        behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
        behandletBegrunnelse = "Skolepenger",
    )

    val prisendring = Enkeltplass.Prisendring(
        prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(
            id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a04"),
            totalbelop = 2000.NOK,
        ),
        totrinnskontroll = Totrinnskontroll.opprett(
            id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a05"),
            entityId = gjennomforing.id,
            type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
            behandletAv = NavAnsattFixture.DonaldDuck.navIdent,
            behandletBegrunnelse = "Skolepenger",
        ),
    )
}
