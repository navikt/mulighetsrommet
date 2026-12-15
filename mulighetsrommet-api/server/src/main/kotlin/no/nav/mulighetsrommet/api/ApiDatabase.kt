package no.nav.mulighetsrommet.api

import kotliquery.Session
import kotliquery.TransactionalSession
import kotliquery.queryOf
import no.nav.mulighetsrommet.altinn.db.AltinnRettigheterQueries
import no.nav.mulighetsrommet.api.arrangorflate.db.ArrangorflateQueries
import no.nav.mulighetsrommet.api.avtale.db.OpsjonLoggQueries
import no.nav.mulighetsrommet.api.avtale.db.RammedetaljerQueries
import no.nav.mulighetsrommet.api.brukerutbetaling.db.BrukerUtbetalingQueries
import no.nav.mulighetsrommet.api.datavarehus.db.DatavarehusTiltakQueries
import no.nav.mulighetsrommet.api.domain.arrangor.ArrangorRepository
import no.nav.mulighetsrommet.api.domain.avtale.AvtaleRepository
import no.nav.mulighetsrommet.api.domain.deltaker.DeltakerForslagRepository
import no.nav.mulighetsrommet.api.domain.deltaker.DeltakerRepository
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArenaRepository
import no.nav.mulighetsrommet.api.domain.tiltak.TiltakstypeRepository
import no.nav.mulighetsrommet.api.domain.tiltakbeskrivelse.TiltakBeskrivelseRepository
import no.nav.mulighetsrommet.api.persistence.arrangor.ArrangorQueries
import no.nav.mulighetsrommet.api.persistence.avtale.AvtaleQueries
import no.nav.mulighetsrommet.api.persistence.deltaker.DeltakerForslagQueries
import no.nav.mulighetsrommet.api.persistence.deltaker.DeltakerQueries
import no.nav.mulighetsrommet.api.persistence.endringshistorikk.EndringshistorikkQueries
import no.nav.mulighetsrommet.api.persistence.gjennomforing.EnkeltplassPrisendringQueries
import no.nav.mulighetsrommet.api.persistence.gjennomforing.GjennomforingQueries
import no.nav.mulighetsrommet.api.persistence.gjennomforing.SqlGjennomforingArenaRepository
import no.nav.mulighetsrommet.api.persistence.kostnadssted.KostnadsstedQueries
import no.nav.mulighetsrommet.api.persistence.navansatt.NavAnsattQueries
import no.nav.mulighetsrommet.api.persistence.navenhet.NavEnhetQueries
import no.nav.mulighetsrommet.api.persistence.opplaring.OpplaringKategoriseringQueries
import no.nav.mulighetsrommet.api.persistence.redaksjoneltinnhold.RedaksjoneltInnholdLenkeQueries
import no.nav.mulighetsrommet.api.persistence.tiltak.AdminTiltakstypeQueries
import no.nav.mulighetsrommet.api.persistence.tiltak.PrismodellQueries
import no.nav.mulighetsrommet.api.persistence.tiltakbeskrivelse.TiltakBeskrivelseQueries
import no.nav.mulighetsrommet.api.persistence.totrinnskontroll.TotrinnskontrollQueries
import no.nav.mulighetsrommet.api.persistence.utdanning.UtdanningQueries
import no.nav.mulighetsrommet.api.persistence.veilederflate.VeilederflateTiltakQueries
import no.nav.mulighetsrommet.api.tilsagn.db.TilsagnQueries
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.OpplaeringtilskuddQueries
import no.nav.mulighetsrommet.api.tilskuddbehandling.db.TilskuddBehandlingQueries
import no.nav.mulighetsrommet.api.utbetaling.db.UtbetalingLinjeQueries
import no.nav.mulighetsrommet.api.utbetaling.db.UtbetalingQueries
import no.nav.mulighetsrommet.database.Database
import no.nav.mulighetsrommet.database.queries.KafkaConsumerRecordQueries
import no.nav.mulighetsrommet.database.queries.ScheduledTaskQueries
import no.nav.mulighetsrommet.kafka.KafkaProducerRecordQueries
import no.nav.mulighetsrommet.notifications.NotificationQueries
import no.nav.mulighetsrommet.oppgaver.OppgaveQueries
import javax.sql.DataSource

class ApiDatabase(
    @PublishedApi
    internal val db: Database,
    @PublishedApi
    internal val topics: KafkaTopics,
) {

    fun getDatasource(): DataSource = db.getDatasource()

    inline fun <T> session(
        operation: QueryContext.() -> T,
    ): T {
        return db.session { session ->
            QueryContext(session, topics).operation()
        }
    }

    inline fun <T> transaction(
        operation: TransactionalQueryContext.() -> T,
    ): T {
        return db.transaction { session ->
            TransactionalQueryContext(session, topics).operation()
        }
    }
}

open class QueryContext(open val session: Session, topics: KafkaTopics) {
    val queries by lazy { Queries() }

    val outbox by lazy { OutboxEventPublisher(session, topics) }

    inner class Queries {
        val enhet = NavEnhetQueries(session)
        val kostnadssted = KostnadsstedQueries(session)
        val ansatt = NavAnsattQueries(session)
        val arrangor = ArrangorQueries(session)
        val tiltakstype = AdminTiltakstypeQueries(session)
        val regelverklenke = RedaksjoneltInnholdLenkeQueries(session)
        val avtale = AvtaleQueries(session)
        val prismodell = PrismodellQueries(session)
        val rammedetaljer = RammedetaljerQueries(session)
        val opsjoner = OpsjonLoggQueries(session)
        val gjennomforing = GjennomforingQueries(session)
        val tiltakBeskrivelse = TiltakBeskrivelseQueries(session)
        val enkeltplassPrisendring = EnkeltplassPrisendringQueries(session)
        val deltaker = DeltakerQueries(session)
        val deltakerForslag = DeltakerForslagQueries(session)
        val utbetaling = UtbetalingQueries(session)
        val utdanning = UtdanningQueries(session)
        val opplaering = OpplaringKategoriseringQueries(session)
        val dvh = DatavarehusTiltakQueries(session)
        val altinnRettigheter = AltinnRettigheterQueries(session)
        val tilsagn = TilsagnQueries(session)
        val notifications = NotificationQueries(session)
        val endringshistorikk = EndringshistorikkQueries(session)
        val utbetalingLinje = UtbetalingLinjeQueries(session)
        val totrinnskontroll = TotrinnskontrollQueries(session)
        val veilderTiltak = VeilederflateTiltakQueries(session)
        val kafkaProducerRecord = KafkaProducerRecordQueries(session)
        val oppgave = OppgaveQueries(session)
        val arrangorflate = ArrangorflateQueries(session)
        val scheduledTask = ScheduledTaskQueries(session)
        val kafkaConsumerRecords = KafkaConsumerRecordQueries(session)
        val opplaeringtilskudd = OpplaeringtilskuddQueries(session)
        val tilskuddBehandling = TilskuddBehandlingQueries(session)
        val brukerUtbetaling = BrukerUtbetalingQueries(session)
    }

    val repository by lazy { Repositories() }

    inner class Repositories {
        val tiltakstype: TiltakstypeRepository = queries.tiltakstype
        val avtale: AvtaleRepository = queries.avtale
        val arrangor: ArrangorRepository = queries.arrangor
        val tiltakBeskrivelse: TiltakBeskrivelseRepository = queries.tiltakBeskrivelse
        val deltaker: DeltakerRepository = queries.deltaker
        val deltakerForslag: DeltakerForslagRepository = queries.deltakerForslag
        val gjennomforingArena: GjennomforingArenaRepository = SqlGjennomforingArenaRepository(queries.gjennomforing)
    }
}

class TransactionalQueryContext(
    override val session: TransactionalSession,
    topics: KafkaTopics,
) : QueryContext(session, topics) {
    /**
     * Oppretter en Postgres transaction level advisory lock [0]. Løses når transaksjonen
     * commiter eller rulles tilbake.
     *
     * [0]: https://www.postgresql.org/docs/current/explicit-locking.html#ADVISORY-LOCKS
     */
    fun acquireAdvisoryLock(key: String) {
        session.run(queryOf("select pg_advisory_xact_lock(hashtextextended(?, 0))", key).asExecute)
    }
}
