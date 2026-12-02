package jp.trap.rucq.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jp.trap.rucq.app.RucQApplication
import java.util.UUID

object NetworkMonitor {
    var isOnline by mutableStateOf(true)
        private set

    private val listeners = mutableMapOf<UUID, (Boolean) -> Unit>()
    private val changeListeners = mutableMapOf<UUID, () -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    private var current: Network? = null

    init {
        val cm = RucQApplication.context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        isOnline = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        current = cm.activeNetwork
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                main.post {
                    val switched = current != null && current != network
                    current = network
                    if (switched) changeListeners.values.toList().forEach { it() }
                    set(online)
                }
            }

            override fun onLost(network: Network) {
                main.post {
                    if (current == network) current = null
                    changeListeners.values.toList().forEach { it() }
                    set(false)
                }
            }
        })
    }

    private fun set(online: Boolean) {
        if (isOnline == online) return
        isOnline = online
        listeners.values.toList().forEach { it(online) }
    }

    fun observe(handler: (Boolean) -> Unit): UUID = UUID.randomUUID().also { listeners[it] = handler }

    /** 既定ネットワークが失われた・別のものに切り替わったときに呼ぶ（張りっぱなしの接続を貼り直す用）。 */
    fun observeNetworkChange(handler: () -> Unit): UUID {
        val id = UUID.randomUUID()
        main.post { changeListeners[id] = handler }
        return id
    }

    fun remove(id: UUID) {
        main.post {
            listeners.remove(id)
            changeListeners.remove(id)
        }
    }
}
