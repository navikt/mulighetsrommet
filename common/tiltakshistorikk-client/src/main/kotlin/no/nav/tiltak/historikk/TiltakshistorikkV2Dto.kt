@file:UseSerializers(
    UUIDSerializer::class,
    InstantSerializer::class,
    LocalDateSerializer::class,
    LocalDateTimeSerializer::class,
)

package no.nav.tiltak.historikk

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import no.nav.mulighetsrommet.model.ArenaDeltakerStatus
import no.nav.mulighetsrommet.model.DeltakerStatusAarsakType
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.serializers.InstantSerializer
import no.nav.mulighetsrommet.serializers.LocalDateSerializer
import no.nav.mulighetsrommet.serializers.LocalDateTimeSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@Serializable
sealed class TiltakshistorikkV2Dto {
    /**
     * Id på deltakelse fra kildesystemet.
     *
     * MERK: Hvis kildesystemet er Arena så vil dette være en id som kun er kjent i `tiltakshistorikk`,
     * id fra Arena er tilgjengelig i feltet [TiltakshistorikkV2Dto.ArenaDeltakelse.arenaId].
     */
    abstract val id: UUID

    /**
     * Fødselsnummer til bruker.
     */
    abstract val norskIdent: NorskIdent

    /**
     * Hvilket kildesystem deltakelsen kommer fra.
     */
    abstract val opphav: Opphav

    /**
     * Startdato i tiltaket.
     */
    abstract val startDato: LocalDate?

    /**
     * Sluttdato i tiltaket.
     */
    abstract val sluttDato: LocalDate?

    /**
     * Tidspunkt for når deltakelsen ble opprettet i kildesystemet.
     */
    abstract val opprettetTidspunkt: Instant

    /**
     * Tidspunkt for siste endring av deltakelsen i kildesystemet.
     */
    abstract val oppdatertTidspunkt: Instant

    /**
     * Beskrivende tittel/leslig navn for tiltaksdeltakelsen.
     *
     * Dette vises bl.a. til veileder i Modia og til bruker i aktivitetsplanen (for noen tiltak), og vil typisk være på
     * formatet "<tiltakstype> hos <arrangør>", f.eks. "Oppfølging hos Arrangør AS".
     *
     * Selve innholdet/oppbygning av tittelen kan variere mellom de forskjellige tiltakstypene og det kan komme
     * endringer i logikken på hvordan dette utledes.
     */
    abstract val tittel: String

    enum class Opphav {
        ARENA,
        TEAM_KOMET,
        TEAM_TILTAK,
        EKSPERTBISTAND,
    }

    @Serializable
    data class Virksomhet(
        val organisasjonsnummer: Organisasjonsnummer,
        /**
         * Navn på virksomhet vil stort sett være tilgjenglig, men i noen sjeldne tilfeller så kan det være
         * at dette er ukjent (typisk for eldre tiltaksdeltakelser).
         */
        val navn: String?,
    )

    @Serializable
    data class Arrangor(
        /**
         * Hovedenhet/Juridisk enhet hos arrangør (fra brreg)
         */
        val hovedenhet: Virksomhet?,

        /**
         * Underenhet hos arrangør (fra brreg) som tiltaksgjennomføringen er registrert på.
         *
         * MERK: Dette kan også være en "utenlandsk arrangør" fra Arena. En slik arrangør er
         * representert med et fiktivt organisasjonsnummer som begynner på "1" (i stedet for "8" eller "9").
         */
        val underenhet: Virksomhet,
    )

    @Serializable
    data class Gjennomforing(
        val id: UUID,
        /**
         * Navn på tiltaksgjennomføringen, enten fra Tiltaksadministrasjon eller fra Arena.
         *
         * MERK: Dette feltet inneholder fritekst og for eldre tiltaksdeltakelser fra Arena så kan det være persondata
         * i dette feltet. Vurder om dette trengs eller om f.eks. [TiltakshistorikkV2Dto.tittel] er mer egnet til
         * formålet (som f.eks. til visning i frontend).
         */
        val navn: String?,

        /**
         * Deltidsprosent kan være definert på gjennomføringen og vil i så fall gjelde for alle deltakelser
         * på tiltaket (med mindre en annen deltidsprosent er definert på deltakelsen).
         */
        val deltidsprosent: Float?,
    )

    @Serializable
    @SerialName("ArenaDeltakelse")
    data class ArenaDeltakelse(
        override val norskIdent: NorskIdent,
        override val startDato: LocalDate?,
        override val sluttDato: LocalDate?,
        override val opprettetTidspunkt: Instant,
        override val oppdatertTidspunkt: Instant,
        override val id: UUID,
        override val tittel: String,
        val arenaId: Int,
        val status: ArenaDeltakerStatus,
        val tiltakstype: Tiltakstype,
        val gjennomforing: Gjennomforing,
        val arrangor: Arrangor,
        val deltidsprosent: Float?,
        val dagerPerUke: Float?,
    ) : TiltakshistorikkV2Dto() {
        override val opphav = Opphav.ARENA

        @Serializable
        data class Tiltakstype(
            val tiltakskode: String,
            val navn: String,
        )
    }

    @Serializable
    @SerialName("TeamKometDeltakelse")
    data class TeamKometDeltakelse(
        override val norskIdent: NorskIdent,
        override val startDato: LocalDate?,
        override val sluttDato: LocalDate?,
        override val opprettetTidspunkt: Instant,
        override val oppdatertTidspunkt: Instant,
        override val id: UUID,
        override val tittel: String,
        val status: Status,
        val tiltakstype: Tiltakstype,
        val gjennomforing: Gjennomforing,
        val arrangor: Arrangor,
        /**
         * Gjeldende deltakelsesprosent.
         */
        val deltidsprosent: Float?,
        /**
         * Gjeldende antall dager per uke.
         */
        val dagerPerUke: Float?,
        /**
         * Alle registrerte deltakelsesmengder, inkludert mengder med `gyldigFraDato` frem i tid.
         */
        val deltakelsesmengder: List<Deltakelsesmengde>,
    ) : TiltakshistorikkV2Dto() {
        override val opphav = Opphav.TEAM_KOMET

        @Serializable
        data class Deltakelsesmengde(
            val deltakelsesprosent: Float?,
            val dagerPerUke: Float?,
            val gyldigFraDato: LocalDate,
        )

        @Serializable
        data class Tiltakstype(
            val tiltakskode: Tiltakskode,
            val navn: String,
        )

        enum class Tiltakskode {
            ARBEIDSRETTET_REHABILITERING,
            AVKLARING,
            DIGITALT_OPPFOLGINGSTILTAK,
            JOBBKLUBB,
            OPPFOLGING,
            ARBEIDSFORBEREDENDE_TRENING,
            VARIG_TILRETTELAGT_ARBEID_SKJERMET,
            TILRETTELAGT_ARBEID_ORDINAER,
            ARBEIDSMARKEDSOPPLAERING,
            ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
            ENKELTPLASS_FAG_OG_YRKESOPPLAERING,
            FAG_OG_YRKESOPPLAERING,
            GRUPPE_ARBEIDSMARKEDSOPPLAERING,
            GRUPPE_FAG_OG_YRKESOPPLAERING,
            HOYERE_UTDANNING,
            HOYERE_YRKESFAGLIG_UTDANNING,
            NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
            STUDIESPESIALISERING,
        }

        @Serializable
        data class Status(
            val type: DeltakerStatusType,
            val aarsak: DeltakerStatusAarsakType?,
            val opprettetTidspunkt: LocalDateTime,
        )
    }

    @Serializable
    @SerialName("TeamTiltakAvtale")
    data class TeamTiltakAvtale(
        override val norskIdent: NorskIdent,
        override val startDato: LocalDate?,
        override val sluttDato: LocalDate?,
        override val opprettetTidspunkt: Instant,
        override val oppdatertTidspunkt: Instant,
        override val id: UUID,
        override val tittel: String,
        val tiltakstype: Tiltakstype,
        val status: Status,
        val stillingsprosent: Float?,
        val dagerPerUke: Float?,
        val arbeidsgiver: Virksomhet,
    ) : TiltakshistorikkV2Dto() {
        override val opphav = Opphav.TEAM_TILTAK

        @Serializable
        data class Tiltakstype(
            val tiltakskode: Tiltakskode,
            val navn: String,
        )

        enum class Tiltakskode {
            ARBEIDSTRENING,
            MIDLERTIDIG_LONNSTILSKUDD,
            VARIG_LONNSTILSKUDD,
            MENTOR,
            INKLUDERINGSTILSKUDD,
            SOMMERJOBB,
            VTAO,
            FIREARIG_LONNSTILSKUDD,
        }

        enum class Status {
            /**
             * Avtalen er påbegynt, men kan fortsatt mangle noe data som er påkrevd for at den skal kunne gjennomføres.
             * Kan anses som en "kladd".
             */
            PAABEGYNT,

            /**
             * Bl.a. når man mangler godkjenning av "controller", men kan muligens også være andre godkjenninger som kreves.
             */
            MANGLER_GODKJENNING,

            /**
             * Avtalen kan anses som klar, men startdato er i fremtiden.
             */
            KLAR_FOR_OPPSTART,

            /**
             * Avtalen gjennomføres. Bruker deltar på tiltaket.
             */
            GJENNOMFORES,

            /**
             * Avtalen har blitt avsluttet. Bruker har deltatt på tiltaket.
             */
            AVSLUTTET,

            /**
             * Avtalen ble avbrutt.
             */
            AVBRUTT,

            /**
             * Avtalen ble aldri noe av.
             */
            ANNULLERT,
        }
    }

    @Serializable
    @SerialName("EkspertbistandDeltakelse")
    data class EkspertbistandDeltakelse(
        override val norskIdent: NorskIdent,
        override val startDato: LocalDate,
        override val sluttDato: LocalDate,
        override val opprettetTidspunkt: Instant,
        override val oppdatertTidspunkt: Instant,
        override val id: UUID,
        override val tittel: String,
        val tiltakstype: Tiltakstype,
        val status: Status,
        val arbeidsgiver: Virksomhet,
    ) : TiltakshistorikkV2Dto() {
        override val opphav = Opphav.EKSPERTBISTAND

        @Serializable
        data class Tiltakstype(
            val tiltakskode: Tiltakskode,
            val navn: String,
        )

        enum class Tiltakskode {
            EKSPERTBISTAND,
        }

        enum class Status {
            /**
             * Vedtaket er fattet, men startdato er i fremtiden.
             */
            KLAR_FOR_OPPSTART,

            /**
             * Tiltaksperioden har startet og er ikke avsluttet.
             */
            GJENNOMFORES,

            /**
             * Tiltaksperioden er over, eller sluttrapporten er bekreftet.
             */
            AVSLUTTET,

            /**
             * Deltakelsen ble avbrutt.
             */
            AVBRUTT,

            /**
             * Deltakelsen ble aldri noe av.
             */
            ANNULLERT,
        }
    }
}

@Serializable
data class TiltakshistorikkV2Request(
    val identer: List<NorskIdent>,
)

@Serializable
data class TiltakshistorikkV2Response(
    val historikk: List<TiltakshistorikkV2Dto>,
)
