package no.nav.mulighetsrommet.admin.gjennomforing

import arrow.core.Either
import arrow.core.right
import no.nav.mulighetsrommet.admin.arrangor.ArrangorDto
import no.nav.mulighetsrommet.admin.avtale.AmoKategoriseringRequest
import no.nav.mulighetsrommet.api.domain.avtale.Avtale
import no.nav.mulighetsrommet.api.domain.avtale.AvtaleStatus
import no.nav.mulighetsrommet.api.domain.deltaker.Deltaker
import no.nav.mulighetsrommet.api.domain.gjennomforing.Artskontokode
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.gjennomforing.utledArtskontokode
import no.nav.mulighetsrommet.api.domain.navansatt.NavAnsatt
import no.nav.mulighetsrommet.api.domain.opplaring.Bransje
import no.nav.mulighetsrommet.api.domain.opplaring.ForerkortKlasse
import no.nav.mulighetsrommet.api.domain.opplaring.InnholdElement
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.opplaring.Utdanningslop
import no.nav.mulighetsrommet.api.domain.opplaring.UtdanningslopDetaljer
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.tiltak.PrismodellType
import no.nav.mulighetsrommet.model.Avtaletype
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import no.nav.mulighetsrommet.model.GjennomforingStatusType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.TiltakstypeEgenskap
import no.nav.mulighetsrommet.validation.FieldError
import no.nav.mulighetsrommet.validation.FieldValidator
import no.nav.mulighetsrommet.validation.Validated
import no.nav.mulighetsrommet.validation.validation
import java.time.LocalDate
import java.util.UUID
import kotlin.reflect.KProperty1

object GjennomforingValidator {
    private const val MAKS_ANTALL_TEGN_OPPMOTE_STED = 500

    data class Context(
        val today: LocalDate,
        val avtale: Avtale,
        val kategorisering: Kategorisering,
        val arrangor: ArrangorDto?,
        val previous: Gjennomforing? = null,
    ) {
        data class Gjennomforing(
            val arrangorId: UUID,
            val status: GjennomforingStatusType,
            val oppstart: GjennomforingOppstartstype,
            val pameldingType: GjennomforingPameldingType,
            val deltakere: List<Deltaker>,
            val harTilsagn: Boolean,
            val prismodell: Prismodell,
        )

        data class Kategorisering(
            val kurstyper: Set<Kurstype>,
            val bransjer: Set<Bransje>,
            val forerkort: Set<ForerkortKlasse>,
            val innholdElementer: Set<InnholdElement>,
            val utdanninger: List<UtdanningslopDetaljer>,
        )

        fun harEgenskap(vararg egenskap: TiltakstypeEgenskap): Boolean {
            return avtale.tiltakskode.harEgenskap(*egenskap)
        }
    }

    data class CreateGjennomforingResult(
        val gjennomforing: UpsertGjennomforing,
        val detaljer: DetaljerResult,
    )

    fun validateCreateGjennomforing(
        ctx: Context,
        id: UUID,
        request: GjennomforingDetaljerRequest,
    ): Validated<CreateGjennomforingResult> = validation {
        validate(ctx.arrangor != null && ctx.arrangor.slettetDato == null) {
            FieldError.of(
                "Arrangøren ${ctx.arrangor?.navn} er slettet i Brønnøysundregistrene. Gjennomføringer kan ikke opprettes for slettede bedrifter",
                GjennomforingDetaljerRequest::arrangorId,
            )
        }
        validate(request.startDato != null && request.startDato >= ctx.avtale.startDato) {
            FieldError.of(
                "Du må legge inn en startdato som er etter avtalens startdato",
                GjennomforingDetaljerRequest::startDato,
            )
        }
        validate(ctx.avtale.status == AvtaleStatus.Aktiv) {
            FieldError.of(
                "Avtalen må være aktiv for å kunne opprette tiltak",
                GjennomforingRequest::avtaleId,
            )
        }

        val result = validateDetaljer(ctx, id, request).bind()
        validate(result.detaljer.status == GjennomforingStatusType.GJENNOMFORES) {
            FieldError.of(
                "Du kan ikke opprette en gjennomføring med status ${result.detaljer.status.beskrivelse}",
                GjennomforingDetaljerRequest::navn,
            )
        }

        CreateGjennomforingResult(
            gjennomforing = UpsertGjennomforing(
                id = id,
                type = GjennomforingType.AVTALE,
                tiltakskode = ctx.avtale.tiltakskode,
                artskontokode = result.artskontokode,
                avtaleId = ctx.avtale.id,
                arrangorId = result.detaljer.arrangorId,
                navn = result.detaljer.navn,
                startDato = result.detaljer.startDato,
                sluttDato = result.detaljer.sluttDato,
                status = result.detaljer.status,
                deltidsprosent = result.detaljer.deltidsprosent,
                antallPlasser = result.detaljer.antallPlasser,
                prismodellId = result.detaljer.prismodellId,
                oppstart = result.detaljer.oppstart,
                pameldingType = result.detaljer.pameldingType,
                ansvarligEnhet = result.detaljer.ansvarligEnhet,
                arenaTiltaksnummer = null,
                arenaAnsvarligEnhet = null,
            ),
            detaljer = result,
        )
    }

    data class DetaljerResult(
        val detaljer: UpdateGjennomforingDetaljer,
        val administratorer: Set<NavIdent>,
        val arrangorKontaktpersoner: Set<UUID>,
        val kategorisering: OpplaringKategorisering?,
        val artskontokode: Artskontokode?,
    )

    fun validateUpdateDetaljer(
        ctx: Context,
        id: UUID,
        request: GjennomforingDetaljerRequest,
    ): Validated<DetaljerResult> = validation {
        requireNotNull(ctx.previous) {
            FieldError.of("Gjennomføring mangler i valideringskontekst")
        }

        validate(ctx.previous.status == GjennomforingStatusType.GJENNOMFORES) {
            FieldError.of(
                "Du kan ikke gjøre endringer på en gjennomføring med status ${ctx.previous.status.beskrivelse}",
                GjennomforingDetaljerRequest::navn,
            )
        }
        validate(request.arrangorId == ctx.previous.arrangorId) {
            FieldError.of(
                "Du kan ikke endre arrangør når gjennomføringen er aktiv",
                GjennomforingDetaljerRequest::arrangorId,
            )
        }
        val valgtPrismodell = ctx.avtale.prisinfo.toList().find { it.id == request.prismodellId }
        val varTilsagnPerDeltaker = ctx.previous.prismodell is Prismodell.TilsagnPerDeltaker
        val blirTilsagnPerDeltaker = valgtPrismodell is Prismodell.TilsagnPerDeltaker
        if (valgtPrismodell != null && varTilsagnPerDeltaker != blirTilsagnPerDeltaker) {
            val navn = PrismodellType.TILSAGN_PER_DELTAKER.navn
            validate(ctx.previous.deltakere.none { it.harDeltatt() }) {
                FieldError.of(
                    "Du kan ikke bytte til eller fra «$navn» fordi én eller flere har deltatt på gjennomføringen.",
                    GjennomforingDetaljerRequest::prismodellId,
                )
            }
            validate(!ctx.previous.harTilsagn) {
                FieldError.of(
                    "Du kan ikke bytte til eller fra «$navn» fordi det finnes tilsagn på gjennomføringen.",
                    GjennomforingDetaljerRequest::prismodellId,
                )
            }
        }
        validate(request.startDato != null && !request.startDato.isBefore(ctx.avtale.startDato)) {
            FieldError.of(
                "Du må legge inn en startdato som er etter avtalens startdato",
                GjennomforingDetaljerRequest::startDato,
            )
        }
        validate(request.sluttDato == null || request.sluttDato >= ctx.today) {
            FieldError.of(
                "Du kan ikke sette en sluttdato bakover i tid når gjennomføringen er aktiv",
                GjennomforingDetaljerRequest::sluttDato,
            )
        }
        validate(ctx.previous.deltakere.isEmpty() || request.oppstart == ctx.previous.oppstart) {
            FieldError.of(
                "Oppstartstype kan ikke endres fordi det er deltakere koblet til gjennomføringen",
                GjennomforingDetaljerRequest::oppstart,
            )
        }
        validate(ctx.previous.deltakere.isEmpty() || request.pameldingType == ctx.previous.pameldingType) {
            FieldError.of(
                "Påmeldingstype kan ikke endres fordi det er deltakere koblet til gjennomføringen",
                GjennomforingDetaljerRequest::pameldingType,
            )
        }

        validateDetaljer(ctx, id, request).bind()
    }

    private fun validateDetaljer(
        ctx: Context,
        id: UUID,
        request: GjennomforingDetaljerRequest,
    ): Validated<DetaljerResult> = validation {
        var detaljer = request

        validate(detaljer.administratorer.isNotEmpty()) {
            FieldError.of(
                "Du må velge minst én administrator",
                GjennomforingDetaljerRequest::administratorer,
            )
        }
        validate(ctx.avtale.avtaletype == Avtaletype.FORHANDSGODKJENT || detaljer.sluttDato != null) {
            FieldError.of(
                "Du må legge inn sluttdato for gjennomføringen",
                GjennomforingDetaljerRequest::sluttDato,
            )
        }
        validate(detaljer.startDato != null) {
            FieldError.of("Du må sette en startdato", GjennomforingDetaljerRequest::startDato)
        }
        validate(detaljer.sluttDato == null || (detaljer.startDato != null && detaljer.startDato <= detaljer.sluttDato)) {
            FieldError.of("Startdato må være før sluttdato", GjennomforingDetaljerRequest::startDato)
        }
        validate(detaljer.antallPlasser != null && detaljer.antallPlasser > 0) {
            FieldError.of(
                "Du må legge inn antall plasser større enn 0",
                GjennomforingDetaljerRequest::antallPlasser,
            )
        }
        if (ctx.harEgenskap(TiltakstypeEgenskap.KREVER_DELTIDSPROSENT_FOR_AVTALER)) {
            validate(detaljer.deltidsprosent != null && detaljer.deltidsprosent > 0 && detaljer.deltidsprosent <= 100) {
                FieldError.of(
                    "Du må velge en deltidsprosent mellom 0 og 100",
                    GjennomforingDetaljerRequest::deltidsprosent,
                )
            }
        } else {
            detaljer = detaljer.copy(deltidsprosent = null)
        }
        validateNotNull(detaljer.oppstart) {
            FieldError.of(
                "Oppstartstype må være satt",
                GjennomforingDetaljerRequest::oppstart,
            )
        }
        validateNotNull(detaljer.pameldingType) {
            FieldError.of(
                "Påmeldingstype må være satt",
                GjennomforingDetaljerRequest::pameldingType,
            )
        }
        validate(detaljer.oppmoteSted == null || detaljer.oppmoteSted.length <= MAKS_ANTALL_TEGN_OPPMOTE_STED) {
            FieldError.of(
                "Du kan bare skrive $MAKS_ANTALL_TEGN_OPPMOTE_STED tegn i \"Oppmøtested\"",
                GjennomforingDetaljerRequest::oppmoteSted,
            )
        }
        val prismodell = validateNotNull(ctx.avtale.prisinfo.toList().find { it.id == detaljer.prismodellId }) {
            FieldError.of(
                "Du må velge en prismodell fra avtalen",
                GjennomforingDetaljerRequest::prismodellId,
            )
        }
        validateNotNull(detaljer.ansvarligEnhet) {
            FieldError.of(
                "Du må velge ansvarlig enhet",
                GjennomforingDetaljerRequest::ansvarligEnhet,
            )
        }
        when (detaljer.oppstart) {
            GjennomforingOppstartstype.LOPENDE -> if (ctx.harEgenskap(TiltakstypeEgenskap.KREVER_DIREKTE_VEDTAK_FOR_LOPENDE_OPPSTART)) {
                validate(detaljer.pameldingType == GjennomforingPameldingType.DIREKTE_VEDTAK) {
                    FieldError.of(
                        "Påmeldingstype må være “direkte vedtak” når tiltaket har løpende oppstart",
                        GjennomforingDetaljerRequest::pameldingType,
                    )
                }
            }

            GjennomforingOppstartstype.FELLES -> validate(detaljer.pameldingType == GjennomforingPameldingType.TRENGER_GODKJENNING) {
                FieldError.of(
                    "Påmeldingstype må være “trenger godkjenning” når tiltaket har felles oppstart",
                    GjennomforingDetaljerRequest::pameldingType,
                )
            }

            GjennomforingOppstartstype.ENKELTPLASS -> error {
                FieldError.of("Tiltaket støtter ikke enkeltplasser", GjennomforingDetaljerRequest::oppstart)
            }

            null -> error {
                FieldError.of("Oppstartstype er påkrevd", GjennomforingDetaljerRequest::oppstart)
            }
        }

        if (ctx.harEgenskap(TiltakstypeEgenskap.KREVER_DIREKTE_VEDTAK)) {
            validate(detaljer.oppstart == GjennomforingOppstartstype.LOPENDE) {
                FieldError.of("Tiltaket må ha løpende oppstart", GjennomforingDetaljerRequest::oppstart)
            }
            validate(detaljer.pameldingType == GjennomforingPameldingType.DIREKTE_VEDTAK) {
                FieldError.of("Påmeldingstype må være “direkte vedtak”", GjennomforingDetaljerRequest::pameldingType)
            }
        }

        validate(detaljer.arrangorId in ctx.avtale.arrangor?.underenheter.orEmpty()) {
            FieldError.of("Du må velge en arrangør fra avtalen", GjennomforingDetaljerRequest::arrangorId)
        }

        detaljer = validateOrResetTilgjengeligForArrangorDato(detaljer)

        val kategorisering = context(ctx.avtale, ctx.kategorisering) {
            validateAmoKategorisering(
                detaljer.amoKategorisering,
                detaljer.utdanningslop,
            ).bind()
        }

        DetaljerResult(
            detaljer = UpdateGjennomforingDetaljer(
                id = id,
                arrangorId = requireNotNull(ctx.arrangor?.id) {
                    FieldError.of("Du må velge en arrangør", GjennomforingDetaljerRequest::arrangorId)
                },
                oppstart = requireNotNull(detaljer.oppstart),
                pameldingType = requireNotNull(detaljer.pameldingType),
                navn = detaljer.navn,
                startDato = detaljer.startDato,
                sluttDato = detaljer.sluttDato,
                status = resolveStatus(ctx, detaljer),
                deltidsprosent = detaljer.deltidsprosent,
                antallPlasser = requireNotNull(detaljer.antallPlasser),
                prismodellId = detaljer.prismodellId,
                oppmoteSted = detaljer.oppmoteSted?.ifBlank { null },
                tilgjengeligForArrangorDato = detaljer.tilgjengeligForArrangorDato,
                ansvarligEnhet = requireNotNull(detaljer.ansvarligEnhet),
            ),
            administratorer = detaljer.administratorer,
            arrangorKontaktpersoner = detaljer.arrangorKontaktpersoner,
            kategorisering = kategorisering,
            artskontokode = utledArtskontokode(ctx.avtale.tiltakskode, requireNotNull(prismodell).type),
        )
    }

    data class VeilederinfoResult(
        val navEnheter: Set<NavEnhetNummer>,
        val kontaktpersoner: Set<SetGjennomforingKontaktperson>,
    )

    fun validateVeilederinfo(
        request: GjennomforingVeilederinfoRequest,
        avtale: Avtale,
        kontaktpersoner: List<NavAnsatt>,
    ): Validated<VeilederinfoResult> = validation(GjennomforingRequest::veilederinformasjon) {
        validateSlettetNavAnsatte(kontaktpersoner, GjennomforingVeilederinfoRequest::kontaktpersoner)

        val navRegioner = avtale.veilederinfo.navEnheter.intersect(request.navRegioner.toSet())
        validate(navRegioner.isNotEmpty()) {
            FieldError.of(
                "Du må velge minst én Nav-region fra avtalen",
                GjennomforingVeilederinfoRequest::navRegioner,
            )
        }

        val navKontorer = avtale.veilederinfo.navEnheter.intersect(request.navKontorer.toSet())
        val navAndreEnheter = avtale.veilederinfo.navEnheter.intersect(request.navAndreEnheter.toSet())
        validate((navKontorer + navAndreEnheter).isNotEmpty()) {
            FieldError.of(
                "Du må velge minst én Nav-enhet fra avtalen",
                GjennomforingVeilederinfoRequest::navKontorer,
            )
        }

        VeilederinfoResult(
            navEnheter = navRegioner + navKontorer + navAndreEnheter,
            kontaktpersoner = request.kontaktpersoner
                .map { SetGjennomforingKontaktperson(it.navIdent, it.beskrivelse) }
                .toSet(),
        )
    }

    fun validateTilgjengeligForArrangorDato(
        tilgjengeligForArrangorDato: LocalDate?,
        startDato: LocalDate,
    ): Either<List<FieldError>, LocalDate> = validation {
        requireValid(tilgjengeligForArrangorDato != null) {
            FieldError.of("Dato må være satt", SetTilgjengligForArrangorRequest::tilgjengeligForArrangorDato)
        }

        validate(tilgjengeligForArrangorDato >= LocalDate.now()) {
            FieldError.of(
                "Du må velge en dato som er etter dagens dato",
                GjennomforingDetaljerRequest::tilgjengeligForArrangorDato,
            )
        }

        validate(tilgjengeligForArrangorDato <= startDato) {
            FieldError.of(
                "Du må velge en dato som er før gjennomføringens oppstartsdato",
                GjennomforingDetaljerRequest::tilgjengeligForArrangorDato,
            )
        }

        tilgjengeligForArrangorDato
    }

    private fun FieldValidator.validateUtdanningslop(
        avtale: Avtale,
        utdanningslop: Utdanningslop?,
    ): Validated<Utdanningslop?> {
        requireValid(utdanningslop != null) {
            FieldError.of(
                "Du må velge utdanningsprogram og lærefag på avtalen",
                GjennomforingDetaljerRequest::utdanningslop,
            )
        }
        validate(utdanningslop.utdanninger.isNotEmpty()) {
            FieldError.of(
                "Du må velge minst ett lærefag",
                GjennomforingDetaljerRequest::utdanningslop,
            )
        }
        validate(utdanningslop.utdanningsprogram == avtale.opplaring?.utdanningslop?.utdanningsprogram) {
            FieldError.of(
                "Utdanningsprogrammet må være det samme som for avtalen",
                GjennomforingDetaljerRequest::utdanningslop,
            )
        }
        val avtalensUtdanninger = avtale.opplaring?.utdanningslop?.utdanninger.orEmpty()
        validate(avtalensUtdanninger.containsAll(utdanningslop.utdanninger)) {
            FieldError.of(
                "Lærefag må være valgt fra avtalens lærefag, minst ett av lærefagene mangler i avtalen.",
                GjennomforingDetaljerRequest::utdanningslop,
            )
        }

        return utdanningslop.right()
    }

    context(avtale: Avtale, kategorisering: Context.Kategorisering)
    fun validateAmoKategorisering(
        amoKategorisering: AmoKategoriseringRequest?,
        utdanningslop: Utdanningslop?,
    ): Either<List<FieldError>, OpplaringKategorisering?> = validation {
        when (avtale.tiltakskode) {
            Tiltakskode.GRUPPE_ARBEIDSMARKEDSOPPLAERING,
            Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
            Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            Tiltakskode.STUDIESPESIALISERING,
            -> validate(avtale.opplaring != null) {
                FieldError.of("Du må velge en kurstype for avtalen", GjennomforingRequest::avtaleId)
            }

            else -> Unit
        }

        when (avtale.tiltakskode) {
            Tiltakskode.GRUPPE_ARBEIDSMARKEDSOPPLAERING -> {
                requireValid(amoKategorisering?.kurstype != null) {
                    FieldError.of(
                        "Du må velge en kurstype",
                        GjennomforingDetaljerRequest::amoKategorisering,
                        AmoKategoriseringRequest::kurstype,
                    )
                }
                if (amoKategorisering.kurstype == Kurstype.Kode.BRANSJE_OG_YRKESRETTET) {
                    requireValid(amoKategorisering.bransje != null) {
                        FieldError.of(
                            "Du må velge en bransje",
                            GjennomforingDetaljerRequest::amoKategorisering,
                            AmoKategoriseringRequest::bransje,
                        )
                    }
                }
                amoKategorisering.toOpplaringKategorisering()
            }

            Tiltakskode.ARBEIDSMARKEDSOPPLAERING -> {
                requireValid(amoKategorisering?.bransje != null) {
                    FieldError.of(
                        "Du må velge en bransje",
                        GjennomforingDetaljerRequest::amoKategorisering,
                        AmoKategoriseringRequest::bransje,
                    )
                }
                amoKategorisering.copy(kurstype = Kurstype.Kode.BRANSJE_OG_YRKESRETTET).toOpplaringKategorisering()
            }

            Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV -> {
                requireValid(amoKategorisering?.kurstype != null) {
                    FieldError.of(
                        "Du må velge en kurstype",
                        GjennomforingDetaljerRequest::amoKategorisering,
                        AmoKategoriseringRequest::kurstype,
                    )
                }
                amoKategorisering.toOpplaringKategorisering()
            }

            Tiltakskode.STUDIESPESIALISERING,
            -> AmoKategoriseringRequest(kurstype = Kurstype.Kode.STUDIESPESIALISERING).toOpplaringKategorisering()

            Tiltakskode.FAG_OG_YRKESOPPLAERING,
            Tiltakskode.GRUPPE_FAG_OG_YRKESOPPLAERING,
            Tiltakskode.ENKELTPLASS_FAG_OG_YRKESOPPLAERING,
            -> {
                val validatedUtdanningslop = validateUtdanningslop(avtale, utdanningslop).bind()
                OpplaringKategorisering(utdanningslop = validatedUtdanningslop)
            }

            else -> null
        }
    }

    private fun resolveStatus(
        ctx: Context,
        request: GjennomforingDetaljerRequest,
    ): GjennomforingStatusType {
        return when (ctx.previous?.status) {
            GjennomforingStatusType.AVLYST, GjennomforingStatusType.AVBRUTT -> ctx.previous.status

            else -> if (request.sluttDato == null || !request.sluttDato.isBefore(ctx.today)) {
                GjennomforingStatusType.GJENNOMFORES
            } else {
                GjennomforingStatusType.AVSLUTTET
            }
        }
    }

    private fun FieldValidator.validateSlettetNavAnsatte(
        navAnsatte: List<NavAnsatt>,
        property: KProperty1<*, *>,
    ) {
        val slettedeNavIdenter = navAnsatte.filter { it.skalSlettesDato != null }
        validate(slettedeNavIdenter.isEmpty()) {
            FieldError.of(
                "Nav identer " + slettedeNavIdenter.joinToString(", ") { it.navIdent.value } + " er slettet og må fjernes",
                property,
            )
        }
    }

    private fun FieldValidator.validateOrResetTilgjengeligForArrangorDato(detaljer: GjennomforingDetaljerRequest): GjennomforingDetaljerRequest {
        requireValid(detaljer.startDato != null)

        val nextTilgjengeligForArrangorDato = detaljer.tilgjengeligForArrangorDato?.let { date ->
            validateTilgjengeligForArrangorDato(date, detaljer.startDato).fold({ null }, { it })
        }

        return detaljer.copy(tilgjengeligForArrangorDato = nextTilgjengeligForArrangorDato)
    }

    context(ctx: Context.Kategorisering)
    private fun AmoKategoriseringRequest.toOpplaringKategorisering(): OpplaringKategorisering {
        return OpplaringKategorisering(
            kurstype = ctx.kurstyper.find { it.kode == kurstype }?.id,
            bransje = ctx.bransjer.find { it.kode == bransje }?.id,
            forerkort = ctx.forerkort.mapNotNull {
                if (forerkort?.contains(it.kode) == true) {
                    it.id
                } else {
                    null
                }
            }.toSet(),
            innholdElementer = ctx.innholdElementer.mapNotNull {
                if (innholdElementer?.contains(it.kode) == true) {
                    it.id
                } else {
                    null
                }
            }.toSet(),
            norskprove = norskprove,
            sertifiseringer = sertifiseringer?.toSet() ?: emptySet(),
            utdanningslop = null, // TODO: Håndteres seperat per nå, så lenge AmoKategoriseringRequest består
        )
    }
}
