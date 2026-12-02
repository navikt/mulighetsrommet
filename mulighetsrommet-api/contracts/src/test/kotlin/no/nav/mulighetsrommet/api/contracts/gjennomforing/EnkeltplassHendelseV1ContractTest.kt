package no.nav.mulighetsrommet.api.contracts.gjennomforing

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import no.nav.mulighetsrommet.api.contracts.HendelseAgent
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonBesluttetPayload
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonGodkjent
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonReturnert
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonSattPaVent
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonTilBehandling
import no.nav.mulighetsrommet.api.contracts.gjennomforing.EnkeltplassHendelseV1.PrisinformasjonTilBehandlingPayload
import no.nav.mulighetsrommet.api.contracts.gjennomforing.TiltaksgjennomforingV2Dto.EnkeltplassPrisinformasjon
import no.nav.mulighetsrommet.api.contracts.test.assertContract
import no.nav.mulighetsrommet.api.domain.opplaring.Opplaeringtilskudd
import no.nav.mulighetsrommet.model.NavIdent
import java.time.Instant
import java.util.UUID

class EnkeltplassHendelseV1ContractTest : FunSpec({
    val hendelseId = UUID.fromString("00000000-0000-0000-0000-000000000001")
    val gjennomforingId = UUID.fromString("00000000-0000-0000-0000-000000000002")
    val tidspunkt = Instant.parse("2026-11-18T12:00:00.123456Z")
    val payload = PrisinformasjonTilBehandlingPayload(
        totrinnskontrollId = UUID.fromString("00000000-0000-0000-0000-000000000003"),
        prisinformasjon = EnkeltplassPrisinformasjon.Anskaffelse(pris = 4200),
        behandletAv = HendelseAgent.NavAnsatt(NavIdent("A123456")),
        behandletBegrunnelse = "Oppdatert pris",
    )
    val besluttetPayload = PrisinformasjonBesluttetPayload(
        totrinnskontrollId = UUID.fromString("00000000-0000-0000-0000-000000000003"),
        prisinformasjon = EnkeltplassPrisinformasjon.Anskaffelse(pris = 4200),
        behandletAv = HendelseAgent.NavAnsatt(NavIdent("A123456")),
        behandletBegrunnelse = "Oppdatert pris",
        besluttetAv = HendelseAgent.NavAnsatt(NavIdent("B654321")),
        besluttetBegrunnelse = null,
    )

    test("prisinformasjon sendt til godkjenning") {
        val hendelse = PrisinformasjonTilBehandling(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = payload,
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("tilskudd sendt til godkjenning") {
        val hendelse = PrisinformasjonTilBehandling(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = payload.copy(
                prisinformasjon = EnkeltplassPrisinformasjon.Tilskudd(
                    tilskudd = mapOf(Opplaeringtilskudd.Kode.SKOLEPENGER to 12000),
                    tilleggsopplysninger = "Dekker skoleåret",
                ),
            ),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("prisinformasjon uten kostnader sendt til godkjenning") {
        val hendelse = PrisinformasjonTilBehandling(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = payload.copy(
                prisinformasjon = EnkeltplassPrisinformasjon.IngenKostnader("Ingen utgifter"),
            ),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("prisinformasjon godkjent") {
        val hendelse = PrisinformasjonGodkjent(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = besluttetPayload,
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("godkjent tilskudd til opplæring") {
        val hendelse = PrisinformasjonGodkjent(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = besluttetPayload.copy(
                prisinformasjon = EnkeltplassPrisinformasjon.Tilskudd(
                    tilskudd = mapOf(Opplaeringtilskudd.Kode.SKOLEPENGER to 12000),
                    tilleggsopplysninger = "Dekker skoleåret",
                ),
            ),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("godkjent prisinformasjon uten kostnader") {
        val hendelse = PrisinformasjonGodkjent(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = besluttetPayload.copy(
                prisinformasjon = EnkeltplassPrisinformasjon.IngenKostnader(
                    tilleggsopplysninger = "Ingen utgifter",
                ),
            ),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("prisinformasjon godkjent av systemet ved migrering") {
        val hendelse = PrisinformasjonGodkjent(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = besluttetPayload.copy(
                behandletBegrunnelse = "Migrert fra Arena",
                besluttetAv = HendelseAgent.System("Tiltaksadministrasjon"),
            ),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("prisinformasjon satt på vent") {
        val hendelse = PrisinformasjonSattPaVent(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = besluttetPayload.copy(
                besluttetBegrunnelse = "Trenger dokumentasjon",
            ),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("prisinformasjon returnert") {
        val hendelse = PrisinformasjonReturnert(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = besluttetPayload.copy(besluttetAv = HendelseAgent.NavAnsatt(NavIdent("A123456"))),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("prisinformasjon returnert av systemet") {
        val hendelse = PrisinformasjonReturnert(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = besluttetPayload.copy(
                besluttetAv = HendelseAgent.System("Tiltaksadministrasjon"),
                besluttetBegrunnelse = "Kan ikke endre prismodelltype etter at økonomien er godkjent",
            ),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    test("innsending uten begrunnelse") {
        val hendelse = PrisinformasjonTilBehandling(
            hendelseId = hendelseId,
            gjennomforingId = gjennomforingId,
            tidspunkt = tidspunkt,
            payload = payload.copy(behandletBegrunnelse = null),
        )

        assertContract<EnkeltplassHendelseV1>(hendelse)
    }

    listOf(
        "PrisinformasjonGodkjent",
        "PrisinformasjonSattPaVent",
        "PrisinformasjonReturnert",
    ).forEach { type ->
        test("$type avviser null som besluttetAv") {
            val json = """
                {
                  "type": "$type",
                  "hendelseId": "00000000-0000-0000-0000-000000000001",
                  "gjennomforingId": "00000000-0000-0000-0000-000000000002",
                  "tidspunkt": "2026-11-18T12:00:00.123456Z",
                  "payload": {
                    "totrinnskontrollId": "00000000-0000-0000-0000-000000000003",
                    "prisinformasjon": {"type": "Anskaffelse", "pris": 4200},
                    "behandletAv": {"type": "NAV_ANSATT", "navIdent": "A123456"},
                    "behandletBegrunnelse": null,
                    "besluttetAv": null,
                    "besluttetBegrunnelse": null
                  }
                }
            """.trimIndent()

            shouldThrow<SerializationException> {
                Json.decodeFromString<EnkeltplassHendelseV1>(json)
            }
        }
    }

    test("hendelsesagenter avviser arrangør") {
        shouldThrow<SerializationException> {
            Json.decodeFromString<HendelseAgent>("""{"type": "ARRANGOR"}""")
        }
    }

    test("hendelsesagenter krever diskriminator") {
        shouldThrow<SerializationException> {
            Json.decodeFromString<HendelseAgent>("""{"navIdent": "A123456"}""")
        }
    }
})
