package no.nav.mulighetsrommet.api.arrangorflate.service

import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangforflateUtbetalingLinje
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflatePris
import no.nav.mulighetsrommet.api.arrangorflate.dto.ArrangorflateTilsagnDto
import no.nav.mulighetsrommet.api.arrangorflate.dto.Avbrytelse
import no.nav.mulighetsrommet.api.arrangorflate.dto.UtbetalingsdetaljerDto
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetaling
import no.nav.mulighetsrommet.api.arrangorflate.model.ArrangorflateUtbetalingStatus
import no.nav.mulighetsrommet.api.domain.arrangor.Betalingsreferanse
import no.nav.mulighetsrommet.api.utbetaling.api.UtbetalingType
import no.nav.mulighetsrommet.api.utbetaling.api.toDto
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingBeregningType
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingLinjeStatus
import no.nav.mulighetsrommet.api.utbetaling.model.UtbetalingStatusType
import no.nav.mulighetsrommet.api.utils.DatoUtils.tilNorskDato
import no.nav.mulighetsrommet.model.DataDetails
import no.nav.mulighetsrommet.model.DataDrivenTableDto
import no.nav.mulighetsrommet.model.DataDrivenTableDto.Column.Align
import no.nav.mulighetsrommet.model.DataElement
import no.nav.mulighetsrommet.model.LabeledDataElement
import no.nav.mulighetsrommet.model.LabeledDataElementType
import no.nav.mulighetsrommet.model.Periode
import no.nav.mulighetsrommet.model.withValuta

object UtbetalingsdetaljerMapper {
    fun medPersonopplysninger(
        utbetaling: ArrangorflateUtbetaling,
        linjer: List<ArrangforflateUtbetalingLinje>,
        valgteTilsagn: List<ArrangorflateTilsagnDto>,
        visTilsagnsdeltakere: Boolean,
    ): UtbetalingsdetaljerDto = mapUtbetalingsdetaljer(utbetaling, linjer, valgteTilsagn, MappingVariant.MED_PERSONOPPLYSNINGER, visTilsagnsdeltakere)

    fun utenPersonopplysninger(
        utbetaling: ArrangorflateUtbetaling,
        linjer: List<ArrangforflateUtbetalingLinje>,
        valgteTilsagn: List<ArrangorflateTilsagnDto>,
    ): UtbetalingsdetaljerDto = mapUtbetalingsdetaljer(utbetaling, linjer, valgteTilsagn, MappingVariant.UTEN_PERSONOPPLYSNINGER, visTilsagnsdeltakere = false)
}

private enum class MappingVariant {
    MED_PERSONOPPLYSNINGER,
    UTEN_PERSONOPPLYSNINGER,
}

private fun mapUtbetalingsdetaljer(
    utbetaling: ArrangorflateUtbetaling,
    linjer: List<ArrangforflateUtbetalingLinje>,
    valgteTilsagn: List<ArrangorflateTilsagnDto>,
    mappingVariant: MappingVariant,
    visTilsagnsdeltakere: Boolean,
): UtbetalingsdetaljerDto {
    val status = ArrangorflateUtbetalingStatus.fromUtbetaling(utbetaling.status, utbetaling.blokkeringer, utbetaling.avbrytelse)
    val type = UtbetalingType.from(utbetaling.korreksjon?.gjelderUtbetalingId, utbetaling.tilskuddstype).toDto()
    val pris = ArrangorflatePris.from(UtbetalingBeregningType.from(utbetaling.beregning), status, utbetaling.beregning.output.pris)
    val avbrytelse = Avbrytelse.fromStatus(status, utbetaling.arrangorAvbrutt, utbetaling.avbrytelse)
    val visTilsagn = status in setOf(ArrangorflateUtbetalingStatus.OVERFORT_TIL_UTBETALING, ArrangorflateUtbetalingStatus.UTBETALT) &&
        linjer.isNotEmpty()
    val satsDetaljer = beregningSatsDetaljer(utbetaling.beregning)
    val referanse =
        when (utbetaling.betalingsinformasjon?.referanse) {
            is Betalingsreferanse.KidNummer -> LabeledDataElement.text("KID-nummer", (utbetaling.betalingsinformasjon.referanse as Betalingsreferanse.KidNummer).kid.value)
            is Betalingsreferanse.MeldingTilMottaker -> LabeledDataElement.text("Referanse", (utbetaling.betalingsinformasjon.referanse as Betalingsreferanse.MeldingTilMottaker).melding)
            null -> LabeledDataElement.text("KID-nummer", "-")
        }

    return UtbetalingsdetaljerDto(
        arrangorNavn = utbetaling.arrangor.navn,
        tiltakstypeNavn = utbetaling.tiltakstype.navn,
        innsending = DataDetails(
            header = type.displayNameLong ?: type.displayName,
            entries = listOfNotNull(
                LabeledDataElement.text("Arrangør", "${utbetaling.arrangor.navn} (${utbetaling.arrangor.organisasjonsnummer.value})"),
                utbetaling.innsending?.let { LabeledDataElement.date("Dato innsendt", it.tidspunkt.toLocalDate()) }
                    ?: LabeledDataElement.date("Dato opprettet hos Nav", utbetaling.createdAt.toLocalDate()),
                LabeledDataElement.text("Tiltaksnavn", "${utbetaling.gjennomforing.navn} (${utbetaling.gjennomforing.lopenummer})"),
                LabeledDataElement.text("Tiltakstype", utbetaling.tiltakstype.navn),
                if (utbetaling.arrangorInnsendtAnnenAvtaltPris()) {
                    LabeledDataElement.text("Tiltaksperiode", Periode.formatPeriode(utbetaling.gjennomforing.startDato, utbetaling.gjennomforing.sluttDato))
                } else {
                    null
                },
                utbetaling.utbetalesTidligstTidspunkt?.let { LabeledDataElement.date("Utbetales tidligst", it.tilNorskDato()) },
            ),
        ),
        utbetaling = DataDetails(
            header = "Utbetaling",
            entries = listOf(
                LabeledDataElement.text("Utbetalingsperiode", utbetaling.periode.formatPeriode()),
                when (pris) {
                    is ArrangorflatePris.Beregnet -> LabeledDataElement.money("Beløp", pris.pris)
                    ArrangorflatePris.KreverRegistrering -> LabeledDataElement.text("Beløp", "Ikke registrert")
                },
            ),
        ),
        satsDetaljer = satsDetaljer.map { it.copy(header = it.header.takeIf { satsDetaljer.size > 1 }) },
        betalingsinformasjon = DataDetails(
            header = "Betalingsinformasjon",
            entries = listOfNotNull(
                LabeledDataElement.text(
                    "Kontonummer",
                    utbetaling.betalingsinformasjon?.kontonummer?.value?.let { "${it.take(4)} ${it.substring(4, 6)} ${it.takeLast(5)}" },
                ),
                referanse,
            ),
        ),
        status = DataDetails(
            header = "Utbetalingsstatus",
            entries = listOfNotNull(
                status.toDataElement().label("Status"),
                when (avbrytelse) {
                    is Avbrytelse.Arrangor -> LabeledDataElement.date("Status endret", avbrytelse.avbruttDato)
                    is Avbrytelse.Nav -> LabeledDataElement.date("Status endret", avbrytelse.avbruttDato)
                    null -> null
                },
                if (visTilsagn) {
                    LabeledDataElement.money("Godkjent beløp til utbetaling", linjer.fold(0.withValuta(utbetaling.valuta)) { sum, linje -> sum + linje.pris })
                } else {
                    null
                },
                when (mappingVariant) {
                    MappingVariant.UTEN_PERSONOPPLYSNINGER -> null

                    MappingVariant.MED_PERSONOPPLYSNINGER ->
                        utbetaling.kommentarAvvik
                            ?.takeIf {
                                it.isNotBlank() && utbetaling.status in setOf(
                                    UtbetalingStatusType.FERDIG_BEHANDLET,
                                    UtbetalingStatusType.DELVIS_UTBETALT,
                                    UtbetalingStatusType.UTBETALT,
                                )
                            }
                            ?.let { LabeledDataElement.text("Kommentar fra Nav", it, LabeledDataElementType.MULTILINE) }
                },
            ),
        ),
        avbrytelse = avbrytelse?.let {
            DataDetails(
                header = "Begrunnelse for avbrytelse",
                entries = when (it) {
                    is Avbrytelse.Arrangor -> listOf(LabeledDataElement.text("Begrunnelse", it.begrunnelse, LabeledDataElementType.MULTILINE))

                    is Avbrytelse.Nav -> listOf(
                        LabeledDataElement.text(
                            "Årsaker",
                            it.aarsaker.joinToString("\n") { aarsak ->
                                when (aarsak) {
                                    "TILSAGN_GJORT_OPP" -> "Tilsagnet er gjort opp"
                                    "ANNET" -> "Annet"
                                    else -> aarsak
                                }
                            },
                            LabeledDataElementType.MULTILINE,
                        ),
                        LabeledDataElement.text("Begrunnelse", it.begrunnelse, LabeledDataElementType.MULTILINE),
                    )
                },
            )
        },
        tilsagnHeader = "Tilsagn som er brukt til utbetaling",
        tilsagn = linjer.filter { visTilsagn }.sortedBy { it.tilsagn.bestillingsnummer }.map { linje ->
            DataDetails(
                header = "Tilsagn ${linje.tilsagn.bestillingsnummer}",
                entries = listOf(
                    DataElement.Link(
                        text = linje.tilsagn.bestillingsnummer,
                        href = "/${utbetaling.arrangor.organisasjonsnummer.value}/tilsagn/${linje.tilsagn.id}",
                    ).label("Tilsagn"),
                    LabeledDataElement.money("Beløp til utbetaling", linje.pris),
                    linje.status.toArrangorDataElement().label("Status"),
                    LabeledDataElement.date("Status endret", linje.statusSistOppdatert?.toLocalDate()),
                    LabeledDataElement.text("Enhet", linje.tilsagn.kostnadssted.navn),
                ),
            )
        },
        valgteTilsagn = mapValgteTilsagn(
            valgteTilsagn,
            mappingVariant,
            visDeltakere = visTilsagnsdeltakere && mappingVariant == MappingVariant.MED_PERSONOPPLYSNINGER,
        ),
    )
}

internal enum class ValgteTilsagnKolonne(val key: String, val label: String, val align: Align = Align.LEFT) {
    DELTAKERE("deltakere", "Deltakere"),
    TYPE("type", "Type"),
    ENHET("enhet", "Enhet"),
    PERIODE("periode", "Periode"),
    TOTALBELOP("totalbelop", "Totalbeløp", Align.RIGHT),
    GJENSTAENDE_BELOP("gjenstaendeBelop", "Gjenstående beløp", Align.RIGHT),
}

private fun mapValgteTilsagn(
    valgteTilsagn: List<ArrangorflateTilsagnDto>,
    mappingVariant: MappingVariant,
    visDeltakere: Boolean,
): DataDrivenTableDto? {
    if (valgteTilsagn.isEmpty()) return null

    val harSynligeDeltakere = visDeltakere && valgteTilsagn.any { it.deltakere.isNotEmpty() }
    val kolonner = ValgteTilsagnKolonne.entries.filter { kolonne ->
        when (kolonne) {
            ValgteTilsagnKolonne.DELTAKERE -> harSynligeDeltakere
            ValgteTilsagnKolonne.GJENSTAENDE_BELOP -> mappingVariant == MappingVariant.MED_PERSONOPPLYSNINGER
            else -> true
        }
    }
    return DataDrivenTableDto(
        columns = kolonner.map { DataDrivenTableDto.Column(it.key, it.label, align = it.align) },
        rows = valgteTilsagn.map { tilsagn ->
            DataDrivenTableDto.Row(
                cells = kolonner.associate { kolonne ->
                    kolonne.key to when (kolonne) {
                        ValgteTilsagnKolonne.DELTAKERE -> mapTilsagnsdeltakere(tilsagn.deltakere)
                        ValgteTilsagnKolonne.TYPE -> mapTilsagnstype(tilsagn, mappingVariant)
                        ValgteTilsagnKolonne.ENHET -> DataElement.text(tilsagn.kostnadssted.navn)
                        ValgteTilsagnKolonne.PERIODE -> DataElement.periode(tilsagn.periode)
                        ValgteTilsagnKolonne.TOTALBELOP -> DataElement.money(tilsagn.bruktBelop + tilsagn.gjenstaendeBelop)
                        ValgteTilsagnKolonne.GJENSTAENDE_BELOP -> DataElement.money(tilsagn.gjenstaendeBelop)
                    }
                },
            )
        },
    )
}

private fun mapTilsagnstype(tilsagn: ArrangorflateTilsagnDto, mappingVariant: MappingVariant): DataElement {
    val tekst = "${tilsagn.type.displayName()} (${tilsagn.bestillingsnummer})"
    return when (mappingVariant) {
        MappingVariant.MED_PERSONOPPLYSNINGER -> DataElement.Link(
            text = tekst,
            href = "/${tilsagn.arrangor.organisasjonsnummer.value}/tilsagn/${tilsagn.id}",
        )

        MappingVariant.UTEN_PERSONOPPLYSNINGER -> DataElement.text(tekst)
    }
}

private fun mapTilsagnsdeltakere(deltakere: List<ArrangorflatePersonalia>): DataElement? = when (deltakere.size) {
    0 -> null

    1 -> deltakere.single().let { deltaker ->
        DataElement.Personalia(navn = deltaker.navn.orEmpty(), norskIdent = deltaker.norskIdent?.value, gradering = null)
    }

    else -> DataElement.text("${deltakere.size} deltakere")
}

private fun ArrangorflateUtbetalingStatus.toDataElement(): DataElement.Status = when (this) {
    ArrangorflateUtbetalingStatus.KLAR_FOR_GODKJENNING -> DataElement.Status("Klar for innsending", DataElement.Status.Variant.ALT_1)
    ArrangorflateUtbetalingStatus.BEHANDLES_AV_NAV -> DataElement.Status("Behandles av Nav", DataElement.Status.Variant.WARNING)
    ArrangorflateUtbetalingStatus.UTBETALT -> DataElement.Status("Utbetalt", DataElement.Status.Variant.SUCCESS)
    ArrangorflateUtbetalingStatus.BLOKKERT_FOR_INNSENDING -> DataElement.Status("Blokkert for innsending", DataElement.Status.Variant.WARNING)
    ArrangorflateUtbetalingStatus.OVERFORT_TIL_UTBETALING -> DataElement.Status("Overført til utbetaling", DataElement.Status.Variant.SUCCESS)
    ArrangorflateUtbetalingStatus.DELVIS_UTBETALT -> DataElement.Status("Delvis utbetalt", DataElement.Status.Variant.SUCCESS)
    ArrangorflateUtbetalingStatus.AVBRUTT_AV_NAV -> DataElement.Status("Avbrutt av Nav", DataElement.Status.Variant.NEUTRAL)
    ArrangorflateUtbetalingStatus.AVBRUTT_AV_ARRANGOR -> DataElement.Status("Avbrutt av arrangør", DataElement.Status.Variant.NEUTRAL)
}

private fun UtbetalingLinjeStatus.toArrangorDataElement(): DataElement.Status = when (this) {
    UtbetalingLinjeStatus.OVERFORT_TIL_UTBETALING -> DataElement.Status("Overført til utbetaling", DataElement.Status.Variant.SUCCESS)

    UtbetalingLinjeStatus.UTBETALT -> DataElement.Status("Utbetalt", DataElement.Status.Variant.SUCCESS)

    UtbetalingLinjeStatus.TIL_GODKJENNING,
    UtbetalingLinjeStatus.GODKJENT,
    UtbetalingLinjeStatus.RETURNERT,
    -> DataElement.Status("Behandles av Nav", DataElement.Status.Variant.INFO)

    UtbetalingLinjeStatus.AVBRUTT -> DataElement.Status("Avbrutt", DataElement.Status.Variant.ERROR)
}
