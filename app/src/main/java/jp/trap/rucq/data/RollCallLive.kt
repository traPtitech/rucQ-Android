package jp.trap.rucq.data

import android.util.Log
import jp.trap.rucq.api.APIClient
import jp.trap.rucq.api.JSON
import jp.trap.rucq.api.RollCallReaction
import jp.trap.rucq.api.RollCallReactionEvent
import jp.trap.rucq.api.SSEClient
import jp.trap.rucq.api.SSEEvent
import jp.trap.rucq.app.RucQApplication
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.pow

/**
 * 点呼の反応を SSE で受ける。接続直後のイベントは貯めておき、GET で揃えてから適用する。
 * ping が 45 秒途絶えたら貼り直し、3 回続けて失敗したら 60 秒間は 15 秒ごとの GET に切り替える。
 */
class RollCallLive(val rollCallId: Int) {
    val remote: Remote<List<RollCallReaction>> = Store.reactions(rollCallId)

    private var loop: Job? = null
    private var sleeper: Job? = null
    private var networkToken: UUID? = null
    private var buffering = true
    private var buffer = mutableListOf<RollCallReactionEvent>()

    val reactions: List<RollCallReaction> get() = remote.value ?: emptyList()

    fun start(campEnded: Boolean) {
        if (campEnded) {
            RucQApplication.scope.launch { remote.load(campEnded = true) }
            return
        }
        if (loop != null) {
            wake()
            return
        }
        networkToken = NetworkMonitor.observe { online -> if (online) wake() }
        loop = RucQApplication.scope.launch { runLoop() }
    }

    fun stop() {
        loop?.cancel()
        loop = null
        sleeper?.cancel()
        networkToken?.let { NetworkMonitor.remove(it) }
        networkToken = null
    }

    private fun wake() {
        sleeper?.cancel()
    }

    private suspend fun sleep(seconds: Double) {
        val t = RucQApplication.scope.launch { delay((seconds * 1000).toLong()) }
        sleeper = t
        t.join()
        if (sleeper === t) sleeper = null
    }

    private suspend fun runLoop() {
        var failures = 0
        while (coroutineContext.isActive) {
            if (!NetworkMonitor.isOnline) {
                sleep(3600.0)
                failures = 0
                continue
            }
            if (failures >= 3) {
                val until = System.currentTimeMillis() + 60_000
                while (System.currentTimeMillis() < until && coroutineContext.isActive && NetworkMonitor.isOnline) {
                    remote.refresh()
                    sleep(15.0)
                }
                if (!coroutineContext.isActive) return
                failures = 2
            }
            Log.d("rollcall", "connect failures=$failures")
            val becameLive = runStream()
            if (!coroutineContext.isActive) return
            failures = if (becameLive) 1 else failures + 1
            if (failures < 3) sleep(min(2.0.pow(failures - 1), 30.0))
        }
    }

    private suspend fun runStream(): Boolean = coroutineScope {
        buffering = true
        buffer = mutableListOf()
        var last = System.currentTimeMillis()
        var sawPing = false
        val opened = CompletableDeferred<Int?>()
        val reader = launch {
            try {
                SSEClient(APIClient.url("/api/roll-calls/$rollCallId/reactions/stream")).stream().collect { ev ->
                    when (ev) {
                        is SSEEvent.Open -> opened.complete(ev.status)
                        is SSEEvent.Line -> {
                            last = System.currentTimeMillis()
                            if (ev.line.startsWith(":")) sawPing = true
                            if (!ev.line.startsWith("data:")) return@collect
                            val payload = ev.line.drop(5).trim()
                            val parsed = runCatching { JSON.decodeFromString(RollCallReactionEvent.serializer(), payload) }.getOrNull()
                                ?: return@collect
                            receive(parsed)
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.d("rollcall", "stream error $e")
            }
            opened.complete(null)
        }
        val status = opened.await()
        if (status != 200) {
            if (status != null && (status == 401 || status in 300..399)) Session.requireLogin()
            reader.cancel()
            return@coroutineScope false
        }
        remote.refresh()
        if (remote.phase == Remote.Phase.Failed || !isActive) {
            reader.cancel()
            return@coroutineScope false
        }
        buffering = false
        val pending = buffer
        buffer = mutableListOf()
        pending.forEach { apply(it) }
        Log.d("rollcall", "live count=${remote.value?.size ?: -1}")

        val watchdog = launch {
            while (isActive) {
                delay(5_000)
                if (sawPing && System.currentTimeMillis() - last > 45_000) break
            }
        }
        select {
            reader.onJoin {}
            watchdog.onJoin {}
        }
        reader.cancel()
        watchdog.cancel()
        true
    }

    private fun receive(ev: RollCallReactionEvent) {
        if (buffering) buffer.add(ev) else apply(ev)
    }

    private fun apply(ev: RollCallReactionEvent) {
        if (remote.value == null) remote.set(emptyList())
        remote.update { list ->
            when (ev.type) {
                RollCallReactionEvent.Kind.Created -> {
                    val entry = RollCallReaction(ev.id, ev.userId, ev.content ?: "")
                    val i = list.indexOfFirst { it.userId == ev.userId }
                    if (i >= 0) list.toMutableList().also { it[i] = entry } else list + entry
                }
                RollCallReactionEvent.Kind.Updated -> {
                    val i = list.indexOfFirst { it.id == ev.id }
                    if (i >= 0) list.toMutableList().also { it[i] = RollCallReaction(ev.id, ev.userId, ev.content ?: "") } else list
                }
                RollCallReactionEvent.Kind.Deleted -> list.filter { it.id != ev.id }
            }
        }
    }
}
