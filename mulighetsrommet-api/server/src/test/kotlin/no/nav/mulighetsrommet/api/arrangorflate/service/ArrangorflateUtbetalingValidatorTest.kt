package no.nav.mulighetsrommet.api.arrangorflate.service

import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.api.arrangorflate.api.OpprettKravUtbetalingRequest
import no.nav.mulighetsrommet.api.arrangorflate.api.PeriodeType
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateOpprettUtbetaling
import no.nav.mulighetsrommet.api.domain.tiltak.PrismodellType
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.clamav.Content
import no.nav.mulighetsrommet.clamav.Vedlegg
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Valuta
import no.nav.mulighetsrommet.model.ValutaBelop
import no.nav.mulighetsrommet.validation.FieldError
import java.time.LocalDate
import java.util.UUID

class ArrangorflateUtbetalingValidatorTest : FunSpec({

    context("opprett krav") {
        val vedlegg = listOf(
            Vedlegg(
                content = Content("text/plain", "test".toByteArray()),
                filename = "test.txt",
            ),
        )

        test("investering - gyldig investeringsperiode") {
            val ctx = createContext(
                Tiltakskode.ARBEIDSFORBEREDENDE_TRENING,
                PrismodellType.FAST_SATS_PER_BENYTTET_PLASS_PER_MANED,
            )

            val request = OpprettKravUtbetalingRequest(
                id = UUID.randomUUID(),
                periodeStart = "2025-01-01",
                periodeSlutt = "2025-01-31",
                periodeType = PeriodeType.Inklusiv,
                belop = 1234,
                vedlegg = vedlegg,
            )
            ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(
                ctx,
                request,
            ) shouldBeRight ArrangorflateOpprettUtbetaling(
                id = request.id,
                gjennomforingId = ctx.gjennomforingId,
                periode = Periode.forMonthOf(LocalDate.of(2025, 1, 1)),
                kidNummer = null,
                pris = ValutaBelop(1234, Valuta.NOK),
                vedlegg = vedlegg,
                valgteTilsagn = emptySet(),
            )
        }

        test("gyldig annen avtalt pris") {
            val ctx = createContext(Tiltakskode.AVKLARING, PrismodellType.ANNEN_AVTALT_PRIS)

            val request = OpprettKravUtbetalingRequest(
                id = UUID.randomUUID(),
                periodeStart = "2025-06-01",
                periodeSlutt = "2025-06-30",
                periodeType = PeriodeType.Inklusiv,
                belop = 1234,
                vedlegg = vedlegg,
            )
            ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(ctx, request).shouldBeRight()
        }

        test("gyldig timespris") {
            val ctx = createContext(
                Tiltakskode.OPPFOLGING,
                PrismodellType.AVTALT_PRIS_PER_TIME_OPPFOLGING_PER_DELTAKER,
            )

            val request = OpprettKravUtbetalingRequest(
                id = UUID.randomUUID(),
                periodeStart = "2025-06-01",
                periodeSlutt = "2025-07-01",
                periodeType = PeriodeType.Eksklusiv,
                kidNummer = null,
                belop = 1234,
                vedlegg = vedlegg,
            )
            ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(ctx, request).shouldBeRight()
        }

        context("valgte tilsagn") {
            val tilsagnId = UUID.fromString("00000000-0000-0000-0000-000000000001")
            val annetTilsagnId = UUID.fromString("00000000-0000-0000-0000-000000000002")
            val ukjentTilsagnId = UUID.fromString("00000000-0000-0000-0000-000000000003")
            val ctx = createContext(Tiltakskode.AVKLARING, PrismodellType.ANNEN_AVTALT_PRIS)
                .copy(tilsagnIds = setOf(tilsagnId, annetTilsagnId))
            val request = OpprettKravUtbetalingRequest(
                id = UUID.fromString("00000000-0000-0000-0000-000000000004"),
                periodeStart = "2025-06-01",
                periodeSlutt = "2025-06-30",
                periodeType = PeriodeType.Inklusiv,
                belop = 1234,
                vedlegg = vedlegg,
            )

            test("kan opprette utbetaling uten valgte tilsagn når gjennomføringen ikke har tilsagn") {
                ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(
                    ctx.copy(tilsagnIds = emptySet()),
                    request,
                ).shouldBeRight().valgteTilsagn shouldBe emptySet()
            }

            test("valgte tilsagn fra gjennomføringen videreføres til utbetalingen") {
                ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(
                    ctx,
                    request.copy(valgteTilsagn = listOf(tilsagnId, annetTilsagnId)),
                ).shouldBeRight().valgteTilsagn shouldBe setOf(tilsagnId, annetTilsagnId)
            }

            test("krever minst ett valgt tilsagn når tilsagnsvalg er aktivert og tilgjengelige tilsagn har deltakere") {
                ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(
                    ctx.copy(velgTilsagnEnabled = true, harTilsagnMedDeltakere = true),
                    request,
                ).shouldBeLeft() shouldBe listOf(
                    FieldError("/valgteTilsagn", "Du må velge minst ett tilsagn"),
                )
            }

            test("tillater tomt valg når tilsagnsvalg er deaktivert eller ingen tilgjengelige tilsagn har deltakere") {
                forAll(
                    row(false, false),
                    row(false, true),
                    row(true, false),
                ) { enabled, harDeltakere ->
                    ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(
                        ctx.copy(velgTilsagnEnabled = enabled, harTilsagnMedDeltakere = harDeltakere),
                        request,
                    ).shouldBeRight().valgteTilsagn shouldBe emptySet()
                }
            }

            test("godtar ett eller flere gyldige valg når valg er påkrevd") {
                forAll(
                    row(listOf(tilsagnId)),
                    row(listOf(tilsagnId, annetTilsagnId)),
                ) { valgteTilsagn ->
                    ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(
                        ctx.copy(velgTilsagnEnabled = true, harTilsagnMedDeltakere = true),
                        request.copy(valgteTilsagn = valgteTilsagn),
                    ).shouldBeRight()
                }
            }

            test("avviser ukjente tilsagn og blanding av gyldige og ugyldige tilsagn") {
                forAll(
                    row(listOf(ukjentTilsagnId)),
                    row(listOf(tilsagnId, ukjentTilsagnId)),
                ) { valgteTilsagn ->
                    ArrangorflateUtbetalingValidator.validateOpprettKravArrangorflate(
                        ctx,
                        request.copy(valgteTilsagn = valgteTilsagn),
                    ).shouldBeLeft() shouldBe listOf(
                        FieldError("/valgteTilsagn", "Du kan bare velge tilsagn som hører til denne gjennomføringen"),
                    )
                }
            }
        }

        context("maks sluttdato for opprett krav utbetalings periode") {
            test("skal tryne for prismodeller som ikke er støttet") {
                forAll(
                    row(PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_MANED),
                    row(PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_UKE),
                    row(PrismodellType.AVTALT_PRIS_PER_BENYTTET_PLASS_PER_HELE_UKE),
                ) { prismodell ->
                    shouldThrow<IllegalArgumentException> {
                        ArrangorflateUtbetalingValidator.maksUtbetalingsPeriodeSluttDato(
                            prismodell,
                            Periode.forYear(2025),
                            LocalDate.of(2025, 11, 1),
                        )
                    }
                }
            }

            context("investering") {
                val prismodell = PrismodellType.FAST_SATS_PER_BENYTTET_PLASS_PER_MANED

                test("skal gi dagens dato som maks, hvis innenfor opprett krav periode") {
                    val dato = LocalDate.of(2025, 11, 30)
                    ArrangorflateUtbetalingValidator.maksUtbetalingsPeriodeSluttDato(
                        prismodell,
                        Periode.forYear(2025),
                        dato,
                    ) shouldBe dato
                }

                test("skal gi siste dag i opprett krav konfigurasjonen, om dagens dato er etter den perioden") {
                    val dato = LocalDate.of(2026, 5, 17)
                    ArrangorflateUtbetalingValidator.maksUtbetalingsPeriodeSluttDato(
                        prismodell,
                        Periode.forYear(2025),
                        dato,
                    ) shouldBe LocalDate.of(2026, 1, 1)
                }
            }

            context("annen avtalt pris") {
                val prismodell = PrismodellType.ANNEN_AVTALT_PRIS

                test("skal kunne sende inn fremover i tid, opptil siste dag i opprett krav perioden") {
                    val dato = LocalDate.of(2026, 11, 1)
                    val result = ArrangorflateUtbetalingValidator.maksUtbetalingsPeriodeSluttDato(
                        prismodell,
                        Periode.forYear(2025),
                        dato,
                    )
                    result shouldBe LocalDate.of(2026, 1, 1)
                }
            }

            context("timespris") {
                val prismodell = PrismodellType.AVTALT_PRIS_PER_TIME_OPPFOLGING_PER_DELTAKER

                test("skal være 1. dag i samme måned som dagens dato") {
                    val dato = LocalDate.of(2025, 11, 7)
                    ArrangorflateUtbetalingValidator.maksUtbetalingsPeriodeSluttDato(
                        prismodell,
                        Periode.forYear(2025),
                        dato,
                    ) shouldBe dato.withDayOfMonth(1)
                }

                test("skal være siste dag i opprett krav perioden, hvis dagens dato har forbigått datoen") {
                    val dato = LocalDate.of(2026, 2, 1)
                    ArrangorflateUtbetalingValidator.maksUtbetalingsPeriodeSluttDato(
                        prismodell,
                        Periode.forYear(2025),
                        dato,
                    ) shouldBe LocalDate.of(2026, 1, 1)
                }
            }
        }
    }
})

private fun createContext(
    tiltakskode: Tiltakskode,
    prismodell: PrismodellType,
) = ArrangorflateUtbetalingValidator.ValidateOpprettUtbetalingContext(
    gjennomforingId = UUID.randomUUID(),
    tiltakskode = tiltakskode,
    prismodell = prismodell,
    valuta = Valuta.NOK,
    gyldigTilsagnPeriode = GyldigTilsagnPeriode(mapOf(tiltakskode to Periode.forYear(2025))),
    tilsagnIds = emptySet(),
    harTilsagnMedDeltakere = false,
    velgTilsagnEnabled = false,
)
