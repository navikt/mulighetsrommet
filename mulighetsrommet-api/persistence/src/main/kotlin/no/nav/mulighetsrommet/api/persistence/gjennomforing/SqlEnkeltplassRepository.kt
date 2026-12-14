package no.nav.mulighetsrommet.api.persistence.gjennomforing

import kotliquery.Session
import no.nav.mulighetsrommet.api.domain.gjennomforing.Enkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.EnkeltplassRepository
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingType
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.TotrinnskontrollType
import no.nav.mulighetsrommet.api.persistence.tiltak.PrismodellQueries
import no.nav.mulighetsrommet.api.persistence.totrinnskontroll.TotrinnskontrollQueries
import no.nav.mulighetsrommet.database.withTransaction
import java.util.UUID

class SqlEnkeltplassRepository(private val session: Session) : EnkeltplassRepository {
    private val gjennomforinger = GjennomforingQueries(session)
    private val prismodeller = PrismodellQueries(session)
    private val totrinnskontroll = TotrinnskontrollQueries(session)
    private val enkeltplassOkonomi = EnkeltplassOkonomiQueries(session)

    override fun save(enkeltplass: Enkeltplass): Unit = withTransaction(session) {
        val eksisterende = get(enkeltplass.gjennomforing.id)
        require(eksisterende?.okonomi == null || enkeltplass.okonomi != null) {
            "Totrinnskontroll for økonomi kan ikke fjernes fra en enkeltplass"
        }

        val eksisterendeKontroller = eksisterende?.totrinnskontroller().orEmpty().associateBy { it.id }
        val kontroller = enkeltplass.totrinnskontroller()
        require(kontroller.map { it.id }.containsAll(eksisterendeKontroller.keys)) {
            "Totrinnskontroller kan ikke fjernes fra en enkeltplass"
        }

        val gjennomforing = enkeltplass.gjennomforing
        if (gjennomforing.prismodell != eksisterende?.gjennomforing?.prismodell) {
            prismodeller.upsert(gjennomforing.prismodell)
        }
        enkeltplass.prisendring?.prismodell
            ?.takeIf { it != eksisterende?.prisendring?.prismodell }
            ?.let(prismodeller::upsert)
        if (gjennomforing != eksisterende?.gjennomforing) {
            gjennomforinger.upsert(gjennomforing.toDbo())
        }
        kontroller
            .filter { it != eksisterendeKontroller[it.id] }
            .forEach(totrinnskontroll::upsert)
        enkeltplass.toOkonomiDbo()
            ?.takeIf { it != eksisterende?.toOkonomiDbo() }
            ?.let(enkeltplassOkonomi::upsert)

        val tidligerePrismodeller = listOfNotNull(
            eksisterende?.gjennomforing?.prismodell?.id,
            eksisterende?.prisendring?.prismodell?.id,
        )
        val gjeldendePrismodeller = listOfNotNull(gjennomforing.prismodell.id, enkeltplass.prisendring?.prismodell?.id)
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
        return Enkeltplass(gjennomforing, okonomi, prisendring, historikk)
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

    private fun GjennomforingEnkeltplass.toDbo() = GjennomforingDbo(
        id = id,
        type = GjennomforingType.ENKELTPLASS,
        tiltakskode = tiltakstype.tiltakskode,
        artskontokode = artskontokode,
        arrangorId = arrangor.id,
        navn = navn,
        startDato = startDato,
        sluttDato = sluttDato,
        status = status.type,
        deltidsprosent = deltidsprosent,
        antallPlasser = antallPlasser,
        oppstart = oppstart,
        pameldingType = pameldingType,
        avtaleId = null,
        prismodellId = prismodell.id,
        ansvarligEnhet = ansvarligEnhet.enhetsnummer,
        arenaTiltaksnummer = arena?.tiltaksnummer,
        arenaAnsvarligEnhet = arena?.ansvarligNavEnhet,
    )

    private companion object {
        val ENKELTPLASS_TYPER = setOf(
            TotrinnskontrollType.ENKELTPLASS_OKONOMI,
            TotrinnskontrollType.ENKELTPLASS_PRISENDRING,
        )
    }
}
