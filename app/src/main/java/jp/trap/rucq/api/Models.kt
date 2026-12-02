package jp.trap.rucq.api

import jp.trap.rucq.support.DateText
import jp.trap.rucq.support.NumberText
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonContentPolymorphicSerializer
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant

@Serializable
data class Camp(
    val id: Int,
    val displayId: String,
    val name: String,
    val guidebook: String,
    val isDraft: Boolean,
    val isRegistrationOpen: Boolean,
    val isPaymentOpen: Boolean,
    val dateStart: String,
    val dateEnd: String,
) {
    val startDate: Instant get() = DateText.jstDate(dateStart)
    val endDate: Instant get() = DateText.jstDate(dateEnd)

    fun isEnded(now: Instant = Instant.now()): Boolean = now.isAfter(DateText.addDaysJST(endDate, 1))
}

@Serializable
data class User(val id: String, val isStaff: Boolean)

@Serializable
data class Payment(val id: Int, val userId: String, val campId: Int, val amount: Int, val amountPaid: Int)

@Serializable
enum class RoomStatusKind { @SerialName("active") Active, @SerialName("inactive") Inactive }

@Serializable
data class RoomStatus(val type: RoomStatusKind? = null, val topic: String)

@Serializable
data class RoomStatusLog(
    val type: RoomStatusKind? = null,
    val topic: String,
    val operatorId: String,
    @Serializable(InstantSerializer::class) val updatedAt: Instant,
)

@Serializable
data class Room(val id: Int, val name: String, val members: List<User>, val status: RoomStatus)

@Serializable
data class RoomGroup(val id: Int, val name: String, val rooms: List<Room>)

@Serializable
data class Dashboard(val id: String, val payment: Payment? = null, val room: Room? = null)

@Serializable
enum class EventColor {
    @SerialName("orange") Orange,
    @SerialName("green") Green,
    @SerialName("red") Red,
    @SerialName("blue") Blue,
    @SerialName("purple") Purple,
    @SerialName("pink") Pink,
}

@Serializable(CampEventSerializer::class)
sealed interface CampEvent {
    val id: Int
    val name: String
    val description: String
    val location: String
    val startTime: Instant
    val endTime: Instant
    val isMoment: Boolean get() = this is MomentEvent
}

@Serializable
data class DurationEvent(
    override val id: Int,
    val type: String = "duration",
    override val name: String,
    override val description: String,
    override val location: String,
    @Serializable(InstantSerializer::class) val timeStart: Instant,
    @Serializable(InstantSerializer::class) val timeEnd: Instant,
    val organizerId: String,
    val displayColor: EventColor,
) : CampEvent {
    override val startTime get() = timeStart
    override val endTime get() = timeEnd
}

@Serializable
data class OfficialEvent(
    override val id: Int,
    val type: String = "official",
    override val name: String,
    override val description: String,
    override val location: String,
    @Serializable(InstantSerializer::class) val timeStart: Instant,
    @Serializable(InstantSerializer::class) val timeEnd: Instant,
) : CampEvent {
    override val startTime get() = timeStart
    override val endTime get() = timeEnd
}

@Serializable
data class MomentEvent(
    override val id: Int,
    val type: String = "moment",
    override val name: String,
    override val description: String,
    override val location: String,
    @Serializable(InstantSerializer::class) val time: Instant,
) : CampEvent {
    override val startTime get() = time
    override val endTime get() = time
}

object CampEventSerializer : JsonContentPolymorphicSerializer<CampEvent>(CampEvent::class) {
    override fun selectDeserializer(element: JsonElement) =
        when (element.jsonObject["type"]?.jsonPrimitive?.content) {
            "duration" -> DurationEvent.serializer()
            "official" -> OfficialEvent.serializer()
            "moment" -> MomentEvent.serializer()
            else -> throw SerializationException("unknown event type")
        }
}

@Serializable
data class DurationEventRequest(
    val type: String = "duration",
    val name: String,
    val description: String,
    val location: String,
    val timeStart: String,
    val timeEnd: String,
    val organizerId: String,
    val displayColor: EventColor,
)

@Serializable
data class QuestionOption(val id: Int, val content: String)

@Serializable
enum class QuestionKind {
    @SerialName("free_text") FreeText,
    @SerialName("free_number") FreeNumber,
    @SerialName("single") Single,
    @SerialName("multiple") Multiple,
}

@Serializable
data class Question(
    val id: Int,
    val type: QuestionKind,
    val title: String,
    val description: String? = null,
    val isPublic: Boolean,
    val isOpen: Boolean,
    val isRequired: Boolean? = null,
    val options: List<QuestionOption>? = null,
)

@Serializable
data class QuestionGroup(
    val id: Int,
    val name: String,
    val description: String? = null,
    val due: String,
    val questions: List<Question>,
)

@Serializable
sealed interface AnswerValue {
    @Serializable @SerialName("text") data class Text(val value: String) : AnswerValue
    @Serializable @SerialName("number") data class Number(val value: Double) : AnswerValue
    @Serializable @SerialName("single") data class Single(val optionId: Int) : AnswerValue
    @Serializable @SerialName("multiple") data class Multiple(val optionIds: List<Int>) : AnswerValue
}

/** 回答の content は数値か文字列。 */
@Serializable(AnswerContentSerializer::class)
sealed interface AnswerContent {
    data class Text(val value: String) : AnswerContent
    data class Number(val value: Double) : AnswerContent
}

object AnswerContentSerializer : KSerializer<AnswerContent> {
    override val descriptor = buildClassSerialDescriptor("AnswerContent")

    override fun deserialize(decoder: Decoder): AnswerContent {
        val p = (decoder as JsonDecoder).decodeJsonElement().jsonPrimitive
        if (!p.isString) p.doubleOrNull?.let { return AnswerContent.Number(it) }
        return AnswerContent.Text(p.content)
    }

    override fun serialize(encoder: Encoder, value: AnswerContent) {
        (encoder as JsonEncoder).encodeJsonElement(
            when (value) {
                is AnswerContent.Text -> JsonPrimitive(value.value)
                is AnswerContent.Number -> jsonNumber(value.value)
            },
        )
    }
}

@Serializable
data class Answer(
    val id: Int,
    val type: QuestionKind,
    val questionId: Int,
    val userId: String,
    val content: AnswerContent? = null,
    val selectedOption: QuestionOption? = null,
    val selectedOptions: List<QuestionOption>? = null,
) {
    val value: AnswerValue?
        get() = when (type) {
            QuestionKind.FreeText -> when (content) {
                is AnswerContent.Text -> AnswerValue.Text(content.value)
                is AnswerContent.Number -> AnswerValue.Text(NumberText.format(content.value))
                null -> null
            }
            QuestionKind.FreeNumber -> (content as? AnswerContent.Number)?.let { AnswerValue.Number(it.value) }
            QuestionKind.Single -> selectedOption?.let { AnswerValue.Single(it.id) }
            QuestionKind.Multiple -> AnswerValue.Multiple((selectedOptions ?: emptyList()).map { it.id })
        }

    val displayContents: List<String>
        get() = when (type) {
            QuestionKind.FreeText -> when (content) {
                is AnswerContent.Text -> listOf(content.value)
                is AnswerContent.Number -> listOf(NumberText.format(content.value))
                null -> emptyList()
            }
            QuestionKind.FreeNumber -> (content as? AnswerContent.Number)?.let { listOf(NumberText.format(it.value)) } ?: emptyList()
            QuestionKind.Single -> selectedOption?.let { listOf(it.content) } ?: emptyList()
            QuestionKind.Multiple -> (selectedOptions ?: emptyList()).map { it.content }
        }
}

@Serializable(AnswerRequestSerializer::class)
data class AnswerRequest(val type: QuestionKind, val questionId: Int, val value: AnswerValue)

object AnswerRequestSerializer : KSerializer<AnswerRequest> {
    override val descriptor = buildClassSerialDescriptor("AnswerRequest")

    override fun serialize(encoder: Encoder, value: AnswerRequest) {
        val obj = buildJsonObject {
            put("type", JSON.encodeToJsonElement(QuestionKind.serializer(), value.type))
            put("questionId", value.questionId)
            when (val v = value.value) {
                is AnswerValue.Text -> put("content", v.value)
                is AnswerValue.Number -> put("content", jsonNumber(v.value))
                is AnswerValue.Single -> put("optionId", v.optionId)
                is AnswerValue.Multiple -> put("optionIds", JSON.encodeToJsonElement(ListSerializer(Int.serializer()), v.optionIds))
            }
        }
        (encoder as JsonEncoder).encodeJsonElement(obj)
    }

    override fun deserialize(decoder: Decoder): AnswerRequest {
        val o: JsonObject = (decoder as JsonDecoder).decodeJsonElement().jsonObject
        val type = JSON.decodeFromJsonElement(QuestionKind.serializer(), o.getValue("type"))
        val value: AnswerValue = when (type) {
            QuestionKind.FreeText -> AnswerValue.Text(o.getValue("content").jsonPrimitive.content)
            QuestionKind.FreeNumber -> AnswerValue.Number(o.getValue("content").jsonPrimitive.double)
            QuestionKind.Single -> AnswerValue.Single(o.getValue("optionId").jsonPrimitive.int)
            QuestionKind.Multiple -> AnswerValue.Multiple(o.getValue("optionIds").jsonArray.map { it.jsonPrimitive.int })
        }
        return AnswerRequest(type, o.getValue("questionId").jsonPrimitive.int, value)
    }
}

@Serializable
data class RollCall(
    val id: Int,
    val name: String,
    val description: String,
    val options: List<String>,
    val subjects: List<String>,
)

@Serializable
data class RollCallReaction(val id: Int, val userId: String, val content: String)

@Serializable
data class RollCallReactionEvent(val type: Kind, val id: Int, val userId: String, val content: String? = null) {
    @Serializable
    enum class Kind { @SerialName("created") Created, @SerialName("updated") Updated, @SerialName("deleted") Deleted }
}

@Serializable
data class Activity(
    val id: Int,
    val type: Kind,
    @Serializable(InstantSerializer::class) val time: Instant,
    val amount: Int? = null,
    val rollCallId: Int? = null,
    val name: String? = null,
    val isSubject: Boolean? = null,
    val answered: Boolean? = null,
    val questionGroupId: Int? = null,
    val due: String? = null,
    val needsResponse: Boolean? = null,
) {
    @Serializable
    enum class Kind {
        @SerialName("room_created") RoomCreated,
        @SerialName("payment_created") PaymentCreated,
        @SerialName("payment_amount_changed") PaymentAmountChanged,
        @SerialName("payment_paid_changed") PaymentPaidChanged,
        @SerialName("roll_call_created") RollCallCreated,
        @SerialName("question_created") QuestionCreated,
    }
}

