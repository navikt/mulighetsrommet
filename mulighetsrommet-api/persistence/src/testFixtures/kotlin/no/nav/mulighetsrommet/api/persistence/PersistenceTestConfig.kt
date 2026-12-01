package no.nav.mulighetsrommet.api.persistence

import no.nav.mulighetsrommet.database.DatabaseConfig
import no.nav.mulighetsrommet.database.kotest.extensions.createRandomDatabaseConfig

val databaseConfig: DatabaseConfig = createRandomDatabaseConfig("mr-api")

val outboxConfig = OutboxTopics(
    sisteTiltakstyperV3 = "siste-tiltakstyper-v3",
    totrinnskontrollHendelseV2 = "totrinnskontroll-hendelse-v2",
    sisteTiltaksgjennomforingerV2 = "siste-tiltaksgjennomforinger-v2",
    enkeltplassHendelserV1 = "enkeltplass-hendelser-v1",
)
