@file:UseSerializers(UUIDSerializer::class, LocalDateSerializer::class)

package no.nav.mulighetsrommet.api.domain.gjennomforing

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassHendelse.DeltakelseOppdatert.Endring
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassHendelse.Rolle.OKONOMI
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassHendelse.Rolle.PRISENDRING
import no.nav.mulighetsrommet.api.domain.gjennomforing.Gjennomforing.ArenaData
import no.nav.mulighetsrommet.api.domain.opplaring.Kurstype
import no.nav.mulighetsrommet.api.domain.opplaring.OpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.tiltak.Prismodell
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollBehandling
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollBeslutning
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollError
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollStatus
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.model.Agent
import no.nav.mulighetsrommet.model.DeltakerStatusType
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.NavEnhetNummer
import no.nav.mulighetsrommet.model.Tiltaksadministrasjon
import no.nav.mulighetsrommet.model.Tiltakskode
import no.nav.mulighetsrommet.serializers.LocalDateSerializer
import no.nav.mulighetsrommet.serializers.UUIDSerializer
import java.time.LocalDate
import java.util.UUID

@Serializable
data class Enkeltplass(
    val gjennomforing: Gjennomforing,
    val prismodell: Prismodell,
    val okonomi: Totrinnskontroll?,
    val prisendring: Prisendring? = null,
    val historikk: Set<Totrinnskontroll> = emptySet(),
    val opplaring: OpplaringKategorisering? = null,
) {
    init {
        val kontroller = totrinnskontroller()
        require(kontroller.all { it.entityId == gjennomforing.id })
        require(kontroller.distinctBy { it.id }.size == kontroller.size)
        prisendring?.let {
            require(okonomi?.status == TotrinnskontrollStatus.GODKJENT)
            require(it.totrinnskontroll.kanBesluttes())
            require(it.totrinnskontroll.type == TotrinnskontrollType.ENKELTPLASS_PRISENDRING)
            require(it.prismodell.id != prismodell.id)
        }
    }

    fun sendOkonomiTilGodkjenning(
        behandling: TotrinnskontrollBehandling,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        // Samme innsending kan bli behandlet flere ganger
        if (totrinnskontroller().any { it.id == behandling.id }) {
            return@either EnkeltplassEndring(this@Enkeltplass, emptyList())
        }
        ensure(okonomi == null) {
            EnkeltplassError.OkonomiAlleredeSendtTilGodkjenning
        }

        val tilGodkjenning = Totrinnskontroll.opprett(gjennomforing.id, TotrinnskontrollType.ENKELTPLASS_OKONOMI, behandling)
        EnkeltplassEndring(
            enkeltplass = copy(okonomi = tilGodkjenning),
            hendelser = listOf(
                EnkeltplassHendelse.SendtTilGodkjenning(OKONOMI, tilGodkjenning, prismodell),
            ),
        )
    }

    fun endrePrisinformasjon(
        prismodell: Prismodell,
        behandling: TotrinnskontrollBehandling,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        // Samme endring kan bli behandlet flere ganger
        if (totrinnskontroller().any { it.id == behandling.id }) {
            return@either EnkeltplassEndring(this@Enkeltplass, emptyList())
        }

        val gjeldende = ensureNotNull(okonomi) {
            EnkeltplassError.OkonomiIkkeSendtTilGodkjenning
        }
        when (gjeldende.status) {
            TotrinnskontrollStatus.TIL_BEHANDLING,
            TotrinnskontrollStatus.SATT_PA_VENT,
            TotrinnskontrollStatus.RETURNERT,
            -> endreOkonomi(gjeldende, prismodell, behandling)

            TotrinnskontrollStatus.GODKJENT,
            -> sendPrisendringTilGodkjenning(prismodell, behandling)
        }.bind()
    }

    fun tilbakekall(
        totrinnskontrollId: UUID,
        behandletAv: Agent,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        when {
            okonomi != null && okonomi.id == totrinnskontrollId -> {
                val tilbakekalt = trekkTilbake(okonomi, behandletAv).bind()
                EnkeltplassEndring(
                    enkeltplass = copy(okonomi = tilbakekalt),
                    hendelser = listOf(EnkeltplassHendelse.Tilbakekalt(OKONOMI, tilbakekalt, prismodell)),
                )
            }

            prisendring != null && prisendring.totrinnskontroll.id == totrinnskontrollId -> {
                val tilbakekalt = trekkTilbake(prisendring.totrinnskontroll, behandletAv).bind()
                EnkeltplassEndring(
                    enkeltplass = copy(prisendring = null, historikk = historikk + tilbakekalt),
                    hendelser = listOf(
                        EnkeltplassHendelse.Tilbakekalt(PRISENDRING, tilbakekalt, prisendring.prismodell),
                    ),
                )
            }

            else -> {
                historikk.find { it.id == totrinnskontrollId }?.let { avsluttet ->
                    raise(EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.AlleredeBesluttet(avsluttet.status)))
                }
                EnkeltplassEndring(this@Enkeltplass, emptyList())
            }
        }
    }

    fun godkjennOkonomi(
        beslutning: TotrinnskontrollBeslutning,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val kontroll = kontrollTilBeslutning(beslutning.id).bind()

        val godkjent = kontroll.godkjenn(beslutning.besluttetAv)
            .mapLeft(EnkeltplassError::Totrinnskontroll)
            .bind()
        when (prisendring) {
            null -> EnkeltplassEndring(
                enkeltplass = copy(okonomi = godkjent),
                hendelser = listOf(EnkeltplassHendelse.Godkjent(OKONOMI, godkjent, prismodell)),
            )

            else -> EnkeltplassEndring(
                enkeltplass = copy(
                    prismodell = prisendring.prismodell,
                    okonomi = godkjent,
                    prisendring = null,
                    historikk = historikk + setOfNotNull(okonomi),
                ),
                hendelser = listOf(EnkeltplassHendelse.Godkjent(PRISENDRING, godkjent, prisendring.prismodell)),
            )
        }
    }

    fun settOkonomiPaVent(
        beslutning: TotrinnskontrollBeslutning,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val kontroll = kontrollTilBeslutning(beslutning.id).bind()

        val paVent = kontroll.settPaVent(beslutning.besluttetAv, beslutning.begrunnelse)
            .mapLeft(EnkeltplassError::Totrinnskontroll)
            .bind()
        when (prisendring) {
            null -> EnkeltplassEndring(
                enkeltplass = copy(okonomi = paVent),
                hendelser = listOf(EnkeltplassHendelse.SattPaVent(OKONOMI, paVent, prismodell)),
            )

            else -> EnkeltplassEndring(
                enkeltplass = copy(prisendring = prisendring.copy(totrinnskontroll = paVent)),
                hendelser = listOf(EnkeltplassHendelse.SattPaVent(PRISENDRING, paVent, prisendring.prismodell)),
            )
        }
    }

    fun opprettGodkjentOkonomi(
        behandling: TotrinnskontrollBehandling,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        ensure(okonomi == null) {
            EnkeltplassError.OkonomiAlleredeSendtTilGodkjenning
        }

        val godkjent = Totrinnskontroll
            .opprett(gjennomforing.id, TotrinnskontrollType.ENKELTPLASS_OKONOMI, behandling)
            .godkjenn(Tiltaksadministrasjon)
            .mapLeft(EnkeltplassError::Totrinnskontroll)
            .bind()
        EnkeltplassEndring(
            enkeltplass = copy(okonomi = godkjent),
            hendelser = listOf(EnkeltplassHendelse.OkonomiOpprettet(godkjent, prismodell)),
        )
    }

    fun oppdaterFraDeltakelse(
        deltakelse: Deltakelse,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val oppdatert = gjennomforing.medDeltakelse(deltakelse)
        val endringer = setOfNotNull(
            Endring.PERIODE.takeIf {
                oppdatert.startDato != gjennomforing.startDato || oppdatert.sluttDato != gjennomforing.sluttDato
            },
            Endring.STATUS.takeIf { oppdatert.status != gjennomforing.status },
            Endring.DELTIDSPROSENT.takeIf { oppdatert.deltidsprosent != gjennomforing.deltidsprosent },
        )
        if (endringer.isEmpty()) {
            return@either EnkeltplassEndring(this@Enkeltplass, emptyList())
        }

        val (enkeltplass, hendelser) = copy(gjennomforing = oppdatert).avbrytGodkjenning().bind()
        EnkeltplassEndring(
            enkeltplass = enkeltplass,
            hendelser = listOf(EnkeltplassHendelse.DeltakelseOppdatert(endringer)) + hendelser,
        )
    }

    fun settArenaData(arena: ArenaData): EnkeltplassEndring {
        if (arena == gjennomforing.arena) {
            return EnkeltplassEndring(this, emptyList())
        }
        return EnkeltplassEndring(
            enkeltplass = copy(gjennomforing = gjennomforing.copy(arena = arena)),
            hendelser = listOf(EnkeltplassHendelse.ArenaDataOppdatert),
        )
    }

    fun endreInnhold(opplaring: OpplaringKategorisering): EnkeltplassEndring {
        val kategorisert = kategoriser(gjennomforing.tiltakskode, opplaring)
        if (kategorisert == this.opplaring) {
            return EnkeltplassEndring(this, emptyList())
        }
        return EnkeltplassEndring(
            enkeltplass = copy(opplaring = kategorisert),
            hendelser = listOf(EnkeltplassHendelse.InnholdEndret),
        )
    }

    fun totrinnskontroller(): List<Totrinnskontroll> {
        return listOfNotNull(okonomi, prisendring?.totrinnskontroll) + historikk
    }

    private fun avbrytGodkjenning(): Either<EnkeltplassError, EnkeltplassEndring> = either {
        if (!gjennomforing.status.avbryterGodkjenning()) {
            return@either EnkeltplassEndring(this@Enkeltplass, emptyList())
        }

        when {
            prisendring != null -> {
                val returnert = prisendring.totrinnskontroll.returner(Tiltaksadministrasjon)
                    .mapLeft(EnkeltplassError::Totrinnskontroll)
                    .bind()
                EnkeltplassEndring(
                    enkeltplass = copy(prisendring = null, historikk = historikk + returnert),
                    hendelser = listOf(EnkeltplassHendelse.Returnert(PRISENDRING, returnert, prisendring.prismodell)),
                )
            }

            okonomi != null && okonomi.kanBesluttes() -> {
                val returnert = okonomi.returner(Tiltaksadministrasjon)
                    .mapLeft(EnkeltplassError::Totrinnskontroll)
                    .bind()
                EnkeltplassEndring(
                    enkeltplass = copy(okonomi = returnert),
                    hendelser = listOf(EnkeltplassHendelse.Returnert(OKONOMI, returnert, prismodell)),
                )
            }

            else -> EnkeltplassEndring(this@Enkeltplass, emptyList())
        }
    }

    private fun endreOkonomi(
        gjeldende: Totrinnskontroll,
        prismodell: Prismodell,
        behandling: TotrinnskontrollBehandling,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val returnert = gjeldende.takeIf { it.kanBesluttes() }?.let { ventende ->
            ventende.returner(behandling.behandletAv).mapLeft(EnkeltplassError::Totrinnskontroll).bind()
        }
        val tilGodkjenning = Totrinnskontroll.opprett(gjennomforing.id, TotrinnskontrollType.ENKELTPLASS_OKONOMI, behandling)
        EnkeltplassEndring(
            enkeltplass = copy(
                prismodell = prismodell,
                okonomi = tilGodkjenning,
                historikk = historikk + (returnert ?: gjeldende),
            ),
            hendelser = listOfNotNull(
                returnert?.let { EnkeltplassHendelse.Returnert(OKONOMI, it, this@Enkeltplass.prismodell) },
                EnkeltplassHendelse.OkonomiEndret(tilGodkjenning, prismodell),
            ),
        )
    }

    private fun sendPrisendringTilGodkjenning(
        prismodell: Prismodell,
        behandling: TotrinnskontrollBehandling,
    ): Either<EnkeltplassError, EnkeltplassEndring> = either {
        val tilGodkjenning = Totrinnskontroll.opprett(gjennomforing.id, TotrinnskontrollType.ENKELTPLASS_PRISENDRING, behandling)
        if (prismodell.type != this@Enkeltplass.prismodell.type) {
            val avvist = tilGodkjenning
                .returner(Tiltaksadministrasjon, "Kan ikke endre prismodelltype etter at økonomien er godkjent")
                .mapLeft(EnkeltplassError::Totrinnskontroll)
                .bind()
            return@either EnkeltplassEndring(
                enkeltplass = copy(historikk = historikk + avvist),
                hendelser = listOf(EnkeltplassHendelse.Returnert(PRISENDRING, avvist, prismodell)),
            )
        }

        val returnert = prisendring?.let { ventende ->
            ventende.totrinnskontroll.returner(behandling.behandletAv).mapLeft(EnkeltplassError::Totrinnskontroll).bind()
        }
        EnkeltplassEndring(
            enkeltplass = copy(
                prisendring = Prisendring(prismodell, tilGodkjenning),
                historikk = historikk + setOfNotNull(returnert),
            ),
            hendelser = listOfNotNull(
                returnert?.let { EnkeltplassHendelse.Returnert(PRISENDRING, it, prisendring.prismodell) },
                EnkeltplassHendelse.SendtTilGodkjenning(PRISENDRING, tilGodkjenning, prismodell),
            ),
        )
    }

    private fun trekkTilbake(
        kontroll: Totrinnskontroll,
        behandletAv: Agent,
    ): Either<EnkeltplassError, Totrinnskontroll> = either {
        ensure(kontroll.kanBesluttes()) {
            EnkeltplassError.Totrinnskontroll(TotrinnskontrollError.AlleredeBesluttet(kontroll.status))
        }
        kontroll.returner(behandletAv).mapLeft(EnkeltplassError::Totrinnskontroll).bind()
    }

    private fun kontrollTilBeslutning(
        forventetTotrinnskontrollId: UUID,
    ): Either<EnkeltplassError, Totrinnskontroll> = either {
        val kontroll = ensureNotNull(prisendring?.totrinnskontroll ?: okonomi) {
            EnkeltplassError.OkonomiIkkeSendtTilGodkjenning
        }
        ensure(totrinnskontroller().none { it.id == forventetTotrinnskontrollId && it.status == TotrinnskontrollStatus.RETURNERT }) {
            EnkeltplassError.ForslagTrukketTilbake
        }
        ensure(kontroll.id == forventetTotrinnskontrollId) {
            EnkeltplassError.GrunnlagEndret
        }
        kontroll
    }

    companion object {
        fun opprett(
            id: UUID,
            tiltakskode: Tiltakskode,
            navn: String,
            arrangorId: UUID,
            ansvarligEnhet: NavEnhetNummer,
            prismodell: Prismodell,
            opplaring: OpplaringKategorisering,
        ): EnkeltplassEndring {
            val gjennomforing = Gjennomforing(
                id = id,
                tiltakskode = tiltakskode,
                artskontokode = utledArtskontokode(tiltakskode, GjennomforingOppstartstype.ENKELTPLASS),
                arrangorId = arrangorId,
                ansvarligEnhet = ansvarligEnhet,
                navn = navn,
                status = GjennomforingEnkeltplassStatus.UtkastTilPamelding,
                startDato = null,
                sluttDato = null,
                arena = null,
                deltidsprosent = null,
                antallPlasser = 1,
            )
            return EnkeltplassEndring(
                enkeltplass = Enkeltplass(
                    gjennomforing = gjennomforing,
                    prismodell = prismodell,
                    okonomi = null,
                    opplaring = kategoriser(tiltakskode, opplaring),
                ),
                hendelser = listOf(EnkeltplassHendelse.Opprettet),
            )
        }

        fun kategoriser(tiltakskode: Tiltakskode, opplaring: OpplaringKategorisering): OpplaringKategorisering {
            val kurstype = when (tiltakskode) {
                Tiltakskode.STUDIESPESIALISERING,
                -> Kurstype.Kode.STUDIESPESIALISERING

                Tiltakskode.ENKELTPLASS_ARBEIDSMARKEDSOPPLAERING,
                Tiltakskode.ARBEIDSMARKEDSOPPLAERING,
                -> Kurstype.Kode.BRANSJE_OG_YRKESRETTET

                Tiltakskode.NORSKOPPLAERING_GRUNNLEGGENDE_FERDIGHETER_FOV,
                Tiltakskode.GRUPPE_ARBEIDSMARKEDSOPPLAERING,
                -> opplaring.kurstype

                else -> null
            }
            return opplaring.copy(kurstype = kurstype)
        }
    }

    @Serializable
    data class Gjennomforing(
        val id: UUID,
        val tiltakskode: Tiltakskode,
        val artskontokode: Artskontokode?,
        val arrangorId: UUID,
        val ansvarligEnhet: NavEnhetNummer,
        val navn: String,
        val status: GjennomforingEnkeltplassStatus,
        val startDato: LocalDate?,
        val sluttDato: LocalDate?,
        val arena: ArenaData?,
        // TODO: fjerne fra enkeltplass når gjennomføringer ikke lengre trengs å deles med Arena
        val deltidsprosent: Double?,
        val antallPlasser: Int,
    )

    @Serializable
    data class Prisendring(
        val prismodell: Prismodell,
        val totrinnskontroll: Totrinnskontroll,
    )

    data class Deltakelse(
        val status: DeltakerStatusType,
        val startDato: LocalDate?,
        val sluttDato: LocalDate?,
        val deltakelsesprosent: Double?,
    )
}

private fun Enkeltplass.Gjennomforing.medDeltakelse(deltakelse: Enkeltplass.Deltakelse): Enkeltplass.Gjennomforing {
    val status = GjennomforingEnkeltplassStatus.fromDeltakerStatusType(deltakelse.status)
    val gyldig = deltakelse.takeUnless { status == GjennomforingEnkeltplassStatus.Feilregistrert }
    return copy(
        status = status,
        startDato = gyldig?.startDato,
        sluttDato = gyldig?.sluttDato,
        deltidsprosent = gyldig?.deltakelsesprosent,
    )
}

private fun GjennomforingEnkeltplassStatus.avbryterGodkjenning(): Boolean = when (this) {
    GjennomforingEnkeltplassStatus.IkkeAktuell,
    GjennomforingEnkeltplassStatus.Feilregistrert,
    GjennomforingEnkeltplassStatus.AvbruttUtkast,
    -> true

    GjennomforingEnkeltplassStatus.UtkastTilPamelding,
    GjennomforingEnkeltplassStatus.SoktInn,
    GjennomforingEnkeltplassStatus.VenterPaOppstart,
    GjennomforingEnkeltplassStatus.Deltar,
    GjennomforingEnkeltplassStatus.Fullfort,
    GjennomforingEnkeltplassStatus.Avbrutt,
    -> false
}
