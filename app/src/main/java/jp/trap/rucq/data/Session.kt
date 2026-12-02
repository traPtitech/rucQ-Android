package jp.trap.rucq.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import jp.trap.rucq.api.APIClient
import jp.trap.rucq.api.APIError
import jp.trap.rucq.api.User
import jp.trap.rucq.app.RucQApplication

object Session {
    private val prefs = RucQApplication.context.getSharedPreferences("rucq", Context.MODE_PRIVATE)

    var needsLogin by mutableStateOf(false)

    var userId by mutableStateOf(prefs.getString("rucq.userId", null))
        private set

    private fun storeUserId(id: String) {
        userId = id
        prefs.edit { putString("rucq.userId", id) }
    }

    fun requireLogin() {
        needsLogin = true
    }

    suspend fun ensureUserId() {
        if (userId != null) return
        try {
            storeUserId(APIClient.get<User>("/api/me").id)
        } catch (e: APIError) {
            if (e == APIError.AuthExpired) requireLogin()
        }
    }
}
