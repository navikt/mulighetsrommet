package no.nav.mulighetsrommet.api.deltaker.kafka

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import no.nav.amt.model.AmtDeltakerEksternV1Dto
import no.nav.common.kafka.consumer.util.deserializer.Deserializers.uuidDeserializer
import no.nav.mulighetsrommet.admin.gjennomforing.GjennomforingEnkeltplassService
import no.nav.mulighetsrommet.api.ApiDatabase
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingArena
import no.nav.mulighetsrommet.api.domain.gjennomforing.GjennomforingEnkeltplass
import no.nav.mulighetsrommet.api.gjennomforing.service.GjennomforingArenaService
import no.nav.mulighetsrommet.kafka.KafkaTopicConsumer
import no.nav.mulighetsrommet.kafka.serialization.JsonElementDeserializer
import no.nav.mulighetsrommet.model.GjennomforingOppstartstype
import no.nav.mulighetsrommet.model.NorskIdent
import no.nav.mulighetsrommet.serialization.json.JsonIgnoreUnknownKeys
import java.util.UUID

class ReplikerDeltakerEnkeltplassKafkaConsumer(
    private val db: ApiDatabase,
    private val enkeltplassService: GjennomforingEnkeltplassService,
    private val arenaService: GjennomforingArenaService,
) : KafkaTopicConsumer<UUID, JsonElement>(
    uuidDeserializer(),
    JsonElementDeserializer(),
) {
    override suspend fun consume(key: UUID, message: JsonElement) {
        val amtDeltaker = JsonIgnoreUnknownKeys.decodeFromJsonElement<AmtDeltakerEksternV1Dto?>(message)
            ?: error("Mottok tombstone for deltaker med id=$key, dette skal ikke skje")

        val gjennomforing = db.session {
            checkNotNull(queries.gjennomforing.getGjennomforing(amtDeltaker.gjennomforingId)) {
                "Gjennomføring med id=${amtDeltaker.gjennomforingId} finnes ikke ennå"
            }
        }
        when (gjennomforing) {
            is GjennomforingEnkeltplass -> enkeltplassService.updateFromDeltaker(
                amtDeltaker.toDeltaker(),
                NorskIdent(amtDeltaker.personIdent),
            )

            is GjennomforingArena if gjennomforing.oppstart == GjennomforingOppstartstype.ENKELTPLASS -> {
                arenaService.oppdaterFraDeltaker(amtDeltaker.toDeltaker())
            }

            else -> Unit
        }
    }
}
