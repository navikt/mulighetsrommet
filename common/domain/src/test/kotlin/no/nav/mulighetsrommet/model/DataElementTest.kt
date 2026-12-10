package no.nav.mulighetsrommet.model

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.string.shouldNotContain

class DataElementTest : FunSpec({
    test("toString på Personalia lekker ikke personopplysninger") {
        val element = DataElement.Personalia("Ola Testperson", "12345678910", null)

        element.toString() shouldNotContain "12345678910"
        element.toString() shouldNotContain "Ola Testperson"
    }
})
