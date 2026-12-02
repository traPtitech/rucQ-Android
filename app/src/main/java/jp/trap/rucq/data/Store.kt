package jp.trap.rucq.data

import jp.trap.rucq.api.APIClient
import jp.trap.rucq.api.APIError
import jp.trap.rucq.api.Activity
import jp.trap.rucq.api.Answer
import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.CampEvent
import jp.trap.rucq.api.Dashboard
import jp.trap.rucq.api.QuestionGroup
import jp.trap.rucq.api.RollCall
import jp.trap.rucq.api.RollCallReaction
import jp.trap.rucq.api.RoomGroup
import jp.trap.rucq.api.RoomStatusLog
import jp.trap.rucq.api.User
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

@Serializable
data class MeState(val registered: Boolean, val dashboard: Dashboard? = null)

object Store {
    val camps: Remote<List<Camp>> = Remote("camps", TTL.medium, serializer()) { APIClient.get("/api/camps") }
    private val registry = mutableMapOf<String, Remote<*>>()

    val publishedCamps: List<Camp>
        get() = (camps.value ?: emptyList()).filter { !it.isDraft }.sortedByDescending { it.startDate }

    val latestCamp: Camp? get() = publishedCamps.firstOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun <T> remote(key: String, ttl: TTL, serializer: KSerializer<T>, fetch: suspend () -> T): Remote<T> =
        registry.getOrPut(key) { Remote(key, ttl, serializer, fetch) } as Remote<T>

    private inline fun <reified T> get(key: String, ttl: TTL, path: String): Remote<T> {
        val s = serializer<T>()
        return remote(key, ttl, s) { APIClient.get(path, s) }
    }

    fun me(campId: Int): Remote<MeState> = remote("camp-$campId-me", TTL.medium, serializer()) {
        try {
            MeState(true, APIClient.get<Dashboard>("/api/camps/$campId/me"))
        } catch (e: APIError) {
            if (e.status == 404) MeState(false, null) else throw e
        }
    }

    fun events(campId: Int): Remote<List<CampEvent>> = get("camp-$campId-events", TTL.medium, "/api/camps/$campId/events")

    fun participants(campId: Int): Remote<List<User>> =
        get("camp-$campId-participants", TTL.medium, "/api/camps/$campId/participants")

    fun questionGroups(campId: Int): Remote<List<QuestionGroup>> =
        get("camp-$campId-question-groups", TTL.medium, "/api/camps/$campId/question-groups")

    fun myAnswers(groupId: Int): Remote<List<Answer>> =
        get("me-question-group-$groupId-answers", TTL.medium, "/api/me/question-groups/$groupId/answers")

    fun questionAnswers(questionId: Int): Remote<List<Answer>> =
        get("question-$questionId-answers", TTL.Always, "/api/questions/$questionId/answers")

    fun roomGroups(campId: Int): Remote<List<RoomGroup>> = get("camp-$campId-room-groups", TTL.short, "/api/camps/$campId/room-groups")

    fun statusLogs(roomId: Int): Remote<List<RoomStatusLog>> = get("room-$roomId-status-logs", TTL.Always, "/api/rooms/$roomId/status-logs")

    fun activities(campId: Int): Remote<List<Activity>> = get("camp-$campId-activities", TTL.short, "/api/camps/$campId/activities")

    fun rollCalls(campId: Int): Remote<List<RollCall>> = get("camp-$campId-roll-calls", TTL.short, "/api/camps/$campId/roll-calls")

    fun reactions(rollCallId: Int): Remote<List<RollCallReaction>> =
        get("roll-call-$rollCallId-reactions", TTL.Always, "/api/roll-calls/$rollCallId/reactions")

    fun isOperable(camp: Camp): Boolean {
        if (latestCamp?.id != camp.id || camp.isEnded()) return false
        return me(camp.id).value?.registered == true
    }

    suspend fun prefetch() {
        val camp = latestCamp ?: return
        if (camp.isEnded()) return
        coroutineScope {
            launch { me(camp.id).load() }
            launch { roomGroups(camp.id).load() }
            launch { rollCalls(camp.id).load() }
            launch { events(camp.id).load() }
            launch { activities(camp.id).load() }
        }
    }
}
