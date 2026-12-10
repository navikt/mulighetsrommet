package no.nav.mulighetsrommet.admin.testing

import io.mockk.mockk
import no.nav.mulighetsrommet.admin.QueryContext
import no.nav.mulighetsrommet.admin.arrangor.ArrangorQueryHandler
import no.nav.mulighetsrommet.admin.avtale.AvtaleQueryHandler
import no.nav.mulighetsrommet.admin.endringshistorikk.EndringshistorikkQueryHandler
import no.nav.mulighetsrommet.admin.gjennomforing.EnkeltplassPrisendringHandler
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingQueryHandler
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingWriter
import no.nav.mulighetsrommet.admin.kostnadssted.KostnadsstedQueryHandler
import no.nav.mulighetsrommet.admin.navansatt.NavAnsattDtoQueryHandler
import no.nav.mulighetsrommet.admin.notifications.NotificationWriter
import no.nav.mulighetsrommet.admin.opplaring.OpplaringKategoriseringQueryHandler
import no.nav.mulighetsrommet.admin.tiltak.AdminTiltakstypeQueryHandler
import no.nav.mulighetsrommet.admin.tiltakbeskrivelse.TiltakBeskrivelseQueryHandler
import no.nav.mulighetsrommet.admin.totrinnskontroll.TotrinnskontrollQueryHandler
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeArrangorRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeDeltakerForslagRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeDeltakerRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeEnkeltplassRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeNavAnsattRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeNavEnhetRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeRedaksjoneltInnholdLenkeRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeTiltakBeskrivelseRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeTiltakstypeRepository
import no.nav.mulighetsrommet.api.domain.testing.repository.FakeUtdanningRepository
import no.nav.mulighetsrommet.api.domain.tiltak.PrismodellRepository

class TestQueryContext : QueryContext() {
    private val redaksjoneltInnholdLenkeRepository = FakeRedaksjoneltInnholdLenkeRepository()
    private val tiltakstypeRepository = FakeTiltakstypeRepository()
    private val navEnhetRepository = FakeNavEnhetRepository()
    private val navAnsattRepository = FakeNavAnsattRepository()
    private val arrangorRepository = FakeArrangorRepository()
    private val utdanningRepository = FakeUtdanningRepository()
    private val tiltakBeskrivelseRepository = FakeTiltakBeskrivelseRepository()
    private val deltakerRepository = FakeDeltakerRepository()
    private val deltakerForslagRepository = FakeDeltakerForslagRepository()
    private var gjennomforingRepository: GjennomforingRepository = mockk(relaxed = true)
    private val enkeltplassRepository = FakeEnkeltplassRepository()

    private var tiltakstype: AdminTiltakstypeQueryHandler = mockk(relaxed = true)
    private var endringshistorikk: EndringshistorikkQueryHandler = mockk(relaxed = true)
    private var kostnadssted: KostnadsstedQueryHandler = mockk(relaxed = true)
    private var navAnsattDto: NavAnsattDtoQueryHandler = mockk(relaxed = true)
    private var totrinnskontroll: TotrinnskontrollQueryHandler = mockk(relaxed = true)
    private var arrangor: ArrangorQueryHandler = mockk(relaxed = true)
    private var opplaringKategorisering: OpplaringKategoriseringQueryHandler = mockk(relaxed = true)
    private var tiltakBeskrivelse: TiltakBeskrivelseQueryHandler = mockk(relaxed = true)
    private var avtale: AvtaleQueryHandler = mockk(relaxed = true)
    private var gjennomforing: GjennomforingQueryHandler = mockk(relaxed = true)

    private var prismodellRepository: PrismodellRepository = mockk(relaxed = true)

    override val repository = object : Repositories() {
        override val tiltakstype get() = tiltakstypeRepository
        override val redaksjoneltInnholdLenke get() = redaksjoneltInnholdLenkeRepository
        override val navEnhet get() = navEnhetRepository
        override val navAnsatt get() = navAnsattRepository
        override val arrangor get() = arrangorRepository
        override val utdanning get() = utdanningRepository
        override val tiltakBeskrivelse get() = tiltakBeskrivelseRepository
        override val deltaker get() = deltakerRepository
        override val deltakerForslag get() = deltakerForslagRepository
        override val gjennomforing get() = gjennomforingRepository
        override val enkeltplass get() = enkeltplassRepository
        override val prismodell get() = prismodellRepository
        override val avtale get() = TODO("implementer FakeAvtaleRepository")
    }

    override val queries = object : Queries() {
        override val tiltakstype get() = this@TestQueryContext.tiltakstype
        override val endringshistorikk get() = this@TestQueryContext.endringshistorikk
        override val kostnadssted get() = this@TestQueryContext.kostnadssted
        override val navAnsattDto get() = this@TestQueryContext.navAnsattDto
        override val totrinnskontroll get() = this@TestQueryContext.totrinnskontroll
        override val arrangor get() = this@TestQueryContext.arrangor
        override val opplaering get() = this@TestQueryContext.opplaringKategorisering
        override val tiltakBeskrivelse get() = this@TestQueryContext.tiltakBeskrivelse
        override val avtale get() = this@TestQueryContext.avtale
        override val gjennomforing get() = this@TestQueryContext.gjennomforing
    }

    override val commands = object : Commands() {
        override val gjennomforing: GjennomforingWriter = mockk(relaxed = true)
        override val enkeltplassPrisendring: EnkeltplassPrisendringHandler = mockk(relaxed = true)
        override val notifications: NotificationWriter = mockk(relaxed = true)
    }

    override val outbox: Outbox = mockk(relaxed = true)
}
