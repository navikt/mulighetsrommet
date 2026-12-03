plugins {
    application
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

application {
    mainClass.set("no.nav.tiltak.historikk.ApplicationKt")
}

dependencies {
    implementation(projects.common.nais)
    implementation(projects.common.domain)
    implementation(projects.common.serialization)
    implementation(projects.common.database)
    implementation(projects.common.slack)
    implementation(projects.common.kafka)
    implementation(projects.common.maam)
    implementation(projects.common.tokenProvider)
    testImplementation(testFixtures(projects.common.database))
    implementation(projects.common.ktor)
    testImplementation(testFixtures(projects.common.ktor))
    implementation(projects.common.ktorClients)
    implementation(projects.common.metrics)
    implementation(projects.common.tiltakshistorikkClient)
    implementation(projects.common.brreg)
    implementation(projects.common.amtDeltaker)
    implementation(projects.mulighetsrommetApi.contracts)

    // Kotlin
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.arrow.core)

    // Logging
    implementation(libs.bundles.logging)

    // Ktor
    implementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.contentNegotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.authJwt)
    implementation(libs.ktor.server.contentNegotiation)
    implementation(libs.ktor.server.callLogging)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.server.defaultHeaders)
    implementation(libs.ktor.server.metricsMicrometer)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.routingOpenapi)
    implementation(libs.ktor.server.swagger)
    testImplementation(libs.ktor.server.testHost)
    implementation(libs.bundles.netty)

    // Test
    testImplementation(libs.kotest.junit)
    testImplementation(libs.kotest.assertions.core)
    testImplementation(libs.kotest.assertions.arrow)
    testImplementation(libs.kotest.assertions.table)
    testImplementation(libs.mockk)
    testImplementation(libs.nav.mockOauth2Server)
    testImplementation(libs.selfie.kotest)
}
