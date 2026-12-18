package no.nav.tiltak.historikk.kafka.consumers

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import no.nav.amt.model.AmtDeltakerEksternV1Dto
import no.nav.common.kafka.consumer.util.deserializer.Deserializers.uuidDeserializer
import no.nav.mulighetsrommet.kafka.KafkaTopicConsumer
import no.nav.mulighetsrommet.kafka.serialization.JsonElementDeserializer
import no.nav.mulighetsrommet.serialization.json.JsonIgnoreUnknownKeys
import no.nav.tiltak.historikk.model.KometDeltaker
import no.nav.tiltak.historikk.replikering.KometDeltakerReplikering
import java.time.ZoneId
import java.util.UUID

class ReplikerAmtDeltakerEksternV1KafkaConsumer(
    private val replikering: KometDeltakerReplikering,
) : KafkaTopicConsumer<UUID, JsonElement>(
    uuidDeserializer(),
    JsonElementDeserializer(),
) {
    override suspend fun consume(key: UUID, message: JsonElement) {
        val amtDeltaker = JsonIgnoreUnknownKeys.decodeFromJsonElement<AmtDeltakerEksternV1Dto?>(message)
            ?: return replikering.delete(key)
        replikering.upsert(amtDeltaker.toKometDeltaker())
    }
}

fun AmtDeltakerEksternV1Dto.toKometDeltaker(): KometDeltaker {
    // Gjeldende verdier er ikke alltid i synk med deltakelsesmengder fra Komet, og regnes som ugyldige når listen er tom
    val harDeltakelsesmengder = deltakelsesmengder.isNotEmpty()
    return KometDeltaker(
        id = id,
        gjennomforingId = gjennomforingId,
        personIdent = personIdent,
        startDato = startDato,
        sluttDato = sluttDato,
        statusType = status.type,
        statusOpprettetTidspunkt = status.opprettetTidspunkt,
        statusAarsak = status.aarsak.type,
        opprettetTidspunkt = registrertTidspunkt,
        oppdatertTidspunkt = endretTidspunkt,
        dagerPerUke = dagerPerUke.takeIf { harDeltakelsesmengder },
        deltakelsesprosent = deltakelsesprosent.takeIf { harDeltakelsesmengder },
        deltakelsesmengder = deltakelsesmengder.map {
            KometDeltaker.Deltakelsesmengde(
                deltakelsesprosent = it.deltakelsesprosent,
                dagerPerUke = it.dagerPerUke,
                gyldigFraDato = it.gyldigFraDato,
                opprettetTidspunkt = it.opprettetTidspunkt.atZone(ZoneId.of("Europe/Oslo")).toInstant(),
            )
        },
    )
}
