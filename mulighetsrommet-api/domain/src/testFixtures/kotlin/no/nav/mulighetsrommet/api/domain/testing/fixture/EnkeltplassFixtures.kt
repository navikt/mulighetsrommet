package no.nav.mulighetsrommet.api.domain.testing.fixture

import no.nav.mulighetsrommet.api.domain.gjennomforing.AnsvarligEnhet
import no.nav.mulighetsrommet.api.domain.gjennomforing.Enkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplassStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.Tiltaksnummer
import java.time.Instant
import java.util.UUID

object EnkeltplassFixtures {
    val gjennomforing = GjennomforingEnkeltplass(
        id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a01"),
        lopenummer = Tiltaksnummer("2026/10001"),
        tiltakstype = Gjennomforing.Tiltakstype(
            TiltakstypeFixtures.Amo.id,
            TiltakstypeFixtures.Amo.navn,
            TiltakstypeFixtures.Amo.tiltakskode,
        ),
        artskontokode = null,
        arrangor = Gjennomforing.ArrangorUnderenhet(
            ArrangorFixtures.underenhet1.id,
            ArrangorFixtures.underenhet1.organisasjonsnummer,
            ArrangorFixtures.underenhet1.navn,
            slettet = false,
        ),
        arena = null,
        navn = TiltakstypeFixtures.Amo.navn,
        status = GjennomforingEnkeltplassStatus.SoktInn,
        startDato = null,
        sluttDato = null,
        deltidsprosent = 100.0,
        antallPlasser = 1,
        opprettetTidspunkt = Instant.parse("2026-01-01T10:00:00Z"),
        oppdatertTidspunkt = Instant.parse("2026-01-01T10:00:00Z"),
        prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(
            id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a02"),
            totalbelop = 1000.NOK,
        ),
        oppstart = GjennomforingOppstartstype.ENKELTPLASS,
        pameldingType = GjennomforingPameldingType.TRENGER_GODKJENNING,
        ansvarligEnhet = AnsvarligEnhet(NavEnhetFixtures.Innlandet.enhetsnummer, NavEnhetFixtures.Innlandet.navn),
    )

    val okonomi = Totrinnskontroll(
        id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a03"),
        entityId = gjennomforing.id,
        type = TotrinnskontrollType.ENKELTPLASS_OKONOMI,
        status = TotrinnskontrollStatus.TIL_BEHANDLING,
        behandling = Totrinnskontroll.Behandling(
            utfortAv = NavAnsattFixture.DonaldDuck.navIdent,
            tidspunkt = Instant.parse("2026-01-01T10:00:00Z"),
            begrunnelse = "Skolepenger",
            aarsaker = emptyList(),
        ),
        beslutning = null,
    )

    val prisendring = Enkeltplass.Prisendring(
        prismodell = PrismodellFixtures.AnskaffetEnkeltplass.copy(
            id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a04"),
            totalbelop = 2000.NOK,
        ),
        totrinnskontroll = Totrinnskontroll(
            id = UUID.fromString("74ae4c11-58cf-4fc7-8fa4-b37c4ee61a05"),
            entityId = gjennomforing.id,
            type = TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
            status = TotrinnskontrollStatus.TIL_BEHANDLING,
            behandling = Totrinnskontroll.Behandling(
                utfortAv = NavAnsattFixture.DonaldDuck.navIdent,
                tidspunkt = Instant.parse("2026-01-01T10:00:00Z"),
                begrunnelse = "Skolepenger",
                aarsaker = emptyList(),
            ),
            beslutning = null,
        ),
    )
}
