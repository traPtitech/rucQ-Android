package jp.trap.rucq.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import jp.trap.rucq.api.APIClient
import jp.trap.rucq.api.APIError
import jp.trap.rucq.api.Activity
import jp.trap.rucq.api.Answer
import jp.trap.rucq.api.AnswerRequest
import jp.trap.rucq.api.Dashboard
import jp.trap.rucq.api.RollCallReaction
import jp.trap.rucq.api.RoomStatus
import jp.trap.rucq.app.RucQApplication
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import jp.trap.rucq.api.JSON
import kotlin.math.min
import kotlin.math.pow

@Serializable
sealed interface PendingOp {
    val target: String

    @Serializable @SerialName("roomStatus")
    data class RoomStatusOp(val campId: Int, val roomId: Int, val status: RoomStatus) : PendingOp {
        override val target get() = "room-$roomId"
    }

    @Serializable @SerialName("reaction")
    data class Reaction(val campId: Int, val rollCallId: Int, val content: String) : PendingOp {
        override val target get() = "reaction-$rollCallId"
    }

    @Serializable @SerialName("answers")
    data class Answers(val campId: Int, val groupId: Int, val answers: List<AnswerRequest>) : PendingOp {
        override val target get() = "answers-$groupId"
    }

    @Serializable @SerialName("registration")
    data class Registration(val campId: Int, val register: Boolean) : PendingOp {
        override val target get() = "registration-$campId"
    }
}

@Serializable
data class QueueItem(
    val op: PendingOp,
    val attempts: Int = 0,
    val mismatches: Int = 0,
    val notBefore: Long = Long.MIN_VALUE,
)

/** 書き込みを端末に保存して順に送る。失敗の種類ごとに再送・照合・巻き戻しを決める。 */
object SendQueue {
    var items by mutableStateOf<List<QueueItem>>(emptyList())
        private set
    var failureMessage by mutableStateOf<String?>(null)

    private var worker: Job? = null
    private var sleeper: Job? = null
    private const val STORE_KEY = "rucq.sendQueue"
    private val prefs = RucQApplication.context.getSharedPreferences("rucq", Context.MODE_PRIVATE)
    private val listSerializer = ListSerializer(QueueItem.serializer())

    init {
        prefs.getString(STORE_KEY, null)?.let { s ->
            runCatching { JSON.decodeFromString(listSerializer, s) }.getOrNull()?.let { items = it }
        }
        NetworkMonitor.observe { online ->
            if (online) {
                sleeper?.cancel()
                kick()
            }
        }
    }

    private fun persist() {
        prefs.edit { putString(STORE_KEY, JSON.encodeToString(listSerializer, items)) }
    }

    fun pendingRoomStatus(roomId: Int): RoomStatus? =
        items.firstNotNullOfOrNull { (it.op as? PendingOp.RoomStatusOp)?.takeIf { o -> o.roomId == roomId }?.status }

    fun pendingReaction(rollCallId: Int): String? =
        items.firstNotNullOfOrNull { (it.op as? PendingOp.Reaction)?.takeIf { o -> o.rollCallId == rollCallId }?.content }

    fun pendingAnswers(groupId: Int): List<AnswerRequest>? =
        items.firstNotNullOfOrNull { (it.op as? PendingOp.Answers)?.takeIf { o -> o.groupId == groupId }?.answers }

    fun pendingRegistration(campId: Int): Boolean? =
        items.firstNotNullOfOrNull { (it.op as? PendingOp.Registration)?.takeIf { o -> o.campId == campId }?.register }

    fun enqueue(op: PendingOp) {
        applyLocally(op)
        val idx = items.indexOfFirst { it.op.target == op.target }
        items = if (idx >= 0) items.toMutableList().also { it[idx] = QueueItem(op) } else items + QueueItem(op)
        persist()
        sleeper?.cancel()
        kick()
    }

    private fun applyLocally(op: PendingOp) {
        when (op) {
            is PendingOp.RoomStatusOp -> setRoomStatus(op.campId, op.roomId, op.status)
            is PendingOp.Registration -> if (!op.register) Store.me(op.campId).set(MeState(false, null))
            is PendingOp.Reaction -> Store.activities(op.campId).update { list ->
                list.map { if (it.rollCallId == op.rollCallId && it.type == Activity.Kind.RollCallCreated) it.copy(answered = true) else it }
            }
            is PendingOp.Answers -> Store.activities(op.campId).update { list ->
                list.map { if (it.questionGroupId == op.groupId && it.type == Activity.Kind.QuestionCreated) it.copy(needsResponse = false) else it }
            }
        }
    }

    private fun setRoomStatus(campId: Int, roomId: Int, status: RoomStatus) {
        Store.roomGroups(campId).update { groups ->
            groups.map { g -> g.copy(rooms = g.rooms.map { if (it.id == roomId) it.copy(status = status) else it }) }
        }
        Store.me(campId).update { me ->
            val d = me.dashboard
            val room = d?.room
            if (d != null && room != null && room.id == roomId) {
                MeState(me.registered, Dashboard(d.id, d.payment, room.copy(status = status)))
            } else {
                me
            }
        }
    }

    fun kick() {
        if (worker != null || items.isEmpty()) return
        worker = RucQApplication.scope.launch {
            try {
                run()
            } finally {
                worker = null
            }
        }
    }

    private suspend fun run() {
        while (true) {
            val item = items.minByOrNull { it.notBefore } ?: return
            if (!NetworkMonitor.isOnline || Session.needsLogin) return
            val now = System.currentTimeMillis()
            if (item.notBefore > now) {
                val t = RucQApplication.scope.launch { delay(item.notBefore - now) }
                sleeper = t
                t.join()
                sleeper = null
                continue
            }
            val outcome = process(item)
            val idx = items.indexOfFirst { it.op.target == item.op.target }
            if (idx < 0) continue
            val current = items[idx]
            when (outcome) {
                Outcome.Done -> if (current.op == item.op) items = items.filterIndexed { i, _ -> i != idx }
                is Outcome.Retry -> if (current.op == item.op) {
                    val attempts = current.attempts + 1
                    val mismatches = current.mismatches + if (outcome.mismatch) 1 else 0
                    val delayMs = (min(2.0.pow(attempts - 1), 60.0) * 1000).toLong()
                    val notBefore = if (outcome.mismatch) Long.MIN_VALUE else System.currentTimeMillis() + delayMs
                    items = items.toMutableList().also { it[idx] = current.copy(attempts = attempts, mismatches = mismatches, notBefore = notBefore) }
                }
                Outcome.AuthExpired -> {
                    persist()
                    Session.requireLogin()
                    return
                }
                is Outcome.Failed -> if (current.op == item.op) {
                    items = items.filterIndexed { i, _ -> i != idx }
                    failureMessage = outcome.message
                    revert(item.op)
                }
            }
            persist()
        }
    }

    private sealed interface Outcome {
        data object Done : Outcome
        data class Retry(val mismatch: Boolean) : Outcome
        data object AuthExpired : Outcome
        data class Failed(val message: String) : Outcome
    }

    private suspend fun process(item: QueueItem): Outcome = try {
        when (val op = item.op) {
            is PendingOp.RoomStatusOp -> sendRoomStatus(op.campId, op.roomId, op.status)
            is PendingOp.Reaction -> sendReaction(op.rollCallId, op.content, item)
            is PendingOp.Answers -> sendAnswers(op.groupId, op.answers, item)
            is PendingOp.Registration -> sendRegistration(op.campId, op.register, item)
        }
    } catch (e: APIError) {
        classify(e)
    }

    private fun classify(error: APIError): Outcome = when (error) {
        APIError.AuthExpired -> Outcome.AuthExpired
        APIError.Offline, APIError.UnknownDelivery, is APIError.Decoding -> Outcome.Retry(false)
        is APIError.Http ->
            if (error.code >= 500) Outcome.Retry(false)
            else Outcome.Failed(error.message.ifEmpty { "送信に失敗しました（${error.code}）" })
    }

    private suspend fun sendRoomStatus(campId: Int, roomId: Int, status: RoomStatus): Outcome {
        APIClient.noContent("PUT", "/api/rooms/$roomId/status", status, RoomStatus.serializer())
        if (pendingRoomStatus(roomId) == status) setRoomStatus(campId, roomId, status)
        return Outcome.Done
    }

    private val contentBody = MapSerializer(String.serializer(), String.serializer())

    private suspend fun sendReaction(rollCallId: Int, content: String, item: QueueItem): Outcome {
        val me = Session.userId ?: return Outcome.Retry(false)
        val reactions = Store.reactions(rollCallId)
        try {
            val mine = reactions.value?.firstOrNull { it.userId == me }
            if (mine != null) {
                if (mine.content == content) return Outcome.Done
                val r = APIClient.json("PUT", "/api/reactions/${mine.id}", mapOf("content" to content), contentBody, RollCallReaction.serializer())
                upsertReaction(rollCallId, r)
            } else {
                val r = APIClient.json("POST", "/api/roll-calls/$rollCallId/reactions", mapOf("content" to content), contentBody, RollCallReaction.serializer())
                upsertReaction(rollCallId, r)
            }
            return Outcome.Done
        } catch (e: APIError) {
            if (!(e == APIError.UnknownDelivery || e.status == 409)) throw e
            reactions.refresh()
            val list = reactions.value
            if (reactions.phase == Remote.Phase.Failed || list == null) return Outcome.Retry(false)
            if (list.firstOrNull { it.userId == me }?.content == content) return Outcome.Done
            if (item.mismatches >= 1) return Outcome.Failed("点呼の回答を送信できませんでした")
            return Outcome.Retry(true)
        }
    }

    private fun upsertReaction(rollCallId: Int, r: RollCallReaction) {
        val remote = Store.reactions(rollCallId)
        if (remote.value == null) {
            remote.set(listOf(r))
            return
        }
        remote.update { list ->
            val i = list.indexOfFirst { it.id == r.id || it.userId == r.userId }
            if (i >= 0) list.toMutableList().also { it[i] = r } else list + r
        }
    }

    private suspend fun sendAnswers(groupId: Int, answers: List<AnswerRequest>, item: QueueItem): Outcome {
        val mine = Store.myAnswers(groupId)
        if (mine.value == null) mine.refresh()
        val existing = mine.value ?: return Outcome.Retry(false)
        val byQuestion = mutableMapOf<Int, Answer>()
        existing.forEach { byQuestion.putIfAbsent(it.questionId, it) }
        val posts = answers.filter { byQuestion[it.questionId] == null }
        val puts = answers.mapNotNull { req ->
            val a = byQuestion[req.questionId] ?: return@mapNotNull null
            if (a.value == req.value) null else a.id to req
        }
        try {
            if (posts.isNotEmpty()) {
                val created = APIClient.json(
                    "POST", "/api/question-groups/$groupId/answers", posts,
                    ListSerializer(AnswerRequest.serializer()), ListSerializer(Answer.serializer()),
                )
                mine.update { list -> list.filter { a -> created.none { it.questionId == a.questionId } } + created }
            }
            for ((answerId, req) in puts) {
                val updated = APIClient.json("PUT", "/api/answers/$answerId", req, AnswerRequest.serializer(), Answer.serializer())
                mine.update { list ->
                    val i = list.indexOfFirst { it.id == updated.id }
                    if (i >= 0) list.toMutableList().also { it[i] = updated } else list + updated
                }
            }
            return Outcome.Done
        } catch (e: APIError) {
            val needsCheck = e == APIError.UnknownDelivery || e.status == 409 || (e.status == 500 && posts.isNotEmpty())
            if (!needsCheck) throw e
            mine.refresh()
            val now = mine.value
            if (mine.phase == Remote.Phase.Failed || now == null) return Outcome.Retry(false)
            val ok = answers.all { req -> now.firstOrNull { it.questionId == req.questionId }?.value == req.value }
            if (ok) return Outcome.Done
            if (item.mismatches >= 1) return Outcome.Failed("回答を保存できませんでした")
            return Outcome.Retry(true)
        }
    }

    private suspend fun sendRegistration(campId: Int, register: Boolean, item: QueueItem): Outcome {
        val me = Store.me(campId)
        try {
            if (register) {
                APIClient.noContent("POST", "/api/camps/$campId/register")
                me.refresh()
                val groups = Store.questionGroups(campId)
                if (groups.value == null) groups.refresh()
            } else {
                APIClient.noContent("DELETE", "/api/camps/$campId/register")
                me.set(MeState(false, null))
            }
            return Outcome.Done
        } catch (e: APIError) {
            val needsCheck = e == APIError.UnknownDelivery || e.status == 409 || (!register && e.status == 500)
            if (!needsCheck) throw e
            me.refresh()
            val state = me.value
            if (state == null || me.phase == Remote.Phase.Failed) return Outcome.Retry(false)
            if (state.registered == register) return Outcome.Done
            if (item.mismatches >= 1) return Outcome.Failed(if (register) "参加登録できませんでした" else "参加を取り消せませんでした")
            return Outcome.Retry(true)
        }
    }

    private suspend fun revert(op: PendingOp) {
        when (op) {
            is PendingOp.RoomStatusOp -> Store.roomGroups(op.campId).refresh()
            is PendingOp.Reaction -> {
                Store.reactions(op.rollCallId).refresh()
                Store.activities(op.campId).refresh()
            }
            is PendingOp.Answers -> {
                Store.myAnswers(op.groupId).refresh()
                Store.activities(op.campId).refresh()
            }
            is PendingOp.Registration -> Store.me(op.campId).refresh()
        }
    }
}
