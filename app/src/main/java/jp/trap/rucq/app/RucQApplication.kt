package jp.trap.rucq.app

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope

class RucQApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        context = this
    }

    companion object {
        lateinit var context: Context
            private set

        /** アプリ存続中ずっと動く処理（取得・送信キュー・点呼のSSE）用。メインスレッドで動く。 */
        val scope: CoroutineScope = MainScope()
    }
}
