package no.nav.tiltak.historikk.kafka.consumers

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import no.nav.common.kafka.consumer.util.deserializer.Deserializers.uuidDeserializer
import no.nav.mulighetsrommet.kafka.KafkaTopicConsumer
import no.nav.mulighetsrommet.kafka.serialization.JsonElementDeserializer
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import no.nav.mulighetsrommet.serialization.json.JsonIgnoreUnknownKeys
import no.nav.tiltak.historikk.kafka.dto.EkspertbistandDeltakelseDto
import no.nav.tiltak.historikk.model.EkspertbistandDeltakelse
import no.nav.tiltak.historikk.replikering.EkspertbistandDeltakelseReplikering
import org.slf4j.LoggerFactory
import java.util.UUID

class ReplikerEkspertbistandDeltakelseKafkaConsumer(
    private val replikering: EkspertbistandDeltakelseReplikering,
) : KafkaTopicConsumer<UUID, JsonElement>(
    uuidDeserializer(),
    JsonElementDeserializer(),
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    override suspend fun consume(key: UUID, message: JsonElement) {
        logger.info("Konsumerer ekspertbistand-deltakelse med deltakelseId=$key")

        val deltakelse = JsonIgnoreUnknownKeys.decodeFromJsonElement<EkspertbistandDeltakelseDto?>(message)
            ?: return replikering.delete(key)

        val organisasjonsnummer = Organisasjonsnummer.parse(deltakelse.virksomhetsnummer)
            ?: error("Mottok ekspertbistand-deltakelse med ugyldig virksomhetsnummer: '${deltakelse.virksomhetsnummer}'")

        replikering.upsert(deltakelse.toEkspertbistandDeltakelse(organisasjonsnummer))
    }
}

fun EkspertbistandDeltakelseDto.toEkspertbistandDeltakelse(organisasjonsnummer: Organisasjonsnummer) = EkspertbistandDeltakelse(
    deltakelseId = deltakelseId,
    norskIdent = deltakerFnr,
    organisasjonsnummer = organisasjonsnummer,
    startDato = startDato,
    sluttDato = sluttDato,
    status = when (status) {
        EkspertbistandDeltakelseDto.Status.KLAR_FOR_OPPSTART -> EkspertbistandDeltakelse.Status.KLAR_FOR_OPPSTART
        EkspertbistandDeltakelseDto.Status.GJENNOMFORES -> EkspertbistandDeltakelse.Status.GJENNOMFORES
        EkspertbistandDeltakelseDto.Status.AVSLUTTET -> EkspertbistandDeltakelse.Status.AVSLUTTET
        EkspertbistandDeltakelseDto.Status.AVBRUTT -> EkspertbistandDeltakelse.Status.AVBRUTT
        EkspertbistandDeltakelseDto.Status.ANNULLERT -> EkspertbistandDeltakelse.Status.ANNULLERT
    },
    opprettetTidspunkt = opprettetTidspunkt,
    oppdatertTidspunkt = sistEndret,
)
