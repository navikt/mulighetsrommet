package no.nav.mulighetsrommet.tasks

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class DbSchedulerKotlinSerializerTest : FunSpec({
    val serializer = DbSchedulerKotlinSerializer()

    test("beholder formatet for vanlig jobbdata") {
        val input = TaskData("verdi")

        serializer.serialize(input)!!.decodeToString() shouldBe """{"value":"verdi"}"""
        serializer.deserialize(TaskData::class.java, """{"value":"verdi"}""".toByteArray()) shouldBe input
    }

    test("serialiserer en konkret undertype gjennom sealed-klassen") {
        val input = ClassInput.Message("verdi")
        val json = """{"type":"Message","value":"verdi"}"""

        serializer.serialize(input)!!.decodeToString() shouldBe json
        serializer.deserialize(ClassInput::class.java, json.toByteArray()) shouldBe input
        serializer.deserialize(ClassInput.Message::class.java, json.toByteArray()) shouldBe input
    }

    test("serialiserer en konkret undertype gjennom sealed-interfacet") {
        val input = InterfaceInput.Number(42)
        val json = """{"type":"Number","value":42}"""

        serializer.serialize(input)!!.decodeToString() shouldBe json
        serializer.deserialize(InterfaceInput::class.java, json.toByteArray()) shouldBe input
    }

    test("håndterer flere nivåer av sealed-klasser") {
        val input = NestedInput.Group.Message("verdi")
        val json = """{"type":"NestedMessage","value":"verdi"}"""

        serializer.serialize(input)!!.decodeToString() shouldBe json
        serializer.deserialize(NestedInput::class.java, json.toByteArray()) shouldBe input
    }

    test("serialiserer object-undertyper med diskriminator") {
        val json = """{"type":"Done"}"""

        serializer.serialize(ClassInput.Done)!!.decodeToString() shouldBe json
        serializer.deserialize(ClassInput::class.java, json.toByteArray()) shouldBe ClassInput.Done
    }

    test("ignorerer sealed-basetyper uten serializer") {
        val input = NonSerializableInput.Message("verdi")

        serializer.serialize(input)!!.decodeToString() shouldBe """{"value":"verdi"}"""
        serializer.deserialize(NonSerializableInput.Message::class.java, """{"value":"verdi"}""".toByteArray()) shouldBe input
    }
})

@Serializable
private data class TaskData(val value: String)

@Serializable
private sealed class ClassInput {
    @Serializable
    @SerialName("Message")
    data class Message(val value: String) : ClassInput()

    @Serializable
    @SerialName("Done")
    data object Done : ClassInput()
}

@Serializable
private sealed interface InterfaceInput {
    @Serializable
    @SerialName("Number")
    data class Number(val value: Int) : InterfaceInput
}

@Serializable
private sealed class NestedInput {
    @Serializable
    sealed class Group : NestedInput() {
        @Serializable
        @SerialName("NestedMessage")
        data class Message(val value: String) : Group()
    }
}

private sealed class NonSerializableInput {
    @Serializable
    data class Message(val value: String) : NonSerializableInput()
}
