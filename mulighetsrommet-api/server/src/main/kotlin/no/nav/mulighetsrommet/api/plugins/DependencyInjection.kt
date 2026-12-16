package no.nav.mulighetsrommet.api.plugins

import com.github.kagkarlsson.scheduler.Scheduler
import io.ktor.server.application.Application
import io.ktor.server.application.install
import kotlinx.coroutines.runBlocking
import net.javacrumbs.shedlock.provider.jdbc.JdbcLockProvider
import no.nav.common.job.leader_election.ShedLockLeaderElectionClient
import no.nav.common.kafka.producer.KafkaProducerClient
import no.nav.common.kafka.producer.feilhandtering.KafkaProducerRepository
import no.nav.common.kafka.producer.feilhandtering.StoredProducerRecord
import no.nav.common.kafka.producer.feilhandtering.publisher.QueuedKafkaProducerRecordPublisher
import no.nav.common.kafka.producer.feilhandtering.util.KafkaProducerRecordProcessorBuilder
import no.nav.common.kafka.producer.util.KafkaProducerClientBuilder
import no.nav.mulighetsrommet.admin.AdminDatabase
import no.nav.mulighetsrommet.admin.arrangor.ArrangorKontaktpersonService
import no.nav.mulighetsrommet.admin.arrangor.ArrangorMeldingSender
import no.nav.mulighetsrommet.admin.arrangor.BetalingsinformasjonQuery
import no.nav.mulighetsrommet.admin.arrangor.KontoregisterGateway
import no.nav.mulighetsrommet.admin.arrangor.SyncArrangorUseCase
import no.nav.mulighetsrommet.admin.avtale.AvtaleDtoQuery
import no.nav.mulighetsrommet.admin.deltaker.ReplikerDeltakerForslagUseCase
import no.nav.mulighetsrommet.admin.deltaker.ReplikerDeltakerUseCase
import no.nav.mulighetsrommet.admin.enhetsregister.EnhetsregisterGateway
import no.nav.mulighetsrommet.admin.enhetsregister.EnhetsregisterQuery
import no.nav.mulighetsrommet.admin.gjennomforing.ArenaEnkeltplassDtoQuery
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingAvtaleService
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingDetaljerService
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingEnkeltplassService
import no.nav.mulighetsrommet.admin.journalpost.FormatJournalpostValidator
import no.nav.mulighetsrommet.admin.journalpost.JournalpostValidator
import no.nav.mulighetsrommet.admin.journalpost.SafJournalpostValidator
import no.nav.mulighetsrommet.admin.kostnadssted.KostnadsstedQuery
import no.nav.mulighetsrommet.admin.navansatt.NavAnsattDtoQuery
import no.nav.mulighetsrommet.admin.navansatt.service.NavAnsattService
import no.nav.mulighetsrommet.admin.navansatt.service.NavAnsattSyncService
import no.nav.mulighetsrommet.admin.navenhet.KontorstrukturQuery
import no.nav.mulighetsrommet.admin.navenhet.NavEnhetDtoQuery
import no.nav.mulighetsrommet.admin.navenhet.SynkroniserNorgEnheterUseCase
import no.nav.mulighetsrommet.admin.redaksjoneltinnhold.RedaksjoneltInnholdLenkeService
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeDtoQuery
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeKompaktQuery
import no.nav.mulighetsrommet.admin.tiltak.TiltakstypeService
import no.nav.mulighetsrommet.admin.tiltak.UpdateTiltakstypeUseCase
import no.nav.mulighetsrommet.admin.tiltakbeskrivelse.service.TiltakBeskrivelseAdminService
import no.nav.mulighetsrommet.admin.utdanning.SynkroniserUtdanningerUseCase
import no.nav.mulighetsrommet.altinn.AltinnClient
import no.nav.mulighetsrommet.altinn.AltinnCorrespondenceClient
import no.nav.mulighetsrommet.altinn.AltinnRettigheterService
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.AppConfig
import no.nav.mulighetsrommet.api.SlackConfig
import no.nav.mulighetsrommet.api.arenaadapter.ArenaAdapterClient
import no.nav.mulighetsrommet.api.arenaadapter.ArenaAdapterService
import no.nav.mulighetsrommet.api.arrangor.AltinnArrangorMeldingSender
import no.nav.mulighetsrommet.api.arrangor.KontoregisterOrganisasjonGateway
import no.nav.mulighetsrommet.api.arrangor.kafka.AmtVirksomheterV1KafkaConsumer
import no.nav.mulighetsrommet.api.arrangor.task.BackfillArrangor
import no.nav.mulighetsrommet.api.arrangorflate.service.ArrangorflateService
import no.nav.mulighetsrommet.api.arrangorflate.service.ArrangorflateUtbetalingService
import no.nav.mulighetsrommet.api.avtale.AvtaleService
import no.nav.mulighetsrommet.api.avtale.task.NotifySluttdatoForAvtalerNarmerSeg
import no.nav.mulighetsrommet.api.avtale.task.UpdateAvtaleStatus
import no.nav.mulighetsrommet.api.bruker.BrukerService
import no.nav.mulighetsrommet.api.brukerutbetaling.BrukerUtbetalingService
import no.nav.mulighetsrommet.api.clients.amtDeltaker.AmtDeltakerClient
import no.nav.mulighetsrommet.api.clients.dialog.VeilarbdialogClient
import no.nav.mulighetsrommet.api.clients.helved.HelVedSimuleringClient
import no.nav.mulighetsrommet.api.clients.isoppfolgingstilfelle.IsoppfolgingstilfelleClient
import no.nav.mulighetsrommet.api.clients.kontoregisterOrganisasjon.KontoregisterOrganisasjonClient
import no.nav.mulighetsrommet.api.clients.msgraph.MsGraphClient
import no.nav.mulighetsrommet.api.clients.norg2.Norg2Client
import no.nav.mulighetsrommet.api.clients.oppfolging.VeilarboppfolgingClient
import no.nav.mulighetsrommet.api.clients.pdl.HentHistoriskeIdenterPdlQuery
import no.nav.mulighetsrommet.api.clients.pdl.PdlClient
import no.nav.mulighetsrommet.api.clients.saf.SafClient
import no.nav.mulighetsrommet.api.clients.sanity.SanityClient
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokarkClient
import no.nav.mulighetsrommet.api.clients.teamdokumenthandtering.DokdistClient
import no.nav.mulighetsrommet.api.clients.tilgangsmaskin.TilgangsmaskinClient
import no.nav.mulighetsrommet.api.clients.vedtak.VeilarbvedtaksstotteClient
import no.nav.mulighetsrommet.api.datavarehus.kafka.DatavarehusTiltakV1KafkaProducer
import no.nav.mulighetsrommet.api.delmedbruker.DelMedBrukerService
import no.nav.mulighetsrommet.api.deltaker.kafka.AmtArrangorMeldingV1KafkaConsumer
import no.nav.mulighetsrommet.api.deltaker.kafka.ReplikerDeltakerEnkeltplassKafkaConsumer
import no.nav.mulighetsrommet.api.deltaker.kafka.ReplikerDeltakerKafkaConsumer
import no.nav.mulighetsrommet.api.domain.navenhet.NavEnhetRepository
import no.nav.mulighetsrommet.api.domain.navenhet.NorgEnhetRepository
import no.nav.mulighetsrommet.api.enhetsregister.BrregEnhetsregisterGateway
import no.nav.mulighetsrommet.api.gjennomforing.kafka.AmtKoordinatorGjennomforingV1KafkaConsumer
import no.nav.mulighetsrommet.api.gjennomforing.kafka.ArenaMigreringGjennomforingKafkaProducer
import no.nav.mulighetsrommet.api.gjennomforing.kafka.GjennomforingRequestKafkaConsumer
import no.nav.mulighetsrommet.api.gjennomforing.service.AmtDeltakelserPort
import no.nav.mulighetsrommet.api.gjennomforing.service.CefGjennomforingAuditLog
import no.nav.mulighetsrommet.api.gjennomforing.service.GjennomforingArenaService
import no.nav.mulighetsrommet.api.gjennomforing.service.PersonaliaServicePort
import no.nav.mulighetsrommet.api.gjennomforing.task.InitialLoadGjennomforinger
import no.nav.mulighetsrommet.api.gjennomforing.task.NotifySluttdatoForGjennomforingerNarmerSeg
import no.nav.mulighetsrommet.api.gjennomforing.task.UpdateApentForPamelding
import no.nav.mulighetsrommet.api.gjennomforing.task.UpdateGjennomforingAvtaleFreeTextSearch
import no.nav.mulighetsrommet.api.gjennomforing.task.UpdateGjennomforingStatus
import no.nav.mulighetsrommet.api.janzz.PamOntologiService
import no.nav.mulighetsrommet.api.janzz.client.PamOntologiClient
import no.nav.mulighetsrommet.api.lagretfilter.LagretFilterService
import no.nav.mulighetsrommet.api.navansatt.service.NavAnsattPrincipalService
import no.nav.mulighetsrommet.api.navansatt.task.SynchronizeNavAnsatte
import no.nav.mulighetsrommet.api.navenhet.task.SynchronizeNorgEnheter
import no.nav.mulighetsrommet.api.pdfgen.PdfGenClient
import no.nav.mulighetsrommet.api.pdl.HentBrukerPdlQuery
import no.nav.mulighetsrommet.api.persistence.OutboxTopics
import no.nav.mulighetsrommet.api.persistence.SqlAdminDatabase
import no.nav.mulighetsrommet.api.persistence.navenhet.SqlNavEnhetRepository
import no.nav.mulighetsrommet.api.persistence.navenhet.SqlNorgEnhetRepository
import no.nav.mulighetsrommet.api.persistence.veilederflate.SqlVeilederflateDatabase
import no.nav.mulighetsrommet.api.sanity.SanityService
import no.nav.mulighetsrommet.api.sanity.VeilederflateSanityService
import no.nav.mulighetsrommet.api.services.PoaoTilgangService
import no.nav.mulighetsrommet.api.tilsagn.TilsagnDtoQuery
import no.nav.mulighetsrommet.api.tilsagn.TilsagnService
import no.nav.mulighetsrommet.api.tilsagn.TilsagnTabellQuery
import no.nav.mulighetsrommet.api.tilsagn.kafka.ReplikerBestillingStatusConsumer
import no.nav.mulighetsrommet.api.tilsagn.kafka.SendBekreftelsesbrevConsumer
import no.nav.mulighetsrommet.api.tilsagn.model.GyldigTilsagnPeriode
import no.nav.mulighetsrommet.api.tilsagn.task.SendBekreftelsesbrevSaga
import no.nav.mulighetsrommet.api.tilskuddbehandling.TilskuddBehandlingService
import no.nav.mulighetsrommet.api.tilskuddbehandling.kafka.TilskuddArrangorUtbetalingConsumer
import no.nav.mulighetsrommet.api.tilskuddbehandling.kafka.TilskuddBrukerUtbetalingConsumer
import no.nav.mulighetsrommet.api.tilskuddbehandling.task.DistribuerVedtaksbrev
import no.nav.mulighetsrommet.api.tilskuddbehandling.task.JournalforVedtaksbrev
import no.nav.mulighetsrommet.api.tiltakshistorikk.TiltakshistorikkService
import no.nav.mulighetsrommet.api.tiltakstype.task.InitialLoadTiltakstyper
import no.nav.mulighetsrommet.api.utbetaling.UtbetalingDtoQuery
import no.nav.mulighetsrommet.api.utbetaling.kafka.HelvedStatusV1KafkaConsumer
import no.nav.mulighetsrommet.api.utbetaling.kafka.OppdaterUtbetalingBeregningForGjennomforingConsumer
import no.nav.mulighetsrommet.api.utbetaling.kafka.OppdaterUtbetalingBlokkeringerFraBesluttetTilsagnConsumer
import no.nav.mulighetsrommet.api.utbetaling.kafka.ReplikerFakturaStatusConsumer
import no.nav.mulighetsrommet.api.utbetaling.kafka.UtbetalingAvbruttNotifierConsumer
import no.nav.mulighetsrommet.api.utbetaling.model.FastSatsPerAvtaltTiltaksplassPerManedBeregning
import no.nav.mulighetsrommet.api.utbetaling.model.FastSatsPerTiltaksplassPerManedBeregning
import no.nav.mulighetsrommet.api.utbetaling.model.PrisPerHeleUkeBeregning
import no.nav.mulighetsrommet.api.utbetaling.model.PrisPerManedBeregning
import no.nav.mulighetsrommet.api.utbetaling.model.PrisPerUkeBeregning
import no.nav.mulighetsrommet.api.utbetaling.pdl.HentAdressebeskyttetPersonBolkPdlQuery
import no.nav.mulighetsrommet.api.utbetaling.pdl.HentAdressebeskyttetPersonMedGeografiskTilknytningBolkPdlQuery
import no.nav.mulighetsrommet.api.utbetaling.service.AdminUtbetalingService
import no.nav.mulighetsrommet.api.utbetaling.service.GenererUtbetalingService
import no.nav.mulighetsrommet.api.utbetaling.service.PersonaliaService
import no.nav.mulighetsrommet.api.utbetaling.service.UtbetalingService
import no.nav.mulighetsrommet.api.utbetaling.task.BeregnUtbetaling
import no.nav.mulighetsrommet.api.utbetaling.task.GenerateUtbetaling
import no.nav.mulighetsrommet.api.utbetaling.task.JournalforUtbetaling
import no.nav.mulighetsrommet.api.veilederflate.NavEnhetService
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateDatabase
import no.nav.mulighetsrommet.api.veilederflate.VeilederflateService
import no.nav.mulighetsrommet.brreg.BrregClient
import no.nav.mulighetsrommet.clamav.ClamAvClient
import no.nav.mulighetsrommet.database.Database
import no.nav.mulighetsrommet.featuretoggle.service.FeatureToggleService
import no.nav.mulighetsrommet.featuretoggle.service.UnleashFeatureToggleService
import no.nav.mulighetsrommet.kafka.KafkaConsumerOrchestrator
import no.nav.mulighetsrommet.metrics.Metrics
import no.nav.mulighetsrommet.notifications.NotificationTask
import no.nav.mulighetsrommet.oppgaver.OppgaverService
import no.nav.mulighetsrommet.slack.SlackNotifier
import no.nav.mulighetsrommet.slack.SlackNotifierImpl
import no.nav.mulighetsrommet.tasks.DbSchedulerKotlinSerializer
import no.nav.mulighetsrommet.tasks.OpenTelemetrySchedulerListener
import no.nav.mulighetsrommet.tasks.SlackNotifierSchedulerListener
import no.nav.mulighetsrommet.tokenprovider.AccessType
import no.nav.mulighetsrommet.tokenprovider.AzureAdTokenProvider
import no.nav.mulighetsrommet.tokenprovider.MaskinportenTokenProvider
import no.nav.mulighetsrommet.tokenprovider.TexasClient
import no.nav.mulighetsrommet.utdanning.client.UtdanningClient
import no.nav.mulighetsrommet.utdanning.task.SynchronizeUtdanninger
import no.nav.poao_tilgang.client.PoaoTilgangClient
import no.nav.poao_tilgang.client.PoaoTilgangHttpClient
import no.nav.tiltak.historikk.TiltakshistorikkClient
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.ktor.plugin.KoinIsolated
import org.koin.logger.SLF4JLogger

fun Application.configureDependencyInjection(appConfig: AppConfig) {
    install(KoinIsolated) {
        SLF4JLogger()

        modules(
            applicationConfig(appConfig),
            db(appConfig),
            kafka(appConfig),
            services(appConfig),
            tasks(appConfig),
            slack(appConfig.slack),
        )
    }
}

fun applicationConfig(config: AppConfig): Module = module {
    single<AppConfig> { config }
}

fun slack(slack: SlackConfig): Module = module(createdAtStart = true) {
    single<SlackNotifier> {
        SlackNotifierImpl(slack.token, slack.channel, slack.enable)
    }
}

private fun db(config: AppConfig) = module {
    val database = Database(config.database)
    single<Database>(createdAtStart = true) {
        database
    }
    single<ApiDatabase> { ApiDatabase(database, config.kafka.topics) }
    single<AdminDatabase> {
        val topics = OutboxTopics(
            sisteTiltakstyperV3 = config.kafka.topics.sisteTiltakstyperTopic,
            totrinnskontrollHendelseV2 = config.kafka.topics.totrinnskontrollV2Topic,
            sisteTiltaksgjennomforingerV2 = config.kafka.topics.sisteTiltaksgjennomforingerV2Topic,
            enkeltplassHendelserV1 = config.kafka.topics.enkeltplassHendelserV1Topic,
        )
        SqlAdminDatabase(database, topics)
    }
    single<VeilederflateDatabase> { SqlVeilederflateDatabase(database) }
}

private fun kafka(appConfig: AppConfig) = module {
    val config = appConfig.kafka

    single<KafkaProducerClient<ByteArray, ByteArray?>> {
        KafkaProducerClientBuilder.builder<ByteArray, ByteArray?>()
            .withProperties(config.producerProperties)
            .withMetrics(Metrics.micrometerRegistry)
            .build()
    }

    single {
        val consumers = mapOf(
            config.clients.handterGjennomforingRequest to GjennomforingRequestKafkaConsumer(
                get(),
                get(),
                get(),
                get(),
            ),
            config.clients.tilskuddArrangorUtbetaling to TilskuddArrangorUtbetalingConsumer(
                get(),
                get(),
                get(),
            ),
            config.clients.tilskuddBrukerUtbetaling to TilskuddBrukerUtbetalingConsumer(
                get(),
            ),

            config.clients.datavarehusGjennomforingerConsumer to DatavarehusTiltakV1KafkaProducer(
                DatavarehusTiltakV1KafkaProducer.Config(config.topics.datavarehusTiltakTopic),
                get(),
                get(),
            ),
            config.clients.arenaMigreringGjennomforingerConsumer to ArenaMigreringGjennomforingKafkaProducer(
                ArenaMigreringGjennomforingKafkaProducer.Config(config.topics.arenaMigreringGjennomforingTopic),
                get(),
                get(),
                get(),
                get(),
            ),
            config.clients.replikerDeltakerEksternV1 to ReplikerDeltakerKafkaConsumer(
                replikerDeltaker = get(),
                genererUtbetalingService = get(),
            ),
            config.clients.replikerDeltakerEnkeltplass to ReplikerDeltakerEnkeltplassKafkaConsumer(get(), get()),
            config.clients.amtVirksomheterV1 to AmtVirksomheterV1KafkaConsumer(get(), get()),
            config.clients.amtArrangorMeldingV1 to AmtArrangorMeldingV1KafkaConsumer(get(), get()),
            config.clients.amtKoordinatorMeldingV1 to AmtKoordinatorGjennomforingV1KafkaConsumer(get()),
            config.clients.replicateBestillingStatus to ReplikerBestillingStatusConsumer(get()),
            config.clients.replicateFakturaStatus to ReplikerFakturaStatusConsumer(get(), get()),
            config.clients.oppdaterUtbetalingForGjennomforing to OppdaterUtbetalingBeregningForGjennomforingConsumer(get()),
            config.clients.oppdaterUtbetalingBlokkeringerFraBesluttetTilsagn to OppdaterUtbetalingBlokkeringerFraBesluttetTilsagnConsumer(
                get(),
                get(),
            ),
            config.clients.helvedUtbetalingStatusV1 to HelvedStatusV1KafkaConsumer(get()),
            config.clients.utbetalingAvbruttNotifier to UtbetalingAvbruttNotifierConsumer(get(), get()),
            config.clients.sendBekreftelsesbrev to SendBekreftelsesbrevConsumer(get(), get()),
        )
        KafkaConsumerOrchestrator(
            db = get(),
            consumers = consumers,
        )
    }
    single<ShedLockLeaderElectionClient> {
        val db = get<ApiDatabase>()
        ShedLockLeaderElectionClient(JdbcLockProvider(db.getDatasource()))
    }
    single {
        val db = get<ApiDatabase>()
        val shedLockLeaderElectionClient = get<ShedLockLeaderElectionClient>()
        val repository = object : KafkaProducerRepository {
            override fun storeRecord(record: StoredProducerRecord?): Long {
                error("Not used")
            }

            override fun deleteRecords(ids: List<Long>) {
                return db.session { queries.kafkaProducerRecord.deleteRecords(ids) }
            }

            override fun getRecords(maxMessages: Int): List<StoredProducerRecord> {
                return db.session { queries.kafkaProducerRecord.getRecords(maxMessages) }
            }

            override fun getRecords(maxMessages: Int, topics: List<String>): List<StoredProducerRecord> {
                return db.session { queries.kafkaProducerRecord.getRecords(maxMessages, topics) }
            }
        }
        KafkaProducerRecordProcessorBuilder.builder()
            .withProducerRepository(repository)
            .withLeaderElectionClient(shedLockLeaderElectionClient)
            .withRecordPublisher(QueuedKafkaProducerRecordPublisher(get()))
            .build()
    }
}

private fun services(appConfig: AppConfig) = module {
    val texasClient = TexasClient(
        appConfig.auth.texas,
        appConfig.auth.texas.engine ?: appConfig.engine,
    )
    val azureAdTokenProvider = AzureAdTokenProvider(texasClient)
    val maskinportenTokenProvider = MaskinportenTokenProvider(texasClient)

    single {
        TilgangsmaskinClient(
            baseUrl = appConfig.tilgangsmaskin.url,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.tilgangsmaskin.scope),
            clientEngine = appConfig.tilgangsmaskin.engine ?: appConfig.engine,
        )
    }
    single {
        VeilarboppfolgingClient(
            baseUrl = appConfig.veilarboppfolgingConfig.url,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.veilarboppfolgingConfig.scope),
            clientEngine = appConfig.engine,
        )
    }
    single {
        PdfGenClient(
            clientEngine = appConfig.engine,
            baseUrl = appConfig.pdfgen.url,
        )
    }
    single {
        VeilarbvedtaksstotteClient(
            baseUrl = appConfig.veilarbvedtaksstotteConfig.url,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.veilarbvedtaksstotteConfig.scope),
            clientEngine = appConfig.engine,
        )
    }
    single {
        VeilarbdialogClient(
            baseUrl = appConfig.veilarbdialogConfig.url,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.veilarbdialogConfig.scope),
            clientEngine = appConfig.engine,
        )
    }
    single {
        PdlClient(
            config = PdlClient.Config(appConfig.pdl.url, maxRetries = 3),
            tokenProvider = azureAdTokenProvider.withScope(appConfig.pdl.scope),
            clientEngine = appConfig.pdl.engine ?: appConfig.engine,
        )
    }
    single {
        SafClient(
            config = SafClient.Config(appConfig.saf.url, maxRetries = 3),
            tokenProvider = azureAdTokenProvider.withScope(appConfig.saf.scope),
            clientEngine = appConfig.saf.engine ?: appConfig.engine,
        )
    }
    single { HentAdressebeskyttetPersonBolkPdlQuery(get()) }
    single { HentAdressebeskyttetPersonMedGeografiskTilknytningBolkPdlQuery(get()) }
    single { HentHistoriskeIdenterPdlQuery(get()) }
    single<JournalpostValidator> {
        if (appConfig.validerJournalpostMotSaf) {
            SafJournalpostValidator(
                safClient = get(),
                hentIdenterQuery = get(),
            )
        } else {
            FormatJournalpostValidator
        }
    }
    single { HentBrukerPdlQuery(get()) }
    single<PoaoTilgangClient> {
        PoaoTilgangHttpClient(
            baseUrl = appConfig.poaoTilgang.url,
            tokenProvider = {
                runBlocking {
                    azureAdTokenProvider.withScope(appConfig.poaoTilgang.scope).exchange(AccessType.M2M)
                }
            },
        )
    }
    single {
        MsGraphClient(
            engine = appConfig.msGraphConfig.engine ?: appConfig.engine,
            baseUrl = appConfig.msGraphConfig.url,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.msGraphConfig.scope),
        )
    }
    single {
        ArenaAdapterClient(
            baseUrl = appConfig.arenaAdapter.url,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.arenaAdapter.scope),
            clientEngine = appConfig.engine,
        )
    }
    single {
        TiltakshistorikkClient(
            baseUrl = appConfig.tiltakshistorikk.url,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.tiltakshistorikk.scope),
            clientEngine = appConfig.engine,
        )
    }
    single {
        Norg2Client(
            clientEngine = appConfig.engine,
            baseUrl = appConfig.norg2.url,
        )
    }
    single {
        SanityClient(
            config = appConfig.sanity,
        )
    }
    single { SanityService(get()) }
    single { VeilederflateSanityService(get()) }
    single {
        BrregClient(clientEngine = appConfig.engine)
    }
    single {
        AmtDeltakerClient(
            baseUrl = appConfig.amtDeltakerConfig.url,
            clientEngine = appConfig.amtDeltakerConfig.engine ?: appConfig.engine,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.amtDeltakerConfig.scope),
        )
    }
    single {
        PamOntologiClient(
            baseUrl = appConfig.pamOntologi.url,
            clientEngine = appConfig.engine,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.pamOntologi.scope),
        )
    }
    single { PamOntologiService(get()) }
    single { UtdanningClient(baseUrl = appConfig.utdanning.url) }
    single {
        AltinnClient(
            baseUrl = appConfig.altinn.url,
            clientEngine = appConfig.engine,
            tokenProvider = maskinportenTokenProvider.withScopeAndResource(
                scope = appConfig.altinn.scope,
                resource = appConfig.altinn.url,
            ),
        )
    }
    single {
        AltinnCorrespondenceClient(
            baseUrl = appConfig.altinnCorrespondence.url,
            clientEngine = appConfig.altinnCorrespondence.engine ?: appConfig.engine,
            tokenProvider = maskinportenTokenProvider.withScopeAndResource(
                scope = appConfig.altinnCorrespondence.scope,
                resource = appConfig.altinnCorrespondence.url,
            ),
        )
    }
    single<ArrangorMeldingSender> { AltinnArrangorMeldingSender(client = get()) }
    single {
        IsoppfolgingstilfelleClient(
            baseUrl = appConfig.isoppfolgingstilfelleConfig.url,
            clientEngine = appConfig.engine,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.isoppfolgingstilfelleConfig.scope),
        )
    }
    single {
        DokarkClient(
            baseUrl = appConfig.dokark.url,
            clientEngine = appConfig.engine,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.dokark.scope),
        )
    }
    single {
        DokdistClient(
            baseUrl = appConfig.dokdistfordeling.url,
            clientEngine = appConfig.dokdistfordeling.engine ?: appConfig.engine,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.dokdistfordeling.scope),
        )
    }
    single {
        KontoregisterOrganisasjonClient(
            clientEngine = appConfig.kontoregisterOrganisasjon.engine ?: appConfig.engine,
            baseUrl = appConfig.kontoregisterOrganisasjon.url,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.kontoregisterOrganisasjon.scope),
        )
    }
    single {
        HelVedSimuleringClient(
            baseUrl = appConfig.helvedSimuleringConfig.url,
            clientEngine = appConfig.engine,
            tokenProvider = azureAdTokenProvider.withScope(appConfig.helvedSimuleringConfig.scope),
        )
    }
    single {
        ArenaAdapterService(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
        )
    }
    single { GyldigTilsagnPeriode(appConfig.okonomi.gyldigTilsagnPeriode) }
    single {
        AvtaleService(
            gyldigTilsagnPeriode = get(),
            get(),
            get(),
            get(),
            get(),
        )
    }
    single { AvtaleDtoQuery(get(), get()) }
    single { TiltakshistorikkService(get(), get(), get()) }
    single {
        VeilederflateService(
            get(),
            appConfig.tiltakstyper.features,
            get(),
        )
    }
    single { BrukerService(get(), get(), get(), get(), get(), get()) }
    single { NavAnsattService(appConfig.auth.roles, get(), get()) }
    single { NavAnsattSyncService(get(), get()) }
    single { NavAnsattPrincipalService(get(), get()) }
    single { PoaoTilgangService(get()) }
    single { DelMedBrukerService(get(), get()) }
    single {
        GjennomforingDetaljerService(
            db = get(),
            tiltakstypeService = get(),
            navAnsattService = get(),
            personaliaPort = PersonaliaServicePort(get()),
            enkeltplassService = get(),
            auditLog = CefGjennomforingAuditLog(),
        )
    }
    single { TiltakBeskrivelseAdminService(get(), get()) }
    single { ArenaEnkeltplassDtoQuery(get(), get(), get(), AmtDeltakelserPort(get(), get())) }
    single {
        GjennomforingEnkeltplassService(
            db = get(),
            personaliaPort = PersonaliaServicePort(get()),
            tiltakstyper = get(),
        )
    }
    single {
        GjennomforingAvtaleService(
            get(),
            get(),
        )
    }
    single {
        GjennomforingArenaService(
            get(),
        )
    }
    single { TiltakstypeService(appConfig.tiltakstyper, get()) }
    single { TiltakstypeKompaktQuery(get()) }
    single { TiltakstypeDtoQuery(get(), get()) }
    single { UpdateTiltakstypeUseCase(get()) }
    single { RedaksjoneltInnholdLenkeService(get()) }
    single { SynkroniserNorgEnheterUseCase(get()) }
    single { SynkroniserUtdanningerUseCase(get()) }
    single { NavEnhetDtoQuery(get()) }
    single { KontorstrukturQuery(get()) }
    single<NorgEnhetRepository> { SqlNorgEnhetRepository(get()) }
    single<NavEnhetRepository> { SqlNavEnhetRepository(get()) }
    single { NavEnhetService(get()) }
    single { KostnadsstedQuery(get()) }
    single { NavAnsattDtoQuery(get()) }
    single { SyncArrangorUseCase(get(), get()) }
    single { ReplikerDeltakerUseCase(get()) }
    single { ReplikerDeltakerForslagUseCase(get()) }
    single { ArrangorKontaktpersonService(get()) }
    single<KontoregisterGateway> { KontoregisterOrganisasjonGateway(get()) }
    single { BetalingsinformasjonQuery(get(), get()) }
    single<EnhetsregisterGateway> { BrregEnhetsregisterGateway(get()) }
    single { EnhetsregisterQuery(get(), get()) }
    single {
        GenererUtbetalingService(
            gyldigTilsagnPeriode = get(),
            db = get(),
            utbetalingService = get(),
            prismodeller = setOf(
                FastSatsPerTiltaksplassPerManedBeregning,
                FastSatsPerAvtaltTiltaksplassPerManedBeregning,
                PrisPerManedBeregning,
                PrisPerUkeBeregning,
                PrisPerHeleUkeBeregning,
            ),
        )
    }
    single {
        UtbetalingService(
            UtbetalingService.Config(
                tidligstTidspunktForUtbetaling = appConfig.okonomi.tidligstTidspunktForUtbetaling,
            ),
            get(),
            get(),
        )
    }
    single { AdminUtbetalingService(get(), get(), get(), get()) }
    single { UtbetalingDtoQuery(get(), get()) }
    single {
        BrukerUtbetalingService(
            BrukerUtbetalingService.Config(appConfig.kafka.topics.helvedUtbetalingTopic),
            get(),
            get(),
            get(),
        )
    }
    single { PersonaliaService(get(), get(), get(), get(), get()) }
    single<FeatureToggleService> { UnleashFeatureToggleService(appConfig.unleash) }
    single { LagretFilterService(get()) }
    single {
        TilsagnService(
            gyldigTilsagnPeriode = get(),
            db = get(),
            navAnsattService = get(),
        )
    }
    single { TilsagnDtoQuery(get(), get()) }
    single { TilsagnTabellQuery(get(), get()) }
    single {
        TilskuddBehandlingService(
            gyldigTilsagnPeriode = get(),
            db = get(),
            journalforVedtaksbrev = get(),
            pdf = get(),
            personaliaService = get(),
            journalpostValidator = get(),
            betalingsinformasjon = get(),
        )
    }
    single { AltinnRettigheterService(db = get(), altinnClient = get()) }
    single { OppgaverService(get(), get()) }
    single { ArrangorflateService(get(), get(), get()) }
    single { ArrangorflateUtbetalingService(get(), get(), get(), get()) }
    single {
        ClamAvClient(
            baseUrl = appConfig.clamav.url,
            clientEngine = appConfig.engine,
        )
    }
}

private fun tasks(config: AppConfig) = module {
    val tasks = config.tasks
    single { BackfillArrangor(get(), get()) }
    single {
        InitialLoadGjennomforinger(
            InitialLoadGjennomforinger.Config(
                gjennomforinvV2Topic = config.kafka.topics.sisteTiltaksgjennomforingerV2Topic,
            ),
            get(),
            get(),
            get(),
        )
    }
    single {
        InitialLoadTiltakstyper(
            InitialLoadTiltakstyper.Config(config.kafka.topics.sisteTiltakstyperTopic),
            get(),
            get(),
            get(),
        )
    }
    single { SynchronizeNavAnsatte(tasks.synchronizeNavAnsatte, get(), get()) }
    single { SynchronizeUtdanninger(tasks.synchronizeUtdanninger, get(), get()) }
    single { GenerateUtbetaling(tasks.generateUtbetaling, get()) }
    single { JournalforUtbetaling(get(), get(), get(), get()) }
    single { NotificationTask(get()) }
    single { BeregnUtbetaling(tasks.beregnUtbetaling, get(), get()) }
    single { SendBekreftelsesbrevSaga(get(), get(), get(), get(), get(), get()) }
    single { JournalforVedtaksbrev(get(), get(), get(), get(), get()) }
    single { DistribuerVedtaksbrev(get(), get()) }
    single { UpdateGjennomforingAvtaleFreeTextSearch(get(), get()) }
    single {
        val updateAvtaleStatus = UpdateAvtaleStatus(
            get(),
            get(),
        )
        val updateGjennomforingStatus = UpdateGjennomforingStatus(
            get(),
            get(),
        )
        val synchronizeNorgEnheterTask = SynchronizeNorgEnheter(tasks.synchronizeNorgEnheter, get(), get())
        val notifySluttdatoForGjennomforingerNarmerSeg = NotifySluttdatoForGjennomforingerNarmerSeg(
            tasks.notifySluttdatoForGjennomforingerNarmerSeg,
            get(),
            get(),
        )
        val notifySluttdatoForAvtalerNarmerSeg = NotifySluttdatoForAvtalerNarmerSeg(
            tasks.notifySluttdatoForAvtalerNarmerSeg,
            get(),
            get(),
        )
        val updateApentForPamelding = UpdateApentForPamelding(tasks.updateApentForPamelding, get(), get())
        val notificationTask: NotificationTask by inject()
        val initialLoadGjennomforinger: InitialLoadGjennomforinger by inject()
        val initialLoadTiltakstyper: InitialLoadTiltakstyper by inject()
        val backfillArrangor: BackfillArrangor by inject()
        val synchronizeNavAnsatte: SynchronizeNavAnsatte by inject()
        val synchronizeUtdanninger: SynchronizeUtdanninger by inject()
        val generateUtbetaling: GenerateUtbetaling by inject()
        val journalforUtbetaling: JournalforUtbetaling by inject()
        val oppdaterUtbetalingBeregning: GenererUtbetalingService by inject()
        val beregnUtbetaling: BeregnUtbetaling by inject()
        val sendBekreftelsesbrevSaga: SendBekreftelsesbrevSaga by inject()
        val journalforVedtaksbrev: JournalforVedtaksbrev by inject()
        val distribuerVedtaksbrev: DistribuerVedtaksbrev by inject()
        val updateGjennomforingAvtaleFreeTextSearch: UpdateGjennomforingAvtaleFreeTextSearch by inject()

        val db: Database by inject()

        Scheduler
            .create(
                db.getDatasource(),
                notificationTask.task,
                initialLoadGjennomforinger.task,
                initialLoadTiltakstyper.task,
                backfillArrangor.task,
                journalforUtbetaling.task,
                oppdaterUtbetalingBeregning.task,
                beregnUtbetaling.task,
                sendBekreftelsesbrevSaga.opprettInnholdTask,
                sendBekreftelsesbrevSaga.arkiverIDokarkTask,
                sendBekreftelsesbrevSaga.sendTilAltinnTask,
                journalforVedtaksbrev.task,
                distribuerVedtaksbrev.task,
                updateGjennomforingAvtaleFreeTextSearch.task,
            )
            .enableImmediateExecution()
            .addSchedulerListener(SlackNotifierSchedulerListener(get()))
            .addSchedulerListener(OpenTelemetrySchedulerListener())
            .startTasks(
                synchronizeNorgEnheterTask.task,
                updateAvtaleStatus.task,
                updateGjennomforingStatus.task,
                synchronizeNavAnsatte.task,
                synchronizeUtdanninger.task,
                notifySluttdatoForGjennomforingerNarmerSeg.task,
                notifySluttdatoForAvtalerNarmerSeg.task,
                updateApentForPamelding.task,
                generateUtbetaling.task,
            )
            .serializer(DbSchedulerKotlinSerializer())
            .build()
    }
}
