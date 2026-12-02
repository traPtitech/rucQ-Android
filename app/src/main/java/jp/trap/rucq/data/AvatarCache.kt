package jp.trap.rucq.data

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import jp.trap.rucq.api.await
import jp.trap.rucq.app.RucQApplication
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** traQ アイコンを 7 日間ディスクに置く。 */
object AvatarCache {
    private val dir = File(RucQApplication.context.cacheDir, "avatars").apply { mkdirs() }
    private val memory = mutableMapOf<String, ImageBitmap>()
    private val inFlight = mutableMapOf<String, Deferred<ImageBitmap?>>()
    private const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private val http = OkHttpClient()

    fun cached(userId: String): ImageBitmap? = memory[userId]

    suspend fun image(userId: String): ImageBitmap? {
        memory[userId]?.let { return it }
        val file = File(dir, userId.map { if (it.isLetterOrDigit() && it.code < 128) "$it" else "%%%02X".format(it.code) }.joinToString(""))
        val (cached, modified) = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(file.path)?.asImageBitmap() to file.lastModified()
        }
        if (cached != null && System.currentTimeMillis() - modified < MAX_AGE_MS) {
            memory[userId] = cached
            return cached
        }
        inFlight[userId]?.let { return it.await() ?: cached }
        val task = RucQApplication.scope.async {
            runCatching {
                val req = Request.Builder().url("https://image-proxy.trap.jp/icon/$userId?width=128&height=128&format=webp").build()
                http.newCall(req).await().use { res ->
                    if (res.code != 200) return@use null
                    val data = withContext(Dispatchers.IO) { res.body.bytes() }
                    val img = BitmapFactory.decodeByteArray(data, 0, data.size)?.asImageBitmap() ?: return@use null
                    withContext(Dispatchers.IO) {
                        val tmp = File(dir, file.name + ".tmp")
                        tmp.writeBytes(data)
                        tmp.renameTo(file)
                    }
                    img
                }
            }.getOrNull()
        }
        inFlight[userId] = task
        val result = task.await()
        inFlight.remove(userId)
        if (result != null) {
            memory[userId] = result
            return result
        }
        if (cached != null) memory[userId] = cached
        return cached
    }
}
