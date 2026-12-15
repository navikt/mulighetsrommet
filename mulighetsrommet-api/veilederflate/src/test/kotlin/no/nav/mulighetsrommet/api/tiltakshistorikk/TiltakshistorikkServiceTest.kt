package no.nav.mulighetsrommet.api.tiltakshistorikk

import arrow.core.Either
import arrow.core.right
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import no.nav.mulighetsrommet.api.clients.amtDeltaker.AmtDeltakerClient
import no.nav.mulighetsrommet.api.clients.amtDeltaker.DeltakelseFraKomet
import no.nav.mulighetsrommet.api.clients.amtDeltaker.DeltakelserResponse
import no.nav.mulighetsrommet.api.clients.pdl.HentHistoriskeIdenterPdlQuery
import no.nav.mulighetsrommet.api.clients.pdl.IdentGruppe
import no.nav.mulighetsrommet.api.clients.pdl.IdentInformasjon
import no.nav.mulighetsrommet.api.clients.pdl.PdlIdent
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.api.veilederflate.Deltakelse
import no.nav.mulighetsrommet.api.veilederflate.DeltakelsePeriode
import no.nav.mulighetsrommet.api.veilederflate.DeltakelseStatus
import no.nav.mulighetsrommet.api.veilederflate.DeltakelseTilstand
import no.nav.mulighetsrommet.api.veilederflate.DeltakelseTiltakstype
import no.nav.mulighetsrommet.model.ArenaDeltakerStatus
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.tokenprovider.AccessType
import no.nav.tiltak.historikk.TiltakshistorikkClient
import no.nav.tiltak.historikk.TiltakshistorikkV2Dto
import no.nav.tiltak.historikk.TiltakshistorikkV2Dto.Arrangor
import no.nav.tiltak.historikk.TiltakshistorikkV2Response
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class TiltakshistorikkServiceTest : FunSpec({
    val gjennomforingId = UUID.randomUUID()
    val gjennomforingNavn = "Oppfølging"

    val tiltakshistorikkOppfolging = TiltakshistorikkV2Dto.TeamKometDeltakelse(
        id = UUID.randomUUID(),
        tiltakstype = TiltakshistorikkV2Dto.TeamKometDeltakelse.Tiltakstype(
            tiltakskode = TiltakshistorikkV2Dto.TeamKometDeltakelse.Tiltakskode.OPPFOLGING,
            navn = TiltakstypeFixtures.Oppfolging.navn,
        ),
        gjennomforing = TiltakshistorikkV2Dto.Gjennomforing(
            id = gjennomforingId,
            navn = gjennomforingNavn,
            deltidsprosent = 100f,
        ),
        norskIdent = NorskIdent("12345678910"),
        status = TiltakshistorikkV2Dto.TeamKometDeltakelse.Status(
            type = DeltakerStatusType.VENTELISTE,
            opprettetTidspunkt = LocalDateTime.of(2018, 12, 3, 0, 0),
            aarsak = null,
        ),
        startDato = LocalDate.of(2018, 12, 3),
        sluttDato = LocalDate.of(2019, 12, 3),
        tittel = "Oppfølging hos Hovedenhet AS",
        arrangor = Arrangor(
            hovedenhet = TiltakshistorikkV2Dto.Virksomhet(Organisasjonsnummer("123456789"), "Hovedenhet AS"),
            underenhet = TiltakshistorikkV2Dto.Virksomhet(Organisasjonsnummer("976663934"), "Underenhet 1 AS"),
        ),
        deltidsprosent = 100f,
        dagerPerUke = 5f,
        deltakelsesmengder = listOf(),
        opprettetTidspunkt = Instant.parse("2018-12-03T00:00:00Z"),
        oppdatertTidspunkt = Instant.parse("2018-12-03T00:00:00Z"),
    )

    val tiltakshistorikkIps = TiltakshistorikkV2Dto.ArenaDeltakelse(
        id = UUID.randomUUID(),
        arenaId = 1,
        norskIdent = NorskIdent("12345678910"),
        status = ArenaDeltakerStatus.VENTELISTE,
        startDato = LocalDate.of(2018, 12, 3),
        sluttDato = LocalDate.of(2019, 12, 3),
        tiltakstype = TiltakshistorikkV2Dto.ArenaDeltakelse.Tiltakstype(
            tiltakskode = "IPSUNG",
            navn = "IPS (Individuell jobbstøtte)",
        ),
        gjennomforing = TiltakshistorikkV2Dto.Gjennomforing(
            id = UUID.randomUUID(),
            navn = "IPS",
            deltidsprosent = 100f,
        ),
        tittel = "IPS (Individuell jobbstøtte) hos Underenhet 1 AS",
        arrangor = Arrangor(
            hovedenhet = TiltakshistorikkV2Dto.Virksomhet(Organisasjonsnummer("123456789"), "Hovedenhet AS"),
            underenhet = TiltakshistorikkV2Dto.Virksomhet(Organisasjonsnummer("976663934"), "Underenhet 1 AS"),
        ),
        deltidsprosent = 100f,
        dagerPerUke = 5f,
        opprettetTidspunkt = Instant.parse("2018-12-03T00:00:00Z"),
        oppdatertTidspunkt = Instant.parse("2018-12-03T00:00:00Z"),
    )

    val tiltakshistorikkArbeidstrening = TiltakshistorikkV2Dto.TeamTiltakAvtale(
        norskIdent = NorskIdent("12345678910"),
        startDato = LocalDate.of(2020, 1, 1),
        sluttDato = LocalDate.of(2021, 12, 31),
        id = UUID.randomUUID(),
        tiltakstype = TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakstype(
            tiltakskode = TiltakshistorikkV2Dto.TeamTiltakAvtale.Tiltakskode.ARBEIDSTRENING,
            navn = "Arbeidstrening",
        ),
        status = TiltakshistorikkV2Dto.TeamTiltakAvtale.Status.GJENNOMFORES,
        tittel = "Arbeidstrening hos Underenhet 2 AS",
        stillingsprosent = 100f,
        dagerPerUke = 5f,
        arbeidsgiver = TiltakshistorikkV2Dto.Virksomhet(
            organisasjonsnummer = ArrangorFixtures.underenhet2.organisasjonsnummer,
            navn = "Underenhet 2 AS",
        ),
        opprettetTidspunkt = Instant.parse("2020-01-01T00:00:00Z"),
        oppdatertTidspunkt = Instant.parse("2020-01-01T00:00:00Z"),
    )

    val deltakelseOppfolgingFraKomet = DeltakelseFraKomet(
        deltakerId = tiltakshistorikkOppfolging.id,
        deltakerlisteId = tiltakshistorikkOppfolging.gjennomforing.id,
        tittel = "Oppfølging hos Fretex AS",
        tiltakstype = DeltakelserResponse.Tiltakstype(
            navn = TiltakstypeFixtures.Oppfolging.navn,
            tiltakskode = Tiltakskode.OPPFOLGING,
        ),
        status = DeltakelseFraKomet.Status(
            type = DeltakerStatusType.VENTELISTE,
            visningstekst = "Venteliste",
            aarsak = null,
        ),
        periode = DeltakelseFraKomet.Periode(
            startdato = LocalDate.of(2019, 1, 1),
            sluttdato = LocalDate.of(2019, 12, 3),
        ),
        innsoktDato = LocalDate.of(2018, 12, 3),
        sistEndretDato = LocalDate.of(2018, 12, 5),
        oppstartstype = GjennomforingOppstartstype.LOPENDE,
    )

    val deltakelseOppfolging = Deltakelse.TiltaksadministrasjonDeltakelse(
        id = tiltakshistorikkOppfolging.id,
        tilstand = DeltakelseTilstand.AKTIV,
        tittel = "Oppfølging hos Fretex AS",
        tiltakstype = DeltakelseTiltakstype(TiltakstypeFixtures.Oppfolging.navn),
        tiltakskode = Tiltakskode.OPPFOLGING,
        status = DeltakelseStatus(
            type = DataElement.Status("Venteliste", DataElement.Status.Variant.ALT_1),
            aarsak = null,
        ),
        periode = DeltakelsePeriode(
            startDato = LocalDate.of(2019, 1, 1),
            sluttDato = LocalDate.of(2019, 12, 3),
        ),
        sistEndretDato = LocalDate.of(2018, 12, 5),
        innsoktDato = LocalDate.of(2018, 12, 3),
        gjennomforingId = tiltakshistorikkOppfolging.gjennomforing.id,
        infoMeldingStatus = Deltakelse.TiltaksadministrasjonDeltakelse.InfoMeldingStatus.VENTELISTE,
        oppstartstype = GjennomforingOppstartstype.LOPENDE,
    )
    val deltakelseIps = Deltakelse.ArenaDeltakelse(
        id = tiltakshistorikkIps.id,
        tilstand = DeltakelseTilstand.AKTIV,
        tittel = "IPS (Individuell jobbstøtte) hos Underenhet 1 AS",
        tiltakstype = DeltakelseTiltakstype("IPS (Individuell jobbstøtte)"),
        status = DeltakelseStatus(
            type = DataElement.Status("Venteliste", DataElement.Status.Variant.ALT_1),
            aarsak = null,
        ),
        periode = DeltakelsePeriode(
            startDato = LocalDate.of(2018, 12, 3),
            sluttDato = LocalDate.of(2019, 12, 3),
        ),
    )
    val deltakelseArbeidstrening = Deltakelse.TiltakArbeidsgiverDeltakelse(
        id = tiltakshistorikkArbeidstrening.id,
        tilstand = DeltakelseTilstand.AKTIV,
        tittel = "Arbeidstrening hos Underenhet 2 AS",
        tiltakstype = DeltakelseTiltakstype("Arbeidstrening"),
        status = DeltakelseStatus(
            type = DataElement.Status("Gjennomføres", DataElement.Status.Variant.BLANK),
            aarsak = null,
        ),
        periode = DeltakelsePeriode(
            startDato = LocalDate.of(2020, 1, 1),
            sluttDato = LocalDate.of(2021, 12, 31),
        ),
    )

    val historiskeIdenterQuery: HentHistoriskeIdenterPdlQuery = mockk()
    val tiltakshistorikkClient: TiltakshistorikkClient = mockk()
    val amtDeltakerClient: AmtDeltakerClient = mockk()

    fun createTiltakshistorikkService() = TiltakshistorikkService(
        historiskeIdenterQuery = historiskeIdenterQuery,
        amtDeltakerClient = amtDeltakerClient,
        tiltakshistorikkClient = tiltakshistorikkClient,
    )

    coEvery { historiskeIdenterQuery.hentHistoriskeIdenter(any(), any()) } returns listOf(
        IdentInformasjon(
            ident = PdlIdent("12345678910"),
            gruppe = IdentGruppe.FOLKEREGISTERIDENT,
            historisk = false,
        ),
    ).right()

    test("henter historikk for bruker basert på person id") {
        coEvery { tiltakshistorikkClient.getHistorikk(any()) } returns TiltakshistorikkV2Response(
            historikk = listOf(tiltakshistorikkOppfolging, tiltakshistorikkIps, tiltakshistorikkArbeidstrening),
        ).right()

        coEvery { amtDeltakerClient.hentDeltakelser(any(), any()) } returns Either.Right(
            DeltakelserResponse(
                aktive = listOf(deltakelseOppfolgingFraKomet),
                historikk = emptyList(),
            ),
        )

        val historikkService = createTiltakshistorikkService()

        val historikk = historikkService.hentHistorikk(
            NorskIdent("12345678910"),
            AccessType.OBO.AzureAd("token"),
        )

        historikk shouldBe Deltakelser(
            meldinger = setOf(),
            aktive = listOf(deltakelseArbeidstrening, deltakelseOppfolging, deltakelseIps),
            historiske = emptyList(),
        )
    }

    test("inkluderer deltakelser fra komet når de ikke finnes i tiltakshistorikken") {
        coEvery { tiltakshistorikkClient.getHistorikk(any()) } returns TiltakshistorikkV2Response(
            historikk = listOf(tiltakshistorikkIps),
        ).right()

        coEvery { amtDeltakerClient.hentDeltakelser(any(), any()) } returns Either.Right(
            DeltakelserResponse(
                aktive = listOf(deltakelseOppfolgingFraKomet),
                historikk = emptyList(),
            ),
        )

        val historikkService = createTiltakshistorikkService()

        val historikk = historikkService.hentHistorikk(
            NorskIdent("12345678910"),
            AccessType.OBO.AzureAd("token"),
        )

        historikk shouldBe Deltakelser(
            meldinger = setOf(),
            aktive = listOf(deltakelseOppfolging, deltakelseIps),
            historiske = emptyList(),
        )
    }

    test("ikke inkluder informasjon om påmelding når deltakelse er avsluttet") {
        coEvery { tiltakshistorikkClient.getHistorikk(any()) } returns TiltakshistorikkV2Response(
            historikk = listOf(tiltakshistorikkIps),
        ).right()

        coEvery { amtDeltakerClient.hentDeltakelser(any(), any()) } returns Either.Right(
            DeltakelserResponse(
                aktive = listOf(
                    deltakelseOppfolgingFraKomet.copy(
                        status = DeltakelseFraKomet.Status(
                            type = DeltakerStatusType.HAR_SLUTTET,
                            visningstekst = "Har sluttet",
                            aarsak = null,
                        ),
                    ),
                ),
                historikk = emptyList(),
            ),
        )

        val historikkService = createTiltakshistorikkService()

        val historikk = historikkService.hentHistorikk(
            NorskIdent("12345678910"),
            AccessType.OBO.AzureAd("token"),
        )

        historikk shouldBe Deltakelser(
            meldinger = setOf(),
            aktive = listOf(
                deltakelseOppfolging.copy(
                    tilstand = DeltakelseTilstand.AVSLUTTET,
                    status = DeltakelseStatus(
                        type = DataElement.Status("Har sluttet", DataElement.Status.Variant.ALT_1),
                        aarsak = null,
                    ),
                    infoMeldingStatus = null,
                ),
                deltakelseIps,
            ),
            historiske = emptyList(),
        )
    }

    test("viser kun deltakelser fra tiltakshistorikken når det ikke returneres deltakelser fra komet") {
        coEvery { tiltakshistorikkClient.getHistorikk(any()) } returns TiltakshistorikkV2Response(
            historikk = listOf(tiltakshistorikkIps),
        ).right()

        coEvery { amtDeltakerClient.hentDeltakelser(any(), any()) } returns Either.Right(
            DeltakelserResponse(
                aktive = listOf(),
                historikk = emptyList(),
            ),
        )

        val historikkService = createTiltakshistorikkService()

        val historikk = historikkService.hentHistorikk(
            NorskIdent("12345678910"),
            AccessType.OBO.AzureAd("token"),
        )

        historikk shouldBe Deltakelser(
            meldinger = setOf(),
            aktive = listOf(deltakelseIps),
            historiske = emptyList(),
        )
    }

    test("viser deltakelser fra Ekspertbistand som aktive eller historiske basert på status") {
        val gjennomfores = TiltakshistorikkV2Dto.EkspertbistandDeltakelse(
            norskIdent = NorskIdent("12345678910"),
            startDato = LocalDate.of(2025, 3, 1),
            sluttDato = LocalDate.of(2025, 6, 30),
            opprettetTidspunkt = Instant.parse("2025-02-15T10:00:00Z"),
            oppdatertTidspunkt = Instant.parse("2025-03-01T08:00:00Z"),
            id = UUID.randomUUID(),
            tittel = "Ekspertbistand hos Underenhet 2 AS",
            tiltakstype = TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Tiltakstype(
                tiltakskode = TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Tiltakskode.EKSPERTBISTAND,
                navn = "Ekspertbistand",
            ),
            status = TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.GJENNOMFORES,
            arbeidsgiver = TiltakshistorikkV2Dto.Virksomhet(
                organisasjonsnummer = ArrangorFixtures.underenhet2.organisasjonsnummer,
                navn = "Underenhet 2 AS",
            ),
        )
        val avbrutt = gjennomfores.copy(
            id = UUID.randomUUID(),
            startDato = LocalDate.of(2024, 1, 1),
            sluttDato = LocalDate.of(2024, 2, 1),
            status = TiltakshistorikkV2Dto.EkspertbistandDeltakelse.Status.AVBRUTT,
        )
        coEvery { tiltakshistorikkClient.getHistorikk(any()) } returns TiltakshistorikkV2Response(
            historikk = listOf(avbrutt, gjennomfores),
        ).right()

        coEvery { amtDeltakerClient.hentDeltakelser(any(), any()) } returns Either.Right(
            DeltakelserResponse(
                aktive = listOf(),
                historikk = emptyList(),
            ),
        )

        val historikkService = createTiltakshistorikkService()

        val historikk = historikkService.hentHistorikk(
            NorskIdent("12345678910"),
            AccessType.OBO.AzureAd("token"),
        )

        historikk shouldBe Deltakelser(
            meldinger = setOf(),
            aktive = listOf(
                Deltakelse.EkspertbistandDeltakelse(
                    id = gjennomfores.id,
                    tilstand = DeltakelseTilstand.AKTIV,
                    tittel = "Ekspertbistand hos Underenhet 2 AS",
                    tiltakstype = DeltakelseTiltakstype("Ekspertbistand"),
                    status = DeltakelseStatus(
                        type = DataElement.Status("Gjennomføres", DataElement.Status.Variant.BLANK),
                        aarsak = null,
                    ),
                    periode = DeltakelsePeriode(
                        startDato = LocalDate.of(2025, 3, 1),
                        sluttDato = LocalDate.of(2025, 6, 30),
                    ),
                ),
            ),
            historiske = listOf(
                Deltakelse.EkspertbistandDeltakelse(
                    id = avbrutt.id,
                    tilstand = DeltakelseTilstand.AVSLUTTET,
                    tittel = "Ekspertbistand hos Underenhet 2 AS",
                    tiltakstype = DeltakelseTiltakstype("Ekspertbistand"),
                    status = DeltakelseStatus(
                        type = DataElement.Status("Avbrutt", DataElement.Status.Variant.NEUTRAL),
                        aarsak = null,
                    ),
                    periode = DeltakelsePeriode(
                        startDato = LocalDate.of(2024, 1, 1),
                        sluttDato = LocalDate.of(2024, 2, 1),
                    ),
                ),
            ),
        )
    }

    test("sorterer deltakelser basert nyeste startdato") {
        coEvery { tiltakshistorikkClient.getHistorikk(any()) } returns TiltakshistorikkV2Response(
            historikk = listOf(tiltakshistorikkIps, tiltakshistorikkOppfolging),
        ).right()

        val deltakelseOppfolgingUtenStartdato = deltakelseOppfolgingFraKomet.copy(
            deltakerId = UUID.randomUUID(),
            status = DeltakelseFraKomet.Status(type = DeltakerStatusType.KLADD, visningstekst = "Kladd"),
            periode = null,
        )

        coEvery { amtDeltakerClient.hentDeltakelser(any(), any()) } returns Either.Right(
            DeltakelserResponse(
                aktive = listOf(deltakelseOppfolgingFraKomet, deltakelseOppfolgingUtenStartdato),
                historikk = emptyList(),
            ),
        )

        val historikkService = createTiltakshistorikkService()

        val historikk = historikkService.hentHistorikk(
            NorskIdent("12345678910"),
            AccessType.OBO.AzureAd("token"),
        )

        val expectedDeltakelseUtenStartdato = deltakelseOppfolging.copy(
            id = deltakelseOppfolgingUtenStartdato.deltakerId,
            periode = DeltakelsePeriode(null, null),
            tilstand = DeltakelseTilstand.KLADD,
            status = DeltakelseStatus(
                type = DataElement.Status("Kladd", DataElement.Status.Variant.WARNING),
                aarsak = null,
            ),
            gjennomforingId = deltakelseOppfolging.gjennomforingId,
            infoMeldingStatus = Deltakelse.TiltaksadministrasjonDeltakelse.InfoMeldingStatus.KLADD,
        )
        historikk shouldBe Deltakelser(
            meldinger = setOf(),
            aktive = listOf(expectedDeltakelseUtenStartdato, deltakelseOppfolging, deltakelseIps),
            historiske = emptyList(),
        )
    }

    context("enkeltplasser fra Komet") {
        val tiltakshistorikkEnkelAmo = TiltakshistorikkV2Dto.TeamKometDeltakelse(
            id = UUID.randomUUID(),
            norskIdent = NorskIdent("12345678910"),
            status = TiltakshistorikkV2Dto.TeamKometDeltakelse.Status(
                type = DeltakerStatusType.VENTELISTE,
                opprettetTidspunkt = LocalDateTime.of(2018, 12, 3, 0, 0),
                aarsak = null,
            ),
            startDato = LocalDate.of(2018, 12, 3),
            sluttDato = LocalDate.of(2019, 12, 3),
            tittel = "Enkel AMO hos Underenhet 1 AS",
            tiltakstype = TiltakshistorikkV2Dto.TeamKometDeltakelse.Tiltakstype(
                tiltakskode = TiltakshistorikkV2Dto.TeamKometDeltakelse.Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
                navn = TiltakstypeFixtures.EnkelAmo.navn,
            ),
            gjennomforing = TiltakshistorikkV2Dto.Gjennomforing(
                id = UUID.randomUUID(),
                navn = "Tilfeldig enkeltplass fra Komet",
                deltidsprosent = 100f,
            ),
            arrangor = Arrangor(
                hovedenhet = TiltakshistorikkV2Dto.Virksomhet(Organisasjonsnummer("123456789"), "Hovedenhet AS"),
                underenhet = TiltakshistorikkV2Dto.Virksomhet(Organisasjonsnummer("976663934"), "Underenhet 1 AS"),
            ),
            deltidsprosent = 100f,
            dagerPerUke = 5f,
            deltakelsesmengder = listOf(),
            opprettetTidspunkt = Instant.parse("2018-12-03T00:00:00Z"),
            oppdatertTidspunkt = Instant.parse("2018-12-03T00:00:00Z"),
        )

        val deltakelseEnkelAmo = DeltakelseFraKomet(
            deltakerId = UUID.randomUUID(),
            deltakerlisteId = UUID.randomUUID(),
            tittel = "Tilfeldig enkeltplass fra Komet",
            tiltakstype = DeltakelserResponse.Tiltakstype(
                navn = TiltakstypeFixtures.EnkelAmo.navn,
                tiltakskode = Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
            ),
            status = DeltakelseFraKomet.Status(
                type = DeltakerStatusType.VENTELISTE,
                visningstekst = "Venteliste",
                aarsak = null,
            ),
            periode = DeltakelseFraKomet.Periode(
                startdato = LocalDate.of(2019, 1, 1),
                sluttdato = LocalDate.of(2019, 12, 3),
            ),
            innsoktDato = LocalDate.of(2018, 12, 3),
            sistEndretDato = LocalDate.of(2018, 12, 5),
            oppstartstype = GjennomforingOppstartstype.ENKELTPLASS,
        )

        test("viser enkeltplasser fra Komet uten duplikater fra tiltakshistorikken") {
            coEvery { tiltakshistorikkClient.getHistorikk(any()) } returns TiltakshistorikkV2Response(
                historikk = listOf(tiltakshistorikkEnkelAmo),
            ).right()

            coEvery { amtDeltakerClient.hentDeltakelser(any(), any()) } returns Either.Right(
                DeltakelserResponse(
                    aktive = listOf(deltakelseEnkelAmo),
                    historikk = emptyList(),
                ),
            )

            val historikkService = createTiltakshistorikkService()

            val historikk = historikkService.hentHistorikk(
                NorskIdent("12345678910"),
                AccessType.OBO.AzureAd("token"),
            )

            historikk shouldBe Deltakelser(
                meldinger = setOf(),
                aktive = listOf(
                    Deltakelse.TiltaksadministrasjonDeltakelse(
                        id = deltakelseEnkelAmo.deltakerId,
                        tilstand = DeltakelseTilstand.AKTIV,
                        tittel = "Tilfeldig enkeltplass fra Komet",
                        tiltakstype = DeltakelseTiltakstype(
                            TiltakstypeFixtures.EnkelAmo.navn,
                        ),
                        tiltakskode = Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
                        status = DeltakelseStatus(
                            type = DataElement.Status("Venteliste", DataElement.Status.Variant.ALT_1),
                            aarsak = null,
                        ),
                        periode = DeltakelsePeriode(
                            startDato = LocalDate.of(2019, 1, 1),
                            sluttDato = LocalDate.of(2019, 12, 3),
                        ),
                        sistEndretDato = LocalDate.of(2018, 12, 5),
                        innsoktDato = LocalDate.of(2018, 12, 3),
                        gjennomforingId = deltakelseEnkelAmo.deltakerlisteId,
                        infoMeldingStatus = Deltakelse.TiltaksadministrasjonDeltakelse.InfoMeldingStatus.VENTELISTE,
                        oppstartstype = GjennomforingOppstartstype.ENKELTPLASS,
                    ),
                ),
                historiske = emptyList(),
            )
        }
    }
})
