package no.nav.mulighetsrommet.api.utbetaling.mapper

import com.diffplug.selfie.coroutines.expectSelfie
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.json.Json
import no.nav.mulighetsrommet.admin.testing.GjennomforingFixtures
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangforflateUtbetalingLinje
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateArrangorDto
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateNavEnhetDto
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateTilsagnDto
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateTilsagnSummary
import no.nav.mulighetsrommet.api.arrangorflate.dto.UtbetalingsdetaljerDto
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetaling
import no.nav.mulighetsrommet.api.arrangorflate.service.ArrangorflatePersonalia
import no.nav.mulighetsrommet.api.arrangorflate.service.UtbetalingsdetaljerMapper
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsinformasjon
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsreferanse
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.personalia.Gradering
import no.nav.mulighetsrommet.api.domain.personalia.Personalia
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures
import no.nav.mulighetsrommet.api.fixtures.UtbetalingFixtures
import no.nav.mulighetsrommet.api.pdfgen.PdfDocumentContent
import no.nav.mulighetsrommet.api.pdfgen.TableBlock
import no.nav.mulighetsrommet.api.tilsagn.model.TilsagnType
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelseDeltakelsesprosentPerioder
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelsePeriode
import no.nav.mulighetsrommet.api.utbetaling.model.DeltakelsesprosentPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.SatsPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.StengtPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.Tilskuddstype
import no.nav.mulighetsrommet.api.utbetaling.model.Utbetaling
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningAvtaltPrisPerTimeOppfolging
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningFastSatsPerBenyttetPlassPerManed
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningOutputDeltakelse
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningOutputDeltakelse.BeregnetPeriode
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.Kid
import no.nav.mulighetsrommet.model.Kontonummer
import no.nav.mulighetsrommet.model.LabeledDataElement
import no.nav.mulighetsrommet.model.LabeledDataElementType
import no.nav.mulighetsrommet.model.NOK
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Valuta
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class UbetalingToPdfDocumentContentMapperTest : FunSpec({
    val jsonPrettyPrint = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    val gjennomforing = GjennomforingFixtures.createGjennomforingAvtale(
        id = UUID.randomUUID(),
        navn = "OPPFOLGING",
        tiltakskode = Tiltakskode.OPPFOLGING,
        startDato = LocalDate.of(2025, 1, 1),
        sluttDato = LocalDate.of(2025, 12, 31),
    )

    val deltaker1Id = UUID.randomUUID()
    val deltaker2Id = UUID.randomUUID()
    val deltaker3Id = UUID.randomUUID()
    val deltaker4Id = UUID.randomUUID()
    val deltaker5Id = UUID.randomUUID()

    val sats = 1000.NOK
    val utbetalingFastSats = Utbetaling(
        id = UUID.randomUUID(),
        status = UtbetalingStatusType.FERDIG_BEHANDLET,
        utbetalesTidligstTidspunkt = null,
        createdAt = LocalDate.of(2025, 1, 1).atStartOfDay(),
        updatedAt = LocalDate.of(2025, 1, 1).atStartOfDay(),
        tiltakstype = Utbetaling.Tiltakstype("Oppfølging", Tiltakskode.OPPFOLGING),
        gjennomforing = Utbetaling.Gjennomforing(
            id = gjennomforing.id,
            lopenummer = gjennomforing.lopenummer,
            type = GjennomforingType.AVTALE,
        ),
        arrangor = Utbetaling.Arrangor(
            id = UUID.randomUUID(),
            organisasjonsnummer = Organisasjonsnummer("123456789"),
            navn = "Nav",
            slettet = false,
        ),
        korreksjon = null,
        innsending = Utbetaling.Innsending(
            tidspunkt = LocalDate.of(2025, 1, 2).atStartOfDay(),
            valgteTilsagn = emptySet(),
        ),
        valuta = Valuta.NOK,
        beregning = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed(
            input = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Input(
                satser = setOf(SatsPeriode(Periode.forMonthOf(LocalDate.of(2025, 1, 1)), sats)),
                stengt = setOf(
                    StengtPeriode(
                        periode = Periode(LocalDate.of(2025, 1, 7), LocalDate.of(2025, 1, 14)),
                        beskrivelse = "Stengt for ferie",
                    ),
                ),
                deltakelser = setOf(
                    DeltakelseDeltakelsesprosentPerioder(
                        deltakelseId = deltaker1Id,
                        perioder = listOf(
                            DeltakelsesprosentPeriode(
                                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                                deltakelsesprosent = 100.0,
                            ),
                        ),
                    ),
                    DeltakelseDeltakelsesprosentPerioder(
                        deltakelseId = deltaker2Id,
                        perioder = listOf(
                            DeltakelsesprosentPeriode(
                                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                                deltakelsesprosent = 100.0,
                            ),
                        ),
                    ),
                    DeltakelseDeltakelsesprosentPerioder(
                        deltakelseId = deltaker3Id,
                        perioder = listOf(
                            DeltakelsesprosentPeriode(
                                periode = Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15)),
                                deltakelsesprosent = 50.0,
                            ),
                            DeltakelsesprosentPeriode(
                                periode = Periode(LocalDate.of(2025, 1, 15), LocalDate.of(2025, 2, 1)),
                                deltakelsesprosent = 100.0,
                            ),
                        ),
                    ),
                    DeltakelseDeltakelsesprosentPerioder(
                        deltakelseId = deltaker4Id,
                        perioder = listOf(
                            DeltakelsesprosentPeriode(
                                periode = Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15)),
                                deltakelsesprosent = 50.0,
                            ),
                            DeltakelsesprosentPeriode(
                                periode = Periode(LocalDate.of(2025, 1, 15), LocalDate.of(2025, 2, 1)),
                                deltakelsesprosent = 100.0,
                            ),
                        ),
                    ),
                    DeltakelseDeltakelsesprosentPerioder(
                        deltakelseId = deltaker5Id,
                        perioder = listOf(
                            DeltakelsesprosentPeriode(
                                periode = Periode(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 15)),
                                deltakelsesprosent = 50.0,
                            ),
                            DeltakelsesprosentPeriode(
                                periode = Periode(LocalDate.of(2025, 1, 15), LocalDate.of(2025, 2, 1)),
                                deltakelsesprosent = 100.0,
                            ),
                        ),
                    ),
                ),
            ),
            output = UtbetalingBeregningFastSatsPerBenyttetPlassPerManed.Output(
                pris = 100.NOK,
                deltakelser = setOf(
                    UtbetalingBeregningOutputDeltakelse(
                        deltakelseId = deltaker1Id,
                        perioder = setOf(
                            BeregnetPeriode(
                                faktor = 1.0,
                                sats = sats,
                                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                            ),
                        ),
                    ),
                    UtbetalingBeregningOutputDeltakelse(
                        deltakelseId = deltaker2Id,
                        perioder = setOf(
                            BeregnetPeriode(
                                faktor = 1.0,
                                sats = sats,
                                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                            ),
                        ),
                    ),
                    UtbetalingBeregningOutputDeltakelse(
                        deltakelseId = deltaker3Id,
                        perioder = setOf(
                            BeregnetPeriode(
                                faktor = 0.75,
                                sats = sats,
                                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                            ),
                        ),
                    ),
                    UtbetalingBeregningOutputDeltakelse(
                        deltakelseId = deltaker4Id,
                        perioder = setOf(
                            BeregnetPeriode(
                                faktor = 0.75,
                                sats = sats,
                                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                            ),
                        ),
                    ),
                    UtbetalingBeregningOutputDeltakelse(
                        deltakelseId = deltaker5Id,
                        perioder = setOf(
                            BeregnetPeriode(
                                faktor = 0.75,
                                sats = sats,
                                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                            ),
                        ),
                    ),
                ),
            ),
        ),
        betalingsinformasjon = Betalingsinformasjon.BBan(kontonummer = Kontonummer("12345678901"), null),
        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
        kommentar = null,
        journalpostId = null,
        begrunnelseMindreBetalt = null,
        tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
        avbruttBegrunnelse = null,
        avbruttTidspunkt = null,
        blokkeringer = emptySet(),
        avbrytelse = null,
    )

    val utbetalingFastSatsMedMeldingReferanse = utbetalingFastSats.copy(
        betalingsinformasjon = Betalingsinformasjon.BBan(
            kontonummer = Kontonummer("12345678901"),
            referanse = Betalingsreferanse.MeldingTilMottaker(
                "FAKTURA-ABC-123",
            ),
        ),
    )

    val utbetalingFastSatsMedKidReferanse = utbetalingFastSats.copy(
        betalingsinformasjon = Betalingsinformasjon.BBan(
            kontonummer = Kontonummer("12345678901"),
            referanse = Betalingsreferanse.KidNummer(Kid.parseOrThrow("116")),
        ),
    )

    val utbetalingPrisPerTimeOppfolging = Utbetaling(
        id = UUID.randomUUID(),
        status = UtbetalingStatusType.FERDIG_BEHANDLET,
        utbetalesTidligstTidspunkt = null,
        createdAt = LocalDate.of(2025, 1, 1).atStartOfDay(),
        updatedAt = LocalDate.of(2025, 1, 1).atStartOfDay(),
        tiltakstype = Utbetaling.Tiltakstype("Oppfolging", Tiltakskode.OPPFOLGING),
        gjennomforing = Utbetaling.Gjennomforing(
            id = gjennomforing.id,
            lopenummer = gjennomforing.lopenummer,
            type = GjennomforingType.AVTALE,
        ),
        arrangor = Utbetaling.Arrangor(
            id = UUID.randomUUID(),
            organisasjonsnummer = Organisasjonsnummer("123456789"),
            navn = "Nav",
            slettet = false,
        ),
        korreksjon = null,
        innsending = Utbetaling.Innsending(
            tidspunkt = LocalDate.of(2025, 1, 2).atStartOfDay(),
            valgteTilsagn = emptySet(),
        ),
        valuta = Valuta.NOK,
        beregning = UtbetalingBeregningAvtaltPrisPerTimeOppfolging(
            input = UtbetalingBeregningAvtaltPrisPerTimeOppfolging.Input(
                satser = setOf(SatsPeriode(Periode.forMonthOf(LocalDate.of(2025, 1, 1)), 34.NOK)),
                stengt = setOf(
                    StengtPeriode(
                        periode = Periode(LocalDate.of(2025, 1, 7), LocalDate.of(2025, 1, 14)),
                        beskrivelse = "Stengt for ferie",
                    ),
                ),
                deltakelser = setOf(
                    DeltakelsePeriode(
                        deltakelseId = deltaker1Id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                    ),
                    DeltakelsePeriode(
                        deltakelseId = deltaker2Id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                    ),
                    DeltakelsePeriode(
                        deltakelseId = deltaker3Id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                    ),
                    DeltakelsePeriode(
                        deltakelseId = deltaker4Id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                    ),
                    DeltakelsePeriode(
                        deltakelseId = deltaker5Id,
                        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                    ),
                ),
                pris = 100.NOK,
            ),
            output = UtbetalingBeregningAvtaltPrisPerTimeOppfolging.Output(
                pris = 100.NOK,
            ),
        ),
        betalingsinformasjon = Betalingsinformasjon.BBan(kontonummer = Kontonummer("12345678901"), null),
        periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
        kommentar = null,
        journalpostId = null,
        begrunnelseMindreBetalt = null,
        avbruttBegrunnelse = null,
        avbruttTidspunkt = null,
        tilskuddstype = Tilskuddstype.TILTAK_DRIFTSTILSKUDD,
        blokkeringer = emptySet(),
        avbrytelse = null,
    )

    val personalia = listOf(
        Personalia(
            deltaker1Id,
            navn = "Ola Skjermet",
            norskIdent = NorskIdent("01010199999"),
            oppfolgingEnhet = null,
            geografiskEnhet = null,
            gradering = Gradering.SKJERMING,
            region = null,
            avvistGrunn = null,
        ),
        Personalia(
            deltaker2Id,
            navn = "Ola Nordmann",
            norskIdent = NorskIdent("01010199999"),
            oppfolgingEnhet = null,
            gradering = Gradering.UGRADERT,
            geografiskEnhet = null,
            avvistGrunn = null,
            region = null,
        ),
        Personalia(
            deltaker3Id,
            navn = "Kari Nordmann",
            norskIdent = NorskIdent("01010199998"),
            oppfolgingEnhet = null,
            gradering = Gradering.FORTROLIG_ADRESSE,
            geografiskEnhet = null,
            region = null,
            avvistGrunn = null,
        ),
        Personalia(
            deltaker4Id,
            navn = "Kari Nordmann",
            norskIdent = NorskIdent("01010199998"),
            oppfolgingEnhet = null,
            gradering = Gradering.STRENGT_FORTROLIG_ADRESSE,
            geografiskEnhet = null,
            region = null,
            avvistGrunn = null,
        ),
        Personalia(
            deltaker5Id,
            navn = "Kari Nordmann",
            norskIdent = NorskIdent("01010199998"),
            oppfolgingEnhet = null,
            gradering = Gradering.STRENGT_FORTROLIG_UTLAND,
            geografiskEnhet = null,
            region = null,
            avvistGrunn = null,
        ),
    )

    val linjer = listOf(
        ArrangforflateUtbetalingLinje(
            id = UUID.randomUUID(),
            tilsagn = ArrangorflateTilsagnSummary(
                id = UUID.randomUUID(),
                bestillingsnummer = "A-1-1",
                kostnadssted = ArrangorflateNavEnhetDto(
                    navn = NavEnhetFixtures.Sagene.navn,
                    enhetsnummer = NavEnhetFixtures.Sagene.enhetsnummer,
                ),
            ),
            status = UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING,
            pris = 99.NOK,
            statusSistOppdatert = LocalDate.of(2025, 1, 3).atStartOfDay(),
        ),
        ArrangforflateUtbetalingLinje(
            id = UUID.randomUUID(),
            tilsagn = ArrangorflateTilsagnSummary(
                id = UUID.randomUUID(),
                bestillingsnummer = "A-1-2",
                kostnadssted = ArrangorflateNavEnhetDto(
                    navn = NavEnhetFixtures.Gjovik.navn,
                    enhetsnummer = NavEnhetFixtures.Gjovik.enhetsnummer,
                ),
            ),
            status = UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING,
            pris = 1.NOK,
            statusSistOppdatert = LocalDate.of(2025, 1, 3).atStartOfDay(),
        ),
    )

    fun utbetalingsdetaljer(
        utbetaling: Utbetaling,
        kommentarAvvik: String? = null,
        valgteTilsagn: List<ArrangorflateTilsagnDto> = emptyList(),
        mapper: (ArrangorflateUtbetaling, List<ArrangforflateUtbetalingLinje>, List<ArrangorflateTilsagnDto>) -> UtbetalingsdetaljerDto =
            UtbetalingsdetaljerMapper::utenPersonopplysninger,
    ): UtbetalingsdetaljerDto {
        val arrangorflateUtbetaling = UtbetalingFixtures.arrangorflateUtbetalingDto1.copy(
            status = utbetaling.status,
            createdAt = utbetaling.createdAt,
            innsending = utbetaling.innsending?.let { ArrangorflateUtbetaling.Innsending(it.tidspunkt, it.valgteTilsagn) },
            beregning = utbetaling.beregning,
            betalingsinformasjon = utbetaling.betalingsinformasjon.shouldBeInstanceOf<Betalingsinformasjon.BBan>(),
            arrangor = ArrangorflateUtbetaling.Arrangor(
                utbetaling.arrangor.id,
                utbetaling.arrangor.organisasjonsnummer,
                utbetaling.arrangor.navn,
            ),
            tiltakstype = ArrangorflateUtbetaling.Tiltakstype(utbetaling.tiltakstype.navn, utbetaling.tiltakstype.tiltakskode),
            gjennomforing = ArrangorflateUtbetaling.Gjennomforing(
                gjennomforing.id,
                gjennomforing.navn,
                gjennomforing.lopenummer,
                gjennomforing.startDato,
                gjennomforing.sluttDato,
            ),
            tilskuddstype = utbetaling.tilskuddstype,
            periode = utbetaling.periode,
            utbetalesTidligstTidspunkt = utbetaling.utbetalesTidligstTidspunkt,
            kommentarAvvik = kommentarAvvik,
        )
        return mapper(arrangorflateUtbetaling, linjer, valgteTilsagn)
    }

    test("kostnadssted per tilsagn bruker bare navnet") {
        val tilsagn = utbetalingsdetaljer(utbetalingFastSats).tilsagn
        val forventetTilsagn = listOf("Tilsagn A-1-1", "Tilsagn A-1-2")
        tilsagn.map { it.header } shouldBe forventetTilsagn

        listOf(
            "Tilsagn A-1-1" to "Nav Sagene",
            "Tilsagn A-1-2" to "Nav Gjøvik",
        ).forEach { [header, expectedValue] ->
            val kostnadsstedEntries = tilsagn.single { it.header == header }.entries
                .filter { it.label == "Enhet" }
            kostnadsstedEntries.size shouldBe 1

            val kostnadssted = kostnadsstedEntries.single().value.shouldBeInstanceOf<DataElement.Text>()
            kostnadssted.value shouldBe expectedValue
            kostnadssted.format shouldBe null
        }
    }

    context("avvikskommentar i utbetalingsdetaljer") {
        test("viser avvikskommentar for fullførte og utbetalte statuser") {
            val kommentarAvvik = "Utbetalingen er behandlet av Nav."
            val forventet = LabeledDataElement.text("Kommentar fra Nav", kommentarAvvik, LabeledDataElementType.MULTILINE)

            listOf(
                UtbetalingStatusType.FERDIG_BEHANDLET,
                UtbetalingStatusType.DELVIS_UTBETALT,
                UtbetalingStatusType.UTBETALT,
            ).forEach { status ->
                utbetalingsdetaljer(
                    utbetalingFastSats.copy(status = status),
                    kommentarAvvik,
                    mapper = { utbetaling, linjer, valgteTilsagn ->
                        UtbetalingsdetaljerMapper.medPersonopplysninger(utbetaling, linjer, valgteTilsagn, visTilsagnsdeltakere = true)
                    },
                ).status.entries shouldContain forventet
            }
        }

        test("utelater avvikskommentar for statuser som ikke kan vise avvikskommentar") {
            val kommentarAvvik = "Utbetalingen er behandlet av Nav."
            val forventet = LabeledDataElement.text("Kommentar fra Nav", kommentarAvvik, LabeledDataElementType.MULTILINE)

            listOf(
                UtbetalingStatusType.GENERERT,
                UtbetalingStatusType.TIL_BEHANDLING,
                UtbetalingStatusType.TIL_GODKJENNING,
                UtbetalingStatusType.RETURNERT,
                UtbetalingStatusType.TIL_AVBRYTELSE,
                UtbetalingStatusType.AVBRUTT,
            ).forEach { status ->
                val utbetaling = UtbetalingFixtures.arrangorflateUtbetalingDto1.copy(
                    status = status,
                    kommentarAvvik = kommentarAvvik,
                    arrangorAvbrutt = ArrangorflateUtbetaling.ArrangorAvbrutt(
                        tidspunkt = Instant.parse("2025-01-01T12:00:00Z"),
                        begrunnelse = "Utbetalingen er avbrutt",
                    ).takeIf { status == UtbetalingStatusType.AVBRUTT },
                )
                UtbetalingsdetaljerMapper.medPersonopplysninger(utbetaling, emptyList(), emptyList(), visTilsagnsdeltakere = true)
                    .status.entries shouldNotContain forventet
            }
        }

        test("utelater null, tom og blank avvikskommentar for statuser som kan vise avvikskommentar") {
            listOf(
                UtbetalingStatusType.FERDIG_BEHANDLET,
                UtbetalingStatusType.DELVIS_UTBETALT,
                UtbetalingStatusType.UTBETALT,
            ).forEach { status ->
                listOf(null, "", "  ").forEach { kommentarAvvik ->
                    val utbetaling = UtbetalingFixtures.arrangorflateUtbetalingDto1.copy(
                        status = status,
                        kommentarAvvik = kommentarAvvik,
                    )

                    val detaljer = UtbetalingsdetaljerMapper.medPersonopplysninger(utbetaling, emptyList(), emptyList(), visTilsagnsdeltakere = true)

                    detaljer.status.entries.map { it.label } shouldNotContain "Kommentar fra Nav"
                }
            }
        }

        test("utelater avvikskommentar når den er deaktivert, også for statuser som kan vise avvikskommentar") {
            listOf(
                UtbetalingStatusType.FERDIG_BEHANDLET,
                UtbetalingStatusType.DELVIS_UTBETALT,
                UtbetalingStatusType.UTBETALT,
            ).forEach { status ->
                val detaljer = utbetalingsdetaljer(
                    utbetalingFastSats.copy(status = status),
                    kommentarAvvik = "Kommentar som ikke skal med i pdf",
                    mapper = UtbetalingsdetaljerMapper::utenPersonopplysninger,
                )

                detaljer.status.entries.map { it.label } shouldNotContain "Kommentar fra Nav"
            }
        }

        test("pdf for utbetalingsdetaljer utelater avvikskommentar for ferdigbehandlet utbetaling") {
            val kommentarAvvik = "PDF-TEST-AVVIKSKOMMENTAR"
            val pdfContent = UbetalingToPdfDocumentContentMapper.toUtbetalingsdetaljerPdfContent(
                utbetalingsdetaljer(
                    utbetalingFastSats.copy(status = UtbetalingStatusType.FERDIG_BEHANDLET),
                    kommentarAvvik,
                    mapper = UtbetalingsdetaljerMapper::utenPersonopplysninger,
                ),
            )

            val json = jsonPrettyPrint.encodeToString<PdfDocumentContent>(pdfContent)
            json.contains(kommentarAvvik) shouldBe false
            json.contains("Kommentar fra Nav") shouldBe false
        }

        test("Avvikskommentar serialiseres ikke som eget felt") {
            val kommentarAvvik = "SERIALISERINGSTEST-KOMMENTAR"
            val utbetaling = UtbetalingFixtures.arrangorflateUtbetalingDto1.copy(kommentarAvvik = kommentarAvvik)

            val json = jsonPrettyPrint.encodeToString<ArrangorflateUtbetaling>(utbetaling)

            json.contains("kommentarAvvik") shouldBe false
            json.contains(kommentarAvvik) shouldBe false
        }
    }

    context("Valgte tilsagn i begge PDF-varianter") {
        fun valgtTilsagn(): ArrangorflateTilsagnDto = mockk {
            every { type } returns TilsagnType.TILSAGN
            every { bestillingsnummer } returns "A-2026/42-1"
            every { kostnadssted } returns ArrangorflateNavEnhetDto(NavEnhetFixtures.Gjovik.navn, NavEnhetFixtures.Gjovik.enhetsnummer)
            every { periode } returns Periode(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1))
            every { bruktBelop } returns 655.NOK
            every { gjenstaendeBelop } returns 4900.NOK
        }

        test("arrangør-PDF viser valgte tilsagn med totalbeløp og uten deltakeropplysninger") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toUtbetalingsdetaljerPdfContent(
                detaljer = utbetalingsdetaljer(utbetalingFastSats, valgteTilsagn = listOf(valgtTilsagn())),
            )

            expectSelfie(jsonPrettyPrint.encodeToString(pdfContent)).toMatchDisk()
        }

        test("arrangør-PDF utelater hele seksjonen når ingen tilsagn er valgt") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toUtbetalingsdetaljerPdfContent(
                detaljer = utbetalingsdetaljer(utbetalingFastSats),
            )

            expectSelfie(jsonPrettyPrint.encodeToString(pdfContent)).toMatchDisk()
        }

        test("journalpost-PDF viser valgte tilsagn med totalbeløp og uten deltakeropplysninger") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toJournalpostPdfContent(
                detaljer = utbetalingsdetaljer(utbetalingFastSats, valgteTilsagn = listOf(valgtTilsagn())),
                utbetaling = utbetalingFastSats,
                personalia = personalia,
            )

            expectSelfie(jsonPrettyPrint.encodeToString(pdfContent)).toMatchDisk()
        }

        test("journalpost-PDF utelater hele seksjonen når ingen tilsagn er valgt") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toJournalpostPdfContent(
                detaljer = utbetalingsdetaljer(utbetalingFastSats),
                utbetaling = utbetalingFastSats,
                personalia = personalia,
            )

            expectSelfie(jsonPrettyPrint.encodeToString(pdfContent)).toMatchDisk()
        }

        test("begge PDF-er forkaster deltakeropplysninger og gjenstående beløp fra tilsagnstabellen i arrangørens DTO") {
            val navn = "Syntetisk tilsagnsdeltaker"
            val ident = NorskIdent("01010199997")
            val tilsagn = valgtTilsagn()
            every { tilsagn.deltakere } returns listOf(ArrangorflatePersonalia(norskIdent = ident, navn = navn))
            val tilsagnId = UUID.fromString("00000000-0000-0000-0000-000000000042")
            val organisasjonsnummer = Organisasjonsnummer("976663934")
            every { tilsagn.id } returns tilsagnId
            every { tilsagn.arrangor } returns ArrangorflateArrangorDto(
                id = UUID.fromString("00000000-0000-0000-0000-000000000043"),
                organisasjonsnummer = organisasjonsnummer,
                navn = "Testarrangør",
            )
            val detaljer = utbetalingsdetaljer(
                utbetalingFastSats,
                valgteTilsagn = listOf(tilsagn),
                mapper = { utbetaling, linjer, valgteTilsagn ->
                    UtbetalingsdetaljerMapper.medPersonopplysninger(utbetaling, linjer, valgteTilsagn, visTilsagnsdeltakere = true)
                },
            )
            val tabell = requireNotNull(detaljer.valgteTilsagn)
            tabell.rows.single().cells["deltakere"] shouldBe DataElement.Personalia(navn, ident.value, gradering = null)
            tabell.rows.single().cells["gjenstaendeBelop"] shouldBe DataElement.MoneyAmount("4900", "NOK")

            listOf(
                UbetalingToPdfDocumentContentMapper.toUtbetalingsdetaljerPdfContent(detaljer),
                UbetalingToPdfDocumentContentMapper.toJournalpostPdfContent(detaljer, utbetalingFastSats, personalia),
            ).forEach { pdf ->
                val blokk = pdf.sections.single { it.title.text == "Valgte tilsagn" }.blocks.single().shouldBeInstanceOf<TableBlock>()
                requireNotNull(blokk.table).columns.map { it.title } shouldBe listOf("Type", "Enhet", "Periode", "Totalbeløp")
                val json = jsonPrettyPrint.encodeToString(pdf)
                json.contains(navn) shouldBe false
                json.contains(ident.value) shouldBe false
                json.contains("4\u00a0900 NOK") shouldBe false
                json.contains("/976663934/tilsagn/$tilsagnId") shouldBe false
            }
        }
    }

    context("pdf-content for utbetalingsdetaljer til arrangør, uten referanse") {
        test("fast sats per tiltaksplass per maned") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toUtbetalingsdetaljerPdfContent(
                utbetalingsdetaljer(utbetalingFastSats),
            )

            expectSelfie(jsonPrettyPrint.encodeToString<PdfDocumentContent>(pdfContent)).toMatchDisk("utbetalingsdetaljerFastSats")
        }

        test("fast sats per tiltaksplass per maned, med kid") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toUtbetalingsdetaljerPdfContent(
                utbetalingsdetaljer(utbetalingFastSatsMedKidReferanse),
            )

            expectSelfie(jsonPrettyPrint.encodeToString<PdfDocumentContent>(pdfContent)).toMatchDisk("utbetalingsdetaljerFastSats")
        }

        test("fast sats per tiltaksplass per maned, med melding til mottaker") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toUtbetalingsdetaljerPdfContent(
                utbetalingsdetaljer(utbetalingFastSatsMedMeldingReferanse),
            )

            expectSelfie(jsonPrettyPrint.encodeToString<PdfDocumentContent>(pdfContent)).toMatchDisk("utbetalingsdetaljerFastSats")
        }

        test("avtalt pris per time oppfølging per deltaker") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toUtbetalingsdetaljerPdfContent(
                utbetalingsdetaljer(utbetalingPrisPerTimeOppfolging),
            )

            expectSelfie(jsonPrettyPrint.encodeToString<PdfDocumentContent>(pdfContent)).toMatchDisk("utbetalingsdetaljerTimesPris")
        }
    }

    context("pdf-content for journalpost av innsending fra arrangør") {
        test("fast sats per tiltaksplass per maned") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toJournalpostPdfContent(
                detaljer = utbetalingsdetaljer(utbetalingFastSats),
                utbetaling = utbetalingFastSats,
                personalia = personalia,
            )

            expectSelfie(jsonPrettyPrint.encodeToString<PdfDocumentContent>(pdfContent)).toMatchDisk("journalpostFastSats")
        }
        test("avtalt pris per time oppfølging per deltaker") {
            val pdfContent = UbetalingToPdfDocumentContentMapper.toJournalpostPdfContent(
                detaljer = utbetalingsdetaljer(utbetalingPrisPerTimeOppfolging),
                utbetaling = utbetalingPrisPerTimeOppfolging,
                personalia = personalia,
            )

            expectSelfie(jsonPrettyPrint.encodeToString<PdfDocumentContent>(pdfContent)).toMatchDisk("journalpostTimesPris")
        }
    }
})
