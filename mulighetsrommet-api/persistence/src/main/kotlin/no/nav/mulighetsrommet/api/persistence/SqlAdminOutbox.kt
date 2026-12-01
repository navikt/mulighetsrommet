package no.nav.mulighetsrommet.api.persistence

import kotlinx.serialization.json.Json
import kotliquery.Session
import no.nav.common.kafka.producer.feilhandtering.StoredProducerRecord
import no.nav.mulighetsrommet.admin.QueryContext
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto
import no.nav.mulighetsrommet.api.domain.tiltak.Tiltakstype
import no.nav.mulighetsrommet.api.domain.totrinnskontroll.Totrinnskontroll
import no.nav.mulighetsrommet.api.persistence.tiltak.AdminTiltakstypeQueries
import no.nav.mulighetsrommet.api.persistence.totrinnskontroll.toTotrinnskontrollHendelse
import no.nav.mulighetsrommet.kafka.KafkaProducerRecordQueries
import java.util.UUID

data class OutboxTopics(
    val sisteTiltakstyperV3: String,
    val totrinnskontrollHendelseV2: String,
    val sisteTiltaksgjennomforingerV2: String,
    val enkeltplassHendelserV1: String,
)

class SqlAdminOutbox(session: Session, private val topics: OutboxTopics) : QueryContext.Outbox {
    private val kpr = KafkaProducerRecordQueries(session)
    private val tiltakstype = AdminTiltakstypeQueries(session)

    override fun publish(hendelse: EnkeltplassHendelseV1) {
        kpr.storeRecord(
            StoredProducerRecord(
                topics.enkeltplassHendelserV1,
                hendelse.gjennomforingId.toString().toByteArray(),
                Json.encodeToString(hendelse).toByteArray(),
                null,
            ),
        )
    }

    override fun publish(tiltakstype: Tiltakstype) {
        val dto = requireNotNull(this@SqlAdminOutbox.tiltakstype.getEksternTiltakstype(tiltakstype.id)) {
            "Fant ikke ekstern tiltakstype for id=${tiltakstype.id}"
        }
        val record = StoredProducerRecord(
            topics.sisteTiltakstyperV3,
            dto.id.toString().toByteArray(),
            Json.encodeToString(dto).toByteArray(),
            null,
        )
        kpr.storeRecord(record)
    }

    override fun publish(totrinnskontroll: Totrinnskontroll) {
        val key = totrinnskontroll.entityId.toString().toByteArray()
        val v2Record = StoredProducerRecord(
            topics.totrinnskontrollHendelseV2,
            key,
            Json.encodeToString(totrinnskontroll.toTotrinnskontrollHendelse()).toByteArray(),
            null,
        )
        kpr.storeRecord(v2Record)
    }

    override fun publish(id: UUID, dto: TiltaksgjennomforingV2Dto?) {
        val record = StoredProducerRecord(
            topics.sisteTiltaksgjennomforingerV2,
            id.toString().toByteArray(),
            dto?.let { Json.encodeToString(it) }?.toByteArray(),
            null,
        )
        kpr.storeRecord(record)
    }
}
