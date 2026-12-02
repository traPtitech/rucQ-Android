package jp.trap.rucq.api

import jp.trap.rucq.data.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface SSEEvent {
    data class Open(val status: Int) : SSEEvent
    data class Line(val line: String) : SSEEvent
}

/** 行単位で SSE を流す。ヘッダが 20 秒来ない・既定ネットワークが変わったら切る。 */
class SSEClient(private val url: String) {
    private val client = APIClient.http.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()

    fun stream(): Flow<SSEEvent> = callbackFlow {
        val request = Request.Builder().url(url)
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .build()
        val call = client.newCall(request)
        var headersDone = false
        val token = NetworkMonitor.observeNetworkChange { close(IOException("network changed")) }
        launch {
            delay(20_000)
            if (!headersDone) close(IOException("timed out"))
        }
        launch(Dispatchers.IO) {
            try {
                call.execute().use { res ->
                    headersDone = true
                    send(SSEEvent.Open(res.code))
                    val source = res.body.source()
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        send(SSEEvent.Line(line))
                    }
                }
                close()
            } catch (e: IOException) {
                close(e)
            }
        }
        awaitClose {
            call.cancel()
            NetworkMonitor.remove(token)
        }
    }.flowOn(Dispatchers.IO)
}
