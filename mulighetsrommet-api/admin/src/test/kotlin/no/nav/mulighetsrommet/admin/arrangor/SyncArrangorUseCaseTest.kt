package no.nav.mulighetsrommet.admin.arrangor

import arrow.core.left
import arrow.core.right
import io.kotest.assertions.arrow.core.shouldBeLeft
import io.kotest.assertions.arrow.core.shouldBeRight
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import no.nav.mulighetsrommet.admin.enhetsregister.EnhetsregisterError
import no.nav.mulighetsrommet.admin.enhetsregister.EnhetsregisterGateway
import no.nav.mulighetsrommet.admin.enhetsregister.Virksomhet
import no.nav.mulighetsrommet.admin.enhetsregister.VirksomhetOppslag
import no.nav.mulighetsrommet.admin.testing.TestAdminDatabase
import no.nav.mulighetsrommet.api.domain.testing.fixture.ArrangorFixtures
import no.nav.mulighetsrommet.model.Organisasjonsnummer
import java.time.LocalDate

class SyncArrangorUseCaseTest : FunSpec({
    val hovedenhet = Virksomhet.Hovedenhet(
        organisasjonsnummer = ArrangorFixtures.hovedenhet.organisasjonsnummer,
        organisasjonsform = "AS",
        navn = "Testbedriften AS",
    )
    val underenhet = Virksomhet.Underenhet(
        organisasjonsnummer = ArrangorFixtures.underenhet1.organisasjonsnummer,
        organisasjonsform = "BEDR",
        navn = "Underenhet til Testbedriften AS",
        overordnetEnhet = hovedenhet.organisasjonsnummer,
    )
    val slettetHovedenhet = ArrangorFixtures.hovedenhet.oppdaterSlettetDato(LocalDate.of(2020, 1, 1))
    val slettetUnderenhet = underenhet.copy(overordnetEnhet = null, slettetDato = LocalDate.of(2020, 1, 1))

    context("get or sync arrangør fra enhetsregisteret") {
        test("skal synkronisere hovedenhet uten underenheter fra enhetsregisteret til databasen gitt orgnr til hovedenhet") {
            val db = TestAdminDatabase()
            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(hovedenhet.organisasjonsnummer) } answers {
                    VirksomhetOppslag.Funnet(hovedenhet).right()
                }
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangorIfMissing(hovedenhet.organisasjonsnummer)).shouldBeRight().should {
                it.id.shouldNotBeNull()
                it.navn shouldBe "Testbedriften AS"
                it.organisasjonsnummer shouldBe hovedenhet.organisasjonsnummer
            }

            db.repository.arrangor.getByOrganisasjonsnummer(underenhet.organisasjonsnummer).shouldBeNull()
        }

        test("skal synkronisere hovedenhet i tillegg til underenhet fra enhetsregisteret til databasen gitt orgnr til underenhet") {
            val db = TestAdminDatabase()
            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(hovedenhet.organisasjonsnummer) } answers {
                    VirksomhetOppslag.Funnet(hovedenhet).right()
                }
                coEvery { hentVirksomhet(underenhet.organisasjonsnummer) } answers {
                    VirksomhetOppslag.Funnet(underenhet).right()
                }
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangorIfMissing(underenhet.organisasjonsnummer)).shouldBeRight().should {
                it.navn shouldBe "Underenhet til Testbedriften AS"
                it.organisasjonsnummer shouldBe underenhet.organisasjonsnummer
            }

            db.repository.arrangor.getByOrganisasjonsnummer(hovedenhet.organisasjonsnummer).shouldNotBeNull().should {
                it.navn shouldBe "Testbedriften AS"
                it.organisasjonsnummer shouldBe hovedenhet.organisasjonsnummer
            }
        }

        test("skal synkronisere slettet enhet fra enhetsregisteret og til databasen gitt orgnr til enheten") {
            val db = TestAdminDatabase()

            val orgnr = Organisasjonsnummer("100200300")
            val slettetVirksomhet = Virksomhet.Hovedenhet(
                organisasjonsnummer = orgnr,
                organisasjonsform = "AS",
                navn = "Slettet bedrift",
                slettetDato = LocalDate.of(2020, 1, 1),
            )

            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(orgnr) } answers {
                    VirksomhetOppslag.Funnet(slettetVirksomhet).right()
                }
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangorIfMissing(orgnr)).shouldBeRight().should {
                it.navn shouldBe "Slettet bedrift"
                it.organisasjonsnummer shouldBe orgnr
                it.slettetDato shouldBe LocalDate.of(2020, 1, 1)
            }
        }

        test("skal lagre slettetDato når en eksisterende underenhet er slettet i enhetsregisteret") {
            val db = TestAdminDatabase()
            val arrangor = ArrangorFixtures.underenhet1
            val orgnr = arrangor.organisasjonsnummer
            db.repository.arrangor.save(arrangor)

            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(orgnr) } returns VirksomhetOppslag.Funnet(slettetUnderenhet).right()
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangor(orgnr)).shouldBeRight()

            db.repository.arrangor.getByOrganisasjonsnummer(orgnr).shouldNotBeNull().should {
                it.id shouldBe arrangor.id
                it.slettetDato shouldBe LocalDate.of(2020, 1, 1)
            }
        }

        test("skal fjerne lagret slettetDato når enhetsregisteret returnerer en aktiv enhet") {
            val db = TestAdminDatabase()
            db.repository.arrangor.save(slettetHovedenhet)

            val orgnr = hovedenhet.organisasjonsnummer
            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(orgnr) } returns VirksomhetOppslag.Funnet(hovedenhet).right()
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangor(orgnr)).shouldBeRight()

            db.repository.arrangor.getByOrganisasjonsnummer(orgnr).shouldNotBeNull().should {
                it.id shouldBe slettetHovedenhet.id
                it.slettetDato.shouldBeNull()
            }
        }

        test("skal synkronisere slettetDato for enhet fjernet av juridiske årsaker når arrangør eksisterer") {
            val db = TestAdminDatabase()
            val arrangor = ArrangorFixtures.hovedenhet
            db.repository.arrangor.save(arrangor)

            val orgnr = arrangor.organisasjonsnummer
            val slettetDato = LocalDate.of(2020, 1, 1)

            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(orgnr) } answers {
                    VirksomhetOppslag.FjernetAvJuridiskeArsaker(orgnr, slettetDato).right()
                }
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangor(orgnr))
                .shouldBeLeft(SyncArrangorError.FjernetAvJuridiskeArsaker(orgnr, slettetDato))

            db.repository.arrangor.getByOrganisasjonsnummer(orgnr).shouldNotBeNull().should {
                it.navn shouldBe arrangor.navn
                it.organisasjonsnummer shouldBe orgnr
                it.slettetDato shouldBe LocalDate.of(2020, 1, 1)
            }
        }

        test("skal ikke synkronisere enhet fjernet av juridiske årsaker når arrangør ikke eksisterer") {
            val db = TestAdminDatabase()

            val orgnr = Organisasjonsnummer("100200300")
            val slettetDato = LocalDate.of(2020, 1, 1)

            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(orgnr) } answers {
                    VirksomhetOppslag.FjernetAvJuridiskeArsaker(orgnr, slettetDato).right()
                }
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangor(orgnr))
                .shouldBeLeft(SyncArrangorError.FjernetAvJuridiskeArsaker(orgnr, slettetDato))

            db.repository.arrangor.getByOrganisasjonsnummer(orgnr).shouldBeNull()
        }

        test("EnhetsregisterError når enhet ikke finnes") {
            val db = TestAdminDatabase()

            val orgnr = Organisasjonsnummer("123123123")

            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(orgnr) } answers {
                    EnhetsregisterError.IkkeFunnet.left()
                }
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangorIfMissing(orgnr)) shouldBeLeft SyncArrangorError.Enhetsregister(
                EnhetsregisterError.IkkeFunnet,
            )

            db.repository.arrangor.getByOrganisasjonsnummer(orgnr).shouldBeNull()
        }

        test("skal beholde lagret slettetDato når enheten ikke finnes i enhetsregisteret") {
            val db = TestAdminDatabase()
            db.repository.arrangor.save(slettetHovedenhet)

            val orgnr = slettetHovedenhet.organisasjonsnummer
            val enhetsregister = mockk<EnhetsregisterGateway> {
                coEvery { hentVirksomhet(orgnr) } returns EnhetsregisterError.IkkeFunnet.left()
            }
            val syncArrangor = SyncArrangorUseCase(db, enhetsregister)

            syncArrangor.execute(SyncArrangor(orgnr))
                .shouldBeLeft(SyncArrangorError.Enhetsregister(EnhetsregisterError.IkkeFunnet))

            db.repository.arrangor.getByOrganisasjonsnummer(orgnr).shouldNotBeNull().should {
                it.slettetDato shouldBe LocalDate.of(2020, 1, 1)
            }
        }
    }
})
