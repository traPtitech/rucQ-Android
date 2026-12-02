package jp.trap.rucq.data

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jp.trap.rucq.api.APIError
import jp.trap.rucq.api.JSON
import jp.trap.rucq.app.RucQApplication
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Duration
import java.time.Instant

sealed interface TTL {
    data class Seconds(val seconds: Long) : TTL
    data object Always : TTL

    companion object {
        val short = Seconds(30)
        val medium = Seconds(300)
    }
}

object ResponseCache {
    @Serializable
    private class Entry(val fetchedAt: Long, val data: String)

    private val dir = File(RucQApplication.context.filesDir, "responses").apply { mkdirs() }

    private fun file(key: String) = File(dir, key.replace("/", "_") + ".json")

    @Synchronized
    fun read(key: String): Pair<String, Instant>? = runCatching {
        val e = JSON.decodeFromString(Entry.serializer(), file(key).readText())
        e.data to Instant.ofEpochMilli(e.fetchedAt)
    }.getOrNull()

    @Synchronized
    fun write(key: String, data: String, fetchedAt: Instant) {
        runCatching {
            val f = file(key)
            val tmp = File(dir, f.name + ".tmp")
            tmp.writeText(JSON.encodeToString(Entry.serializer(), Entry(fetchedAt.toEpochMilli(), data)))
            tmp.renameTo(f)
        }
    }
}

/** 1つのGETの結果。ディスクキャッシュから即座に復元し、TTL切れなら取り直す。 */
class Remote<T>(
    val key: String,
    val ttl: TTL,
    private val serializer: KSerializer<T>,
    private val fetcher: suspend () -> T,
) {
    enum class Phase { Idle, Loading, Failed }

    var value by mutableStateOf<T?>(null)
        private set
    var fetchedAt by mutableStateOf<Instant?>(null)
        private set
    var phase by mutableStateOf(Phase.Idle)
        private set
    var lastFetchFailed by mutableStateOf(false)
        private set
    private var inFlight: Deferred<Unit>? = null
    private var writeVersion = 0

    init {
        ResponseCache.read(key)?.let { (data, at) ->
            runCatching { JSON.decodeFromString(serializer, data) }.getOrNull()?.let {
                value = it
                fetchedAt = at
            }
        }
    }

    val isExpired: Boolean
        get() {
            val at = fetchedAt ?: return true
            return when (ttl) {
                is TTL.Seconds -> Duration.between(at, Instant.now()).seconds >= ttl.seconds
                TTL.Always -> true
            }
        }

    suspend fun load(force: Boolean = false, campEnded: Boolean = false) {
        val shouldFetch = when {
            force -> true
            campEnded -> value == null
            else -> isExpired
        }
        if (shouldFetch) refresh()
    }

    suspend fun refresh() {
        inFlight?.let { it.await(); return }
        val task = RucQApplication.scope.async { performFetch() }
        inFlight = task
        try {
            task.await()
        } finally {
            if (inFlight === task) inFlight = null
        }
    }

    private suspend fun performFetch() {
        phase = Phase.Loading
        val version = writeVersion
        try {
            val v = fetcher()
            if (version == writeVersion) store(v, Instant.now()) else Log.d("remote", "discard $key")
            lastFetchFailed = false
            phase = Phase.Idle
        } catch (e: APIError) {
            Log.d("remote", "fetch failed $key $e")
            lastFetchFailed = true
            phase = Phase.Failed
            if (e == APIError.AuthExpired) Session.requireLogin()
        }
    }

    fun set(v: T, fetchedAt: Instant = Instant.now()) {
        writeVersion += 1
        store(v, fetchedAt)
    }

    private fun store(v: T, at: Instant) {
        value = v
        fetchedAt = at
        runCatching { JSON.encodeToString(serializer, v) }.getOrNull()?.let { ResponseCache.write(key, it, at) }
    }

    fun update(transform: (T) -> T) {
        val v = value ?: return
        set(transform(v), fetchedAt ?: Instant.now())
    }

    val showsRetry: Boolean get() = value == null && phase == Phase.Failed
    val showsStale: Boolean get() = value != null && lastFetchFailed
}
