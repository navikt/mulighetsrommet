package no.nav.mulighetsrommet.api.persistence.gjennomforing

import kotliquery.Session
import no.nav.mulighetsrommet.api.domain.gjennomforing.Enkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassRepository
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.opplaring.toOpplaringKategorisering
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.persistence.opplaring.OpplaringKategoriseringQueries
import no.nav.mulighetsrommet.api.persistence.tiltak.PrismodellQueries
import no.nav.mulighetsrommet.api.persistence.totrinnskontroll.TotrinnskontrollQueries
import no.nav.mulighetsrommet.database.withTransaction
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.GjennomforingPameldingType
import java.util.UUID

class SqlEnkeltplassRepository(private val session: Session) : EnkeltplassRepository {
    private val gjennomforinger = GjennomforingQueries(session)
    private val prismodeller = PrismodellQueries(session)
    private val totrinnskontroll = TotrinnskontrollQueries(session)
    private val enkeltplassOkonomi = EnkeltplassOkonomiQueries(session)
    private val opplaring = OpplaringKategoriseringQueries(session)

    override fun save(enkeltplass: Enkeltplass): Unit = withTransaction(session) {
        val eksisterende = get(enkeltplass.gjennomforing.id)
        require(eksisterende?.okonomi == null || enkeltplass.okonomi != null) {
            "Totrinnskontroll for økonomi kan ikke fjernes fra en enkeltplass"
        }
        require(eksisterende?.opplaring == null || enkeltplass.opplaring != null) {
            "Opplæringskategorisering kan ikke fjernes fra en enkeltplass"
        }

        val eksisterendeKontroller = eksisterende?.totrinnskontroller().orEmpty().associateBy { it.id }
        val kontroller = enkeltplass.totrinnskontroller()
        require(kontroller.map { it.id }.containsAll(eksisterendeKontroller.keys)) {
            "Totrinnskontroller kan ikke fjernes fra en enkeltplass"
        }

        if (enkeltplass.prismodell != eksisterende?.prismodell) {
            prismodeller.upsert(enkeltplass.prismodell)
        }
        enkeltplass.prisendring?.prismodell
            ?.takeIf { it != eksisterende?.prisendring?.prismodell }
            ?.let(prismodeller::upsert)
        enkeltplass.toGjennomforingDbo()
            .takeIf { it != eksisterende?.toGjennomforingDbo() }
            ?.let(gjennomforinger::upsert)
        enkeltplass.opplaring
            ?.takeIf { it != eksisterende?.opplaring }
            ?.let { opplaring.upsert(enkeltplass.gjennomforing.id, it) }
        kontroller
            .filter { it != eksisterendeKontroller[it.id] }
            .forEach(totrinnskontroll::upsert)
        enkeltplass.toOkonomiDbo()
            ?.takeIf { it != eksisterende?.toOkonomiDbo() }
            ?.let(enkeltplassOkonomi::upsert)

        val tidligerePrismodeller = listOfNotNull(
            eksisterende?.prismodell?.id,
            eksisterende?.prisendring?.prismodell?.id,
        )
        val gjeldendePrismodeller = listOfNotNull(enkeltplass.prismodell.id, enkeltplass.prisendring?.prismodell?.id)
        (tidligerePrismodeller - gjeldendePrismodeller.toSet()).forEach(prismodeller::deletePrismodell)
    }

    override fun get(id: UUID): Enkeltplass? {
        val gjennomforing = gjennomforinger.getGjennomforing(id) ?: return null
        check(gjennomforing is GjennomforingEnkeltplass) {
            "Gjennomføring med id=$id er ikke en enkeltplass"
        }

        val referanse = enkeltplassOkonomi.get(id)
        val kontroller = totrinnskontroll.getAll(id)
            .filter { it.type in ENKELTPLASS_TYPER }
            .associateBy { it.id }
        val okonomi = referanse?.let { kontroller.getValue(it.totrinnskontrollId) }
        val prisendring = referanse?.prisendringTotrinnskontrollId?.let { kontrollId ->
            Enkeltplass.Prisendring(
                prismodell = prismodeller.getOrError(requireNotNull(referanse.prisendringPrismodellId)),
                totrinnskontroll = kontroller.getValue(kontrollId),
            )
        }
        val referert = setOfNotNull(referanse?.totrinnskontrollId, referanse?.prisendringTotrinnskontrollId)
        val historikk = kontroller.filterKeys { it !in referert }.values.toSet()
        return Enkeltplass(
            gjennomforing = gjennomforing.toEnkeltplassGjennomforing(),
            prismodell = gjennomforing.prismodell,
            okonomi = okonomi,
            prisendring = prisendring,
            historikk = historikk,
            opplaring = opplaring.get(id)?.toOpplaringKategorisering(),
        )
    }

    override fun getOrError(id: UUID): Enkeltplass = checkNotNull(get(id)) {
        "Fant ikke enkeltplass med id=$id"
    }

    private fun Enkeltplass.toOkonomiDbo(): EnkeltplassOkonomiDbo? = okonomi?.let {
        EnkeltplassOkonomiDbo(
            gjennomforingId = gjennomforing.id,
            totrinnskontrollId = it.id,
            prisendringTotrinnskontrollId = prisendring?.totrinnskontroll?.id,
            prisendringPrismodellId = prisendring?.prismodell?.id,
        )
    }

    private fun GjennomforingEnkeltplass.toEnkeltplassGjennomforing() = Enkeltplass.Gjennomforing(
        id = id,
        tiltakskode = tiltakstype.tiltakskode,
        artskontokode = artskontokode,
        arrangorId = arrangor.id,
        ansvarligEnhet = ansvarligEnhet.enhetsnummer,
        navn = navn,
        status = status,
        startDato = startDato,
        sluttDato = sluttDato,
        deltidsprosent = deltidsprosent,
        antallPlasser = antallPlasser,
        arena = arena,
    )

    private fun Enkeltplass.toGjennomforingDbo() = GjennomforingDbo(
        id = gjennomforing.id,
        type = GjennomforingType.ENKELTPLASS,
        tiltakskode = gjennomforing.tiltakskode,
        artskontokode = gjennomforing.artskontokode,
        arrangorId = gjennomforing.arrangorId,
        navn = gjennomforing.navn,
        startDato = gjennomforing.startDato,
        sluttDato = gjennomforing.sluttDato,
        status = gjennomforing.status.type,
        deltidsprosent = gjennomforing.deltidsprosent,
        antallPlasser = gjennomforing.antallPlasser,
        oppstart = GjennomforingOppstartstype.ENKELTPLASS,
        pameldingType = GjennomforingPameldingType.TRENGER_GODKJENNING,
        avtaleId = null,
        prismodellId = prismodell.id,
        ansvarligEnhet = gjennomforing.ansvarligEnhet,
        arenaTiltaksnummer = gjennomforing.arena?.tiltaksnummer,
        arenaAnsvarligEnhet = gjennomforing.arena?.ansvarligNavEnhet,
    )

    private companion object {
        val ENKELTPLASS_TYPER = setOf(
            TotrinnskontrollType.ENKELTPLASS_OKONOMI,
            TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
        )
    }
}
