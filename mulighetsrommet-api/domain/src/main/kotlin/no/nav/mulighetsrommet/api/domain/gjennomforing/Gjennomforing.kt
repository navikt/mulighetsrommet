package no.nav.mulighetsrommet.api.domain.gjennomforing

import kotlinx.serialization.Serializable
import no.nav.mulighetsrommet.api.domain.navenhet.Kontorstruktur
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategoriseringDetaljer
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.Faneinnhold
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.NavIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.model.Tiltaksnummer
import no.nav.mulighetsrommet.serializers.InstantSerializer
import no.nav.mulighetsrommet.serializers.LocalDateSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Serializable
sealed class Gjennomforing {
    abstract val id: UUID
    abstract val lopenummer: Tiltaksnummer
    abstract val tiltakstype: Tiltakstype
    abstract val artskontokode: Artskontokode?
    abstract val arrangor: ArrangorUnderenhet
    abstract val arena: ArenaData?
    abstract val navn: String
    abstract val startDato: LocalDate?
    abstract val sluttDato: LocalDate?
    abstract val deltidsprosent: Double?
    abstract val antallPlasser: Int
    abstract val opprettetTidspunkt: Instant
    abstract val oppdatertTidspunkt: Instant
    abstract val oppstart: GjennomforingOppstartstype
    abstract val pameldingType: GjennomforingPameldingType

    @Serializable
    data class Tiltakstype(
        @Serializable(with = UUIDSerializer::class)
        val id: UUID,
        val navn: String,
        val tiltakskode: Tiltakskode,
    )

    @Serializable
    data class ArrangorUnderenhet(
        @Serializable(with = UUIDSerializer::class)
        val id: UUID,
        val organisasjonsnummer: Organisasjonsnummer,
        val navn: String,
        val slettet: Boolean,
    )

    @Serializable
    data class ArenaData(
        val tiltaksnummer: Tiltaksnummer,
        val ansvarligNavEnhet: String,
    )
}

@Serializable
sealed class GjennomforingTiltaksadministrasjon : Gjennomforing() {
    abstract val prismodell: Prismodell
    abstract val ansvarligEnhet: AnsvarligEnhet
}

@Serializable
data class GjennomforingAvtaleDetaljer(
    val publisert: Boolean,
    val beskrivelse: String?,
    val faneinnhold: Faneinnhold?,
    val kontorstruktur: List<Kontorstruktur>,
    val kontaktpersoner: List<GjennomforingKontaktperson>,
    val oppmoteSted: String?,
    val estimertVentetid: EstimertVentetid?,
    val administratorer: List<Administrator>,
    val opplaringKategorisering: OpplaringKategoriseringDetaljer?,
    @Serializable(with = LocalDateSerializer::class)
    val tilgjengeligForArrangorDato: LocalDate?,
    val arrangorKontaktpersoner: List<ArrangorKontaktperson>,
) {
    @Serializable
    data class Administrator(
        val navIdent: NavIdent,
        val navn: String,
    )

    @Serializable
    data class GjennomforingKontaktperson(
        val navIdent: NavIdent,
        val navn: String,
        val epost: String,
        val mobilnummer: String? = null,
        val hovedenhet: NavEnhetNummer,
        val beskrivelse: String?,
    )

    @Serializable
    data class EstimertVentetid(
        val verdi: Int,
        val enhet: String,
    )

    @Serializable
    data class ArrangorKontaktperson(
        @Serializable(with = UUIDSerializer::class)
        val id: UUID,
        val navn: String,
        val beskrivelse: String?,
        val telefon: String?,
        val epost: String,
    )
}

@Serializable
data class GjennomforingAvtale(
    @Serializable(with = UUIDSerializer::class)
    override val id: UUID,
    override val tiltakstype: Tiltakstype,
    override val artskontokode: Artskontokode?,
    override val lopenummer: Tiltaksnummer,
    override val arrangor: ArrangorUnderenhet,
    override val arena: ArenaData?,
    override val navn: String,
    val status: GjennomforingAvtaleStatus,
    @Serializable(with = LocalDateSerializer::class)
    override val startDato: LocalDate,
    @Serializable(with = LocalDateSerializer::class)
    override val sluttDato: LocalDate?,
    override val deltidsprosent: Double?,
    override val antallPlasser: Int,
    @Serializable(with = InstantSerializer::class)
    override val opprettetTidspunkt: Instant,
    @Serializable(with = InstantSerializer::class)
    override val oppdatertTidspunkt: Instant,
    override val prismodell: Prismodell,
    override val oppstart: GjennomforingOppstartstype,
    override val pameldingType: GjennomforingPameldingType,
    @Serializable(with = UUIDSerializer::class)
    val avtaleId: UUID,
    override val ansvarligEnhet: AnsvarligEnhet,
    val kontorstruktur: List<Kontorstruktur>,
    val apentForPamelding: Boolean,
    val stengt: List<StengtPeriode>,
) : GjennomforingTiltaksadministrasjon() {
    init {
        check(oppstart != GjennomforingOppstartstype.ENKELTPLASS) {
            "oppstart kan ikke være satt til ${GjennomforingOppstartstype.ENKELTPLASS} for avtaler"
        }
    }

    @Serializable
    data class StengtPeriode(
        val id: Int,
        @Serializable(with = LocalDateSerializer::class)
        val start: LocalDate,
        @Serializable(with = LocalDateSerializer::class)
        val slutt: LocalDate,
        val beskrivelse: String,
    )
}

@Serializable
data class GjennomforingEnkeltplass(
    @Serializable(with = UUIDSerializer::class)
    override val id: UUID,
    override val lopenummer: Tiltaksnummer,
    override val tiltakstype: Tiltakstype,
    override val artskontokode: Artskontokode?,
    override val arrangor: ArrangorUnderenhet,
    override val arena: ArenaData?,
    override val navn: String,
    val status: GjennomforingEnkeltplassStatus,
    @Serializable(with = LocalDateSerializer::class)
    override val startDato: LocalDate?,
    @Serializable(with = LocalDateSerializer::class)
    override val sluttDato: LocalDate?,
    override val deltidsprosent: Double?,
    override val antallPlasser: Int,
    @Serializable(with = InstantSerializer::class)
    override val opprettetTidspunkt: Instant,
    @Serializable(with = InstantSerializer::class)
    override val oppdatertTidspunkt: Instant,
    override val prismodell: Prismodell,
    override val oppstart: GjennomforingOppstartstype,
    override val pameldingType: GjennomforingPameldingType,
    override val ansvarligEnhet: AnsvarligEnhet,
) : GjennomforingTiltaksadministrasjon() {

    init {
        check(oppstart == GjennomforingOppstartstype.ENKELTPLASS) {
            "oppstart må være satt til ${GjennomforingOppstartstype.ENKELTPLASS} for enkeltplasser"
        }
    }
}

@Serializable
data class AnsvarligEnhet(
    val enhetsnummer: NavEnhetNummer,
    val navn: String,
)

@Serializable
data class GjennomforingArena(
    @Serializable(with = UUIDSerializer::class)
    override val id: UUID,
    override val lopenummer: Tiltaksnummer,
    override val tiltakstype: Tiltakstype,
    override val artskontokode: Artskontokode?,
    override val arrangor: ArrangorUnderenhet,
    override val arena: ArenaData,
    override val navn: String,
    val status: GjennomforingAvtaleStatus,
    @Serializable(with = LocalDateSerializer::class)
    override val startDato: LocalDate?,
    @Serializable(with = LocalDateSerializer::class)
    override val sluttDato: LocalDate?,
    override val deltidsprosent: Double?,
    override val antallPlasser: Int,
    @Serializable(with = InstantSerializer::class)
    override val opprettetTidspunkt: Instant,
    @Serializable(with = InstantSerializer::class)
    override val oppdatertTidspunkt: Instant,
    override val oppstart: GjennomforingOppstartstype,
    override val pameldingType: GjennomforingPameldingType,
    val ansvarligEnhet: NavEnhetNummer? = null,
) : Gjennomforing() {
    fun oppdaterFraDeltakelse(deltakelse: Deltakelse): GjennomforingArena {
        val gyldig = deltakelse.gyldigEllerNull()
        return copy(
            status = statusEtterDeltakerendring(deltakelse.status),
            startDato = gyldig?.startDato,
            sluttDato = gyldig?.sluttDato,
            deltidsprosent = gyldig?.deltakelsesprosent,
        )
    }

    fun oppdaterArenadata(arenadata: ArenaData): GjennomforingArena = copy(arena = arenadata)

    private fun statusEtterDeltakerendring(deltakerstatus: DeltakerStatusType): GjennomforingAvtaleStatus {
        val sluttstatus = status.takeUnless { it == GjennomforingAvtaleStatus.Gjennomfores }
        return when (deltakerstatus) {
            DeltakerStatusType.UTKAST_TIL_PAMELDING,
            DeltakerStatusType.SOKT_INN,
            DeltakerStatusType.VENTER_PA_OPPSTART,
            DeltakerStatusType.DELTAR,
            -> GjennomforingAvtaleStatus.Gjennomfores

            DeltakerStatusType.FULLFORT -> sluttstatus ?: GjennomforingAvtaleStatus.Avsluttet

            DeltakerStatusType.IKKE_AKTUELL,
            DeltakerStatusType.AVBRUTT_UTKAST,
            DeltakerStatusType.FEILREGISTRERT,
            -> sluttstatus ?: GjennomforingAvtaleStatus.Avlyst(emptyList(), null)

            DeltakerStatusType.AVBRUTT -> sluttstatus ?: GjennomforingAvtaleStatus.Avbrutt(emptyList(), null)

            DeltakerStatusType.KLADD,
            DeltakerStatusType.PABEGYNT_REGISTRERING,
            DeltakerStatusType.VURDERES,
            DeltakerStatusType.VENTELISTE,
            DeltakerStatusType.HAR_SLUTTET,
            -> error("Forventet ikke deltaker med status $deltakerstatus for enkeltplasser")
        }
    }
}
