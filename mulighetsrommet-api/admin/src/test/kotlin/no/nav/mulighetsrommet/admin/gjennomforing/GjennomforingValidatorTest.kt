package no.nav.mulighetsrommet.admin.gjennomforing

import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.core.spec.style.FunSpec
import io.kotest.data.forAll
import io.kotest.data.row
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import no.nav.mulighetsrommet.admin.arrangor.toDto
import no.nav.mulighetsrommet.admin.testing.GjennomforingFixtures
import no.nav.mulighetsrommet.api.domain.avtale.Avtale
import no.nav.mulighetsrommet.api.domain.avtale.AvtaleStatus
import no.nav.mulighetsrommet.api.domain.avtale.Opsjonsmodell
import no.nav.mulighetsrommet.api.domain.avtale.OpsjonsmodellType
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.AvtaleFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.BransjeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.DeltakerFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.ForerkortFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.InnholdElementFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.KurstypeFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavAnsattFixture
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Gjovik
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Innlandet
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Oslo
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.Sel
import no.nav.mulighetsrommet.api.domain.testing.fixture.NavEnhetFixtures.TiltakOslo
import no.nav.mulighetsrommet.api.domain.testing.fixture.PrismodellFixtures
import no.nav.mulighetsrommet.api.domain.testing.fixture.TiltakstypeFixtures
import no.nav.mulighetsrommet.model.Avtaletype
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.SakarkivNummer
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.Validated
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

class GjennomforingValidatorTest : FunSpec({
    val avtale = Avtale(
        id = AvtaleFixtures.oppfolging.id,
        navn = "Avtalenavn",
        avtalenummer = "2023#1",
        sakarkivNummer = SakarkivNummer("24/1234"),
        tiltakskode = TiltakstypeFixtures.Oppfolging.tiltakskode,
        arrangor = Avtale.Arrangor(
            hovedenhet = ArrangorFixtures.hovedenhet.id,
            underenheter = listOf(ArrangorFixtures.underenhet1.id),
        ),
        startDato = LocalDate.now(),
        sluttDato = LocalDate.now().plusMonths(1),
        status = AvtaleStatus.Aktiv,
        avtaletype = Avtaletype.RAMMEAVTALE,
        administratorer = setOf(),
        veilederinfo = Avtale.VeilederInfo(
            navEnheter = setOf(Innlandet.enhetsnummer, Gjovik.enhetsnummer),
        ),
        personvern = Avtale.Personvern(
            personopplysninger = emptySet(),
            annetBeskrivelse = null,
            erBekreftet = false,
        ),
        opplaring = null,
        prisinfo = Avtale.Prisinfo.Egendefinert(
            listOf(
                PrismodellFixtures.TilsagnPerDeltaker,
                PrismodellFixtures.AvtaltPrisPerTimeOppfolging,
                PrismodellFixtures.AvtaltPrisPerManedsverk,
            ),
        ),
        opsjoner = Avtale.Opsjoner(
            modell = Opsjonsmodell(OpsjonsmodellType.TO_PLUSS_EN, LocalDate.now().plusYears(3)),
            registreringer = emptyList(),
        ),
    )

    val request = GjennomforingFixtures.createGjennomforingRequest(
        AvtaleFixtures.oppfolging,
        startDato = avtale.startDato,
        sluttDato = avtale.sluttDato,
        navRegioner = setOf(NavEnhetNummer("0400")),
        navKontorer = setOf(NavEnhetNummer("0502")),
        arrangorId = ArrangorFixtures.underenhet1.id,
        administratorer = setOf(NavAnsattFixture.DonaldDuck.navIdent),
    )

    val kategoriseringCtx = GjennomforingValidator.Context.Kategorisering(
        kurstyper = KurstypeFixtures.all(),
        bransjer = BransjeFixtures.all(),
        forerkort = ForerkortFixtures.all(),
        innholdElementer = InnholdElementFixtures.all(),
        utdanninger = emptyList(),
    )

    val ctx = GjennomforingValidator.Context(
        today = LocalDate.now(),
        avtale = avtale,
        arrangor = ArrangorFixtures.underenhet1.toDto(),
        kategorisering = kategoriseringCtx,
        previous = null,
    )

    fun validateCreate(
        r: GjennomforingRequest,
        c: GjennomforingValidator.Context,
    ): Validated<GjennomforingValidator.CreateGjennomforingResult> {
        return GjennomforingValidator.validateCreateGjennomforing(c, r.id, r.detaljer)
    }

    fun validateUpdate(
        r: GjennomforingRequest,
        c: GjennomforingValidator.Context,
    ): Validated<GjennomforingValidator.DetaljerResult> {
        return GjennomforingValidator.validateUpdateDetaljer(c, r.id, r.detaljer)
    }

    test("prismodellen må være valgt fra avtalen ved opprettelse") {
        forAll(
            row(null),
            row(UUID.fromString("11111111-1111-1111-1111-111111111111")),
            row(PrismodellFixtures.AnskaffetEnkeltplass.id),
        ) { prismodellId ->
            validateCreate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = prismodellId)),
                ctx,
            ).shouldBeLeft(
                listOf(FieldError("/prismodellId", "Du må velge en prismodell fra avtalen")),
            )
        }
    }

    test("skal ikke kunne sette felles oppstart når tiltaket krever løpende oppstart") {
        validateCreate(
            request.copy(detaljer = request.detaljer.copy(oppstart = GjennomforingOppstartstype.FELLES)),
            ctx,
        )
            .shouldBeLeft()
            .shouldContain(FieldError("/oppstart", "Tiltaket må ha løpende oppstart"))
    }

    test("skal ikke kunne sette oppstartstype til enkeltplass") {
        validateCreate(
            request.copy(detaljer = request.detaljer.copy(oppstart = GjennomforingOppstartstype.ENKELTPLASS)),
            ctx,
        )
            .shouldBeLeft()
            .shouldContain(FieldError("/oppstart", "Tiltaket må ha løpende oppstart"))
    }

    test("skal ikke kunne sette direkte vedtak når tiltaket har felles oppstart") {
        validateCreate(
            request.copy(
                detaljer = request.detaljer.copy(
                    oppstart = GjennomforingOppstartstype.FELLES,
                    pameldingType = GjennomforingPameldingType.DIREKTE_VEDTAK,
                ),
            ),
            ctx.copy(
                avtale = ctx.avtale.copy(
                    tiltakskode = TiltakstypeFixtures.Jobbklubb.tiltakskode,
                ),
            ),
        )
            .shouldBeLeft()
            .shouldContainExactlyInAnyOrder(
                FieldError(
                    "/pameldingType",
                    "Påmeldingstype må være “trenger godkjenning” når tiltaket har felles oppstart",
                ),
            )
    }

    test("avtalen må være aktiv") {
        validateCreate(
            request,
            ctx.copy(
                avtale = ctx.avtale.copy(
                    status = AvtaleStatus.Avsluttet,
                ),
            ),
        ).shouldBeLeft(
            listOf(FieldError("/avtaleId", "Avtalen må være aktiv for å kunne opprette tiltak")),
        )
    }

    test("kan ikke opprette før Avtale startDato") {
        validateCreate(
            request.copy(detaljer = request.detaljer.copy(startDato = avtale.startDato.minusDays(1))),
            ctx,
        ).shouldBeLeft(
            listOf(FieldError("/startDato", "Du må legge inn en startdato som er etter avtalens startdato")),
        )
    }

    test("ansvarlig enhet er påkrevd") {
        validateCreate(
            request.copy(detaljer = request.detaljer.copy(ansvarligEnhet = null)),
            ctx,
        ).shouldBeLeft().shouldContain(FieldError("/ansvarligEnhet", "Du må velge ansvarlig enhet"))
    }

    test("oppretting krever en prismodell fra avtalen") {
        forAll(
            row<UUID?>(null),
            row<UUID?>(UUID.fromString("23893d63-fd42-4dd7-9e45-48a5c1a72077")),
            row<UUID?>(PrismodellFixtures.ForhandsgodkjentAft.id),
        ) { prismodellId ->
            validateCreate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = prismodellId)),
                ctx,
            ).shouldBeLeft(
                listOf(FieldError("/prismodellId", "Du må velge en prismodell fra avtalen")),
            )
        }
    }

    test("kan ikke bare opprettes med status GJENNOMFORES") {
        validateCreate(request, ctx.copy(today = request.detaljer.startDato!!)).shouldBeRight()

        validateCreate(request, ctx.copy(today = request.detaljer.sluttDato!!.plusDays(1))).shouldBeLeft(
            listOf(FieldError("/navn", "Du kan ikke opprette en gjennomføring med status Avsluttet")),
        )
    }

    test("skal returnere en ny verdi for 'tilgjengelig for arrangør'-dato når datoen er utenfor gyldig tidsrom") {
        val req = request.copy(detaljer = request.detaljer.copy(startDato = LocalDate.now().plusMonths(1)))
        validateCreate(
            req.copy(detaljer = req.detaljer.copy(tilgjengeligForArrangorDato = avtale.startDato.minusMonths(3))),
            ctx,
        ).shouldBeRight().should {
            it.detaljer.detaljer.tilgjengeligForArrangorDato.shouldBeNull()
        }

        validateCreate(
            req.copy(detaljer = req.detaljer.copy(tilgjengeligForArrangorDato = req.detaljer.startDato!!.plusDays(1))),
            ctx,
        ).shouldBeRight().should {
            it.detaljer.detaljer.tilgjengeligForArrangorDato.shouldBeNull()
        }

        validateCreate(
            req.copy(detaljer = req.detaljer.copy(tilgjengeligForArrangorDato = req.detaljer.startDato.minusDays(1))),
            ctx,
        ).shouldBeRight().should {
            it.detaljer.detaljer.tilgjengeligForArrangorDato shouldBe req.detaljer.startDato.minusDays(1)
        }
    }

    test("sluttDato er påkrevd hvis ikke forhåndsgodkjent avtale") {
        val utenSluttDato = request.copy(detaljer = request.detaljer.copy(sluttDato = null))

        validateCreate(
            utenSluttDato,
            ctx.copy(avtale = ctx.avtale.copy(avtaletype = Avtaletype.FORHANDSGODKJENT)),
        ).shouldBeRight()
        validateCreate(
            utenSluttDato,
            ctx.copy(avtale = ctx.avtale.copy(avtaletype = Avtaletype.AVTALE)),
        ).shouldBeLeft(
            listOf(FieldError("/sluttDato", "Du må legge inn sluttdato for gjennomføringen")),
        )
        validateCreate(
            utenSluttDato,
            ctx.copy(avtale = ctx.avtale.copy(avtaletype = Avtaletype.RAMMEAVTALE)),
        ).shouldBeLeft(
            listOf(FieldError("/sluttDato", "Du må legge inn sluttdato for gjennomføringen")),
        )
        validateCreate(
            utenSluttDato,
            ctx.copy(avtale = ctx.avtale.copy(avtaletype = Avtaletype.OFFENTLIG_OFFENTLIG)),
        ).shouldBeLeft(
            listOf(FieldError("/sluttDato", "Du må legge inn sluttdato for gjennomføringen")),
        )
    }

    test("amoKategorisering er påkrevd for avtale og gjennomføring når tiltakstype er Gruppe AMO") {
        val avtaleUtenAmokategorisering = avtale.copy(
            tiltakskode = TiltakstypeFixtures.GruppeAmo.tiltakskode,
            opplaring = null,
        )

        context(avtaleUtenAmokategorisering, kategoriseringCtx) {
            GjennomforingValidator.validateAmoKategorisering(
                request.detaljer.amoKategorisering,
                request.detaljer.utdanningslop,
            ).shouldBeLeft(
                listOf(
                    FieldError("/avtaleId", "Du må velge en kurstype for avtalen"),
                    FieldError("/amoKategorisering/kurstype", "Du må velge en kurstype"),
                ),
            )
        }
    }

    test("Kurselement må velges for gjennomføring når tiltakstype er Gruppe AMO") {
        val avtaleUtenAmokategorisering = avtale.copy(
            tiltakskode = TiltakstypeFixtures.GruppeAmo.tiltakskode,
            opplaring = OpplaringKategorisering(kurstype = KurstypeFixtures.studiespesialisering.id),
        )

        context(avtaleUtenAmokategorisering, kategoriseringCtx) {
            GjennomforingValidator.validateAmoKategorisering(
                request.detaljer.amoKategorisering,
                request.detaljer.utdanningslop,
            ).shouldBeLeft(
                listOf(
                    FieldError("/amoKategorisering/kurstype", "Du må velge en kurstype"),
                ),
            )
        }
    }

    test("utdanningsprogram og lærefag er påkrevd når tiltakstypen er Gruppe Fag- og yrkesopplæring") {
        val avtaleGruFag = avtale.copy(
            tiltakskode = TiltakstypeFixtures.GruppeFagOgYrkesopplaering.tiltakskode,
        )

        context(avtaleGruFag, kategoriseringCtx) {
            GjennomforingValidator.validateAmoKategorisering(
                request.detaljer.amoKategorisering,
                request.detaljer.utdanningslop,
            ).shouldBeLeft(
                listOf(FieldError("/utdanningslop", "Du må velge utdanningsprogram og lærefag på avtalen")),
            )
        }
    }

    test("arrangøren må være aktiv i Brreg") {
        validateCreate(
            request,
            ctx.copy(arrangor = ArrangorFixtures.underenhet1.oppdaterSlettetDato(LocalDate.of(2024, 1, 1)).toDto()),
        ).shouldBeLeft().shouldContainExactlyInAnyOrder(
            FieldError(
                "/arrangorId",
                "Arrangøren Underenhet 1 AS er slettet i Brønnøysundregistrene. Gjennomføringer kan ikke opprettes for slettede bedrifter",
            ),
        )
    }

    test("validerer at datafelter i gjennomføring i henhold til data i avtalen") {
        validateCreate(
            request.copy(
                detaljer = request.detaljer.copy(
                    startDato = avtale.startDato.minusDays(1),
                    sluttDato = avtale.startDato,
                ),
            ),
            ctx,
        ).shouldBeLeft(
            listOf(FieldError("/startDato", "Du må legge inn en startdato som er etter avtalens startdato")),
        )
        validateCreate(
            request.copy(
                detaljer = request.detaljer.copy(
                    startDato = avtale.sluttDato!!,
                    sluttDato = avtale.startDato,
                ),
            ),
            ctx,
        ).shouldBeLeft(
            listOf(FieldError("/startDato", "Startdato må være før sluttdato")),
        )
        validateCreate(
            request.copy(detaljer = request.detaljer.copy(antallPlasser = 0)),
            ctx,
        ).shouldBeLeft(
            listOf(FieldError("/antallPlasser", "Du må legge inn antall plasser større enn 0")),
        )
        validateCreate(
            request.copy(detaljer = request.detaljer.copy(arrangorId = ArrangorFixtures.underenhet2.id)),
            ctx,
        ).shouldBeLeft(
            listOf(FieldError("/arrangorId", "Du må velge en arrangør fra avtalen")),
        )
    }

    context("oppmøtested") {
        test("oppmøtested er ikke påkrevd") {
            validateCreate(
                request.copy(detaljer = request.detaljer.copy(oppmoteSted = null)),
                ctx,
            ).shouldBeRight()
        }

        test("oppmøtested må være innenfor maks tegn grense") {
            validateCreate(
                request.copy(detaljer = request.detaljer.copy(oppmoteSted = ":)".repeat(251))),
                ctx,
            ).shouldBeLeft(listOf(FieldError("/oppmoteSted", "Du kan bare skrive 500 tegn i \"Oppmøtested\"")))
        }
    }

    context("deltidsprosent") {
        val ctxJobbklubb = ctx.copy(avtale = ctx.avtale.copy(tiltakskode = TiltakstypeFixtures.Jobbklubb.tiltakskode))

        test("deltidsprosent er påkrevd når tiltakstypen krever deltidsprosent") {
            validateCreate(
                request.copy(detaljer = request.detaljer.copy(deltidsprosent = null)),
                ctxJobbklubb,
            ).shouldBeLeft(listOf(FieldError("/deltidsprosent", "Du må velge en deltidsprosent mellom 0 og 100")))
        }

        test("beholder deltidsprosent når tiltakstypen krever deltidsprosent") {
            validateCreate(
                request.copy(detaljer = request.detaljer.copy(deltidsprosent = 50.0)),
                ctxJobbklubb,
            ).shouldBeRight().gjennomforing.deltidsprosent shouldBe 50.0
        }

        test("fjerner deltidsprosent når tiltakstypen ikke krever deltidsprosent") {
            validateCreate(
                request.copy(detaljer = request.detaljer.copy(deltidsprosent = 50.0)),
                ctx,
            ).shouldBeRight().gjennomforing.deltidsprosent.shouldBeNull()
        }
    }

    test("Nav-regioner og Nav-enheter er påkrevd") {
        GjennomforingValidator.validateVeilederinfo(
            request.veilederinformasjon.copy(
                navRegioner = setOf(),
                navKontorer = setOf(),
            ),
            ctx.avtale,
            emptyList(),
        ).shouldBeLeft(
            listOf(
                FieldError("/veilederinformasjon/navRegioner", "Du må velge minst én Nav-region fra avtalen"),
                FieldError("/veilederinformasjon/navKontorer", "Du må velge minst én Nav-enhet fra avtalen"),
            ),
        )
    }

    test("fjerner nav-enheter som ikke er en del av avtalen") {
        GjennomforingValidator.validateVeilederinfo(
            request.veilederinformasjon.copy(
                navRegioner = setOf(Innlandet.enhetsnummer, Oslo.enhetsnummer),
                navKontorer = setOf(Gjovik.enhetsnummer, Sel.enhetsnummer),
                navAndreEnheter = setOf(TiltakOslo.enhetsnummer),
            ),
            ctx.avtale,
            emptyList(),
        ).shouldBeRight().should {
            it.navEnheter.shouldBe(setOf(Innlandet.enhetsnummer, Gjovik.enhetsnummer))
        }
    }

    fun deltaker(status: DeltakerStatusType) = DeltakerFixtures.createDeltaker(
        gjennomforingId = request.id,
        status = status,
        startDato = LocalDate.of(2026, 1, 1),
        sluttDato = null,
        endretTidspunkt = Instant.parse("2026-01-01T00:00:00Z"),
    )

    context("når gjennomføring allerede eksisterer") {
        val gjennomforing = GjennomforingValidator.Context.Gjennomforing(
            arrangorId = ArrangorFixtures.underenhet1.id,
            status = GjennomforingStatusType.GJENNOMFORES,
            oppstart = GjennomforingOppstartstype.LOPENDE,
            pameldingType = GjennomforingPameldingType.DIREKTE_VEDTAK,
            deltakere = emptyList(),
            harTilsagn = false,
            prismodell = PrismodellFixtures.AvtaltPrisPerTimeOppfolging,
        )

        val annenPrismodell = PrismodellFixtures.AvtaltPrisPerManedsverk
        val prismodellTilsagnPerDeltaker = PrismodellFixtures.TilsagnPerDeltaker
        val annenPrismodellTilsagnPerDeltaker = prismodellTilsagnPerDeltaker.copy(id = UUID.randomUUID())

        test("endring krever en prismodell fra avtalen") {
            forAll(
                row<UUID?>(null),
                row<UUID?>(UUID.fromString("23893d63-fd42-4dd7-9e45-48a5c1a72077")),
                row<UUID?>(PrismodellFixtures.ForhandsgodkjentAft.id),
            ) { prismodellId ->
                validateUpdate(
                    request.copy(detaljer = request.detaljer.copy(prismodellId = prismodellId)),
                    ctx.copy(previous = gjennomforing),
                ).shouldBeLeft(
                    listOf(FieldError("/prismodellId", "Du må velge en prismodell fra avtalen")),
                )
            }
        }

        test("tilsagn sperrer bytte fra tilsagn per deltaker") {
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = annenPrismodell.id)),
                ctx.copy(previous = gjennomforing.copy(prismodell = prismodellTilsagnPerDeltaker, harTilsagn = true)),
            ).shouldBeLeft().shouldContain(
                FieldError(
                    "/prismodellId",
                    "Du kan ikke bytte til eller fra «Tilsagn skal knyttes til deltaker» fordi det finnes tilsagn på gjennomføringen.",
                ),
            )
        }

        test("deltakelse sperrer bytte til tilsagn per deltaker") {
            val deltakere = listOf(deltaker(DeltakerStatusType.VENTER_PA_OPPSTART), deltaker(DeltakerStatusType.DELTAR))
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = prismodellTilsagnPerDeltaker.id)),
                ctx.copy(previous = gjennomforing.copy(deltakere = deltakere)),
            ).shouldBeLeft().shouldContain(
                FieldError(
                    "/prismodellId",
                    "Du kan ikke bytte til eller fra «Tilsagn skal knyttes til deltaker» fordi én eller flere har deltatt på gjennomføringen.",
                ),
            )
        }

        test("deltakere som venter på oppstart sperrer ikke bytte til tilsagn per deltaker") {
            val deltakere = listOf(deltaker(DeltakerStatusType.VENTER_PA_OPPSTART))
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = prismodellTilsagnPerDeltaker.id)),
                ctx.copy(previous = gjennomforing.copy(deltakere = deltakere)),
            ).shouldBeRight()
        }

        test("skal godta å beholde prismodell tilsagn per deltaker") {
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = prismodellTilsagnPerDeltaker.id)),
                ctx.copy(previous = gjennomforing.copy(prismodell = prismodellTilsagnPerDeltaker, harTilsagn = true)),
            ).shouldBeRight()
        }

        test("skal godta å bytte til en annen prismodell tilsagn per deltaker") {
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = annenPrismodellTilsagnPerDeltaker.id)),
                ctx.copy(
                    previous = gjennomforing.copy(
                        prismodell = prismodellTilsagnPerDeltaker,
                        harTilsagn = true,
                    ),
                    avtale = ctx.avtale.copy(
                        prisinfo = Avtale.Prisinfo.Egendefinert(
                            ctx.avtale.prisinfo.toList() + annenPrismodellTilsagnPerDeltaker,
                        ),
                    ),
                ),
            ).shouldBeRight()
        }

        test("skal godta bytte mellom to prismodeller som ikke er tilsagn per deltaker") {
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = annenPrismodell.id)),
                ctx.copy(previous = gjennomforing),
            ).shouldBeRight()
        }

        test("skal godta endring til eller fra prismodell A når gjennomføringen ikke har deltakere eller tilsagn") {
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = prismodellTilsagnPerDeltaker.id)),
                ctx.copy(previous = gjennomforing),
            ).shouldBeRight()
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(prismodellId = annenPrismodell.id)),
                ctx.copy(
                    previous = gjennomforing.copy(prismodell = prismodellTilsagnPerDeltaker),
                ),
            ).shouldBeRight()
        }

        test("Skal godta endringer for startdato selv om gjennomføringen er aktiv, men startdato skal ikke kunne settes til før avtaledatoen") {
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(startDato = avtale.startDato.plusDays(5))),
                ctx.copy(previous = gjennomforing),
            )
                .shouldBeRight()
            validateUpdate(
                request.copy(detaljer = request.detaljer.copy(startDato = avtale.startDato.minusDays(1))),
                ctx.copy(previous = gjennomforing),
            )
                .shouldBeLeft(
                    listOf(
                        FieldError("/startDato", "Du må legge inn en startdato som er etter avtalens startdato"),
                    ),
                )
        }

        test("godtar ikke endringer for sluttdato tilbake i tid når gjennomføringen er aktiv") {
            validateUpdate(
                request.copy(
                    detaljer = request.detaljer.copy(
                        startDato = LocalDate.now().minusDays(2),
                        sluttDato = LocalDate.now().minusDays(1),
                    ),
                ),
                ctx.copy(previous = gjennomforing, avtale = ctx.avtale.copy(startDato = LocalDate.now().minusDays(2))),
            ).shouldBeLeft(
                listOf(
                    FieldError(
                        "/sluttDato",
                        "Du kan ikke sette en sluttdato bakover i tid når gjennomføringen er aktiv",
                    ),
                ),
            )
            validateUpdate(
                request.copy(
                    detaljer = request.detaljer.copy(
                        startDato = LocalDate.now().minusDays(2),
                        sluttDato = LocalDate.now().minusDays(1),
                    ),
                ),
                ctx.copy(
                    previous = gjennomforing,
                    avtale = ctx.avtale.copy(startDato = LocalDate.now().minusDays(2)),
                ),
            ).shouldBeLeft(
                listOf(
                    FieldError(
                        "/sluttDato",
                        "Du kan ikke sette en sluttdato bakover i tid når gjennomføringen er aktiv",
                    ),
                ),
            )
        }

        test("skal godta endringer selv om avtale er avbrutt") {
            validateUpdate(
                request,
                ctx.copy(
                    previous = gjennomforing,
                    avtale = ctx.avtale.copy(
                        status = AvtaleStatus.Avbrutt(tidspunkt = LocalDateTime.now(), listOf(), null),
                    ),
                ),
            ).shouldBeRight()
        }

        test("skal feile når gjennomføring er avbrutt") {
            validateUpdate(
                request,
                ctx.copy(previous = gjennomforing.copy(status = GjennomforingStatusType.AVBRUTT)),
            ).shouldBeLeft().shouldContainExactlyInAnyOrder(
                FieldError("/navn", "Du kan ikke gjøre endringer på en gjennomføring med status Avbrutt"),
            )
        }

        test("skal feile når gjennomføring er avsluttet") {
            validateUpdate(
                request,
                ctx.copy(previous = gjennomforing.copy(status = GjennomforingStatusType.AVSLUTTET)),
            ).shouldBeLeft().shouldContainExactlyInAnyOrder(
                FieldError("/navn", "Du kan ikke gjøre endringer på en gjennomføring med status Avsluttet"),
            )
        }
    }

    context("når gjennomføring har deltakere") {
        val gjennomforing = GjennomforingValidator.Context.Gjennomforing(
            arrangorId = ArrangorFixtures.underenhet1.id,
            status = GjennomforingStatusType.GJENNOMFORES,
            oppstart = GjennomforingOppstartstype.FELLES,
            pameldingType = GjennomforingPameldingType.DIREKTE_VEDTAK,
            deltakere = listOf(deltaker(DeltakerStatusType.VENTER_PA_OPPSTART)),
            harTilsagn = false,
            prismodell = PrismodellFixtures.AvtaltPrisPerTimeOppfolging,
        )

        test("skal ikke kunne endre oppstartstype") {
            validateUpdate(
                request.copy(
                    detaljer = request.detaljer.copy(oppstart = GjennomforingOppstartstype.LOPENDE),
                ),
                ctx.copy(
                    previous = gjennomforing,
                    avtale = ctx.avtale.copy(
                        tiltakskode = TiltakstypeFixtures.Jobbklubb.tiltakskode,
                    ),
                ),
            ).shouldBeLeft().shouldContainExactlyInAnyOrder(
                FieldError(
                    "/oppstart",
                    "Oppstartstype kan ikke endres fordi det er deltakere koblet til gjennomføringen",
                ),
            )
        }

        test("skal ikke kunne endre påmeldingstype") {
            validateUpdate(
                request.copy(
                    detaljer = request.detaljer.copy(
                        pameldingType = GjennomforingPameldingType.TRENGER_GODKJENNING,
                        oppstart = GjennomforingOppstartstype.FELLES,
                    ),
                ),
                ctx.copy(
                    previous = gjennomforing,
                    avtale = ctx.avtale.copy(
                        tiltakskode = TiltakstypeFixtures.Jobbklubb.tiltakskode,
                    ),
                ),
            ).shouldBeLeft().shouldContainExactlyInAnyOrder(
                FieldError(
                    "/pameldingType",
                    "Påmeldingstype kan ikke endres fordi det er deltakere koblet til gjennomføringen",
                ),
            )
        }
    }

    context("slettede nav ansatte") {
        val ansatt = NavAnsattFixture.FetterAnton.skalSlettes(LocalDate.now())

        test("Slettede kontaktpersoner valideres") {
            GjennomforingValidator.validateVeilederinfo(
                request.veilederinformasjon,
                ctx.avtale,
                listOf(ansatt),
            ).shouldBeLeft().shouldContainExactlyInAnyOrder(
                FieldError("/veilederinformasjon/kontaktpersoner", "Nav identer DD3 er slettet og må fjernes"),
            )
        }
    }
})
