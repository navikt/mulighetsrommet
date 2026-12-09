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
    private val prisendringer = EnkeltplassPrisendringQueries(session)

    override fun save(enkeltplass: Enkeltplass): Unit = withTransaction(session) {
        val eksisterende = get(enkeltplass.gjennomforing.id)
        require(eksisterende?.okonomi == null || enkeltplass.okonomi != null) {
            "Totrinnskontroll for økonomi kan ikke fjernes fra en enkeltplass"
        }
        val gjennomforing = enkeltplass.gjennomforing

        if (gjennomforing.prismodell != eksisterende?.gjennomforing?.prismodell) {
            prismodeller.upsert(gjennomforing.prismodell)
        }
        if (gjennomforing != eksisterende?.gjennomforing) {
            gjennomforinger.upsert(gjennomforing.toDbo())
        }
        enkeltplass.okonomi?.takeIf { it != eksisterende?.okonomi }?.let(totrinnskontroll::upsert)
        enkeltplass.prisendring?.let { prisendring ->
            if (prisendring.prismodell != eksisterende?.prisendring?.prismodell) {
                prismodeller.upsert(prisendring.prismodell)
            }
            if (prisendring.totrinnskontroll != eksisterende?.prisendring?.totrinnskontroll) {
                totrinnskontroll.upsert(prisendring.totrinnskontroll)
            }
        }

        val prevPrisendring = eksisterende?.prisendring?.toDbo(gjennomforing.id)
        val nextPrisendring = enkeltplass.prisendring?.toDbo(gjennomforing.id)
        if (prevPrisendring != nextPrisendring) {
            prevPrisendring?.let { prisendringer.deleteByTotrinnskontrollId(it.totrinnskontrollId) }
            nextPrisendring?.let(prisendringer::insert)
        }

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
        val okonomi = totrinnskontroll.get(id, TotrinnskontrollType.ENKELTPLASS_OKONOMI)
        val prisendring = prisendringer.getByGjennomforingId(id)?.let {
            Enkeltplass.Prisendring(
                prismodell = prismodeller.getOrError(it.prismodellId),
                totrinnskontroll = totrinnskontroll.getById(it.totrinnskontrollId),
            )
        }
        return Enkeltplass(gjennomforing, okonomi, prisendring)
    }

    override fun getOrError(id: UUID): Enkeltplass = checkNotNull(get(id)) {
        "Fant ikke enkeltplass med id=$id"
    }

    private fun Enkeltplass.Prisendring.toDbo(gjennomforingId: UUID) = EnkeltplassPrisendringDbo(
        totrinnskontrollId = totrinnskontroll.id,
        gjennomforingId = gjennomforingId,
        prismodellId = prismodell.id,
    )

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
}
