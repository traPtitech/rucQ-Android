package jp.trap.rucq.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import jp.trap.rucq.data.Remote
import jp.trap.rucq.data.SendQueue
import jp.trap.rucq.data.Session
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.BackgroundPattern
import jp.trap.rucq.design.PatternVariant
import jp.trap.rucq.design.RucQTheme
import jp.trap.rucq.features.camp.CampScreen
import jp.trap.rucq.features.camp.CampTab
import jp.trap.rucq.features.login.LoginScreen
import jp.trap.rucq.features.rollcall.RollCallScreen
import jp.trap.rucq.features.top.TopScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable private data object Splash : NavKey
@Serializable private data object Top : NavKey
@Serializable private data class CampRoute(val campId: Int, val tab: CampTab) : NavKey
@Serializable private data class RollCallRoute(val campId: Int, val rollCallId: Int) : NavKey

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { RucQTheme { Root() } }
    }
}

@Composable
private fun Root() {
    val backStack = rememberNavBackStack(Splash)
    var cameBack by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun decideRoute() {
        if (Store.camps.value == null && Store.camps.phase != Remote.Phase.Failed) return
        val current = backStack.last()
        val campId = (current as? CampRoute)?.campId ?: (current as? RollCallRoute)?.campId
        val stale = campId != null && Store.camps.value?.none { it.id == campId } != false
        if (current != Splash && current != Top && !stale) return
        val latest = Store.latestCamp
        when {
            !cameBack && latest != null && !latest.isEnded() -> backStack.replaceAll(CampRoute(latest.id, CampTab.Guide))
            current == Splash || stale -> backStack.replaceAll(Top)
        }
    }

    suspend fun bootstrap() {
        decideRoute()
        Session.ensureUserId()
        Store.camps.load()
        Store.latestCamp?.let { Store.me(it.id).load() }
        decideRoute()
        SendQueue.kick()
    }

    LaunchedEffect(Unit) { bootstrap() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!resumed) {
            resumed = true
            return@LifecycleEventEffect
        }
        SendQueue.kick()
        scope.launch { Store.prefetch() }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        popTransitionSpec = { fadeIn() togetherWith fadeOut() },
        predictivePopTransitionSpec = { _ -> fadeIn() togetherWith fadeOut() },
        entryProvider = entryProvider {
            entry<Splash> { BackgroundPattern(PatternVariant.Primary) }
            entry<Top> {
                TopScreen(
                    onOpen = { camp -> backStack.add(CampRoute(camp.id, CampTab.User)) },
                    onRetry = { scope.launch { bootstrap() } },
                )
            }
            entry<CampRoute> { key ->
                val camp = Store.camps.value?.firstOrNull { it.id == key.campId }
                if (camp == null) {
                    BackgroundPattern(PatternVariant.Light)
                } else {
                    val backToTop = {
                        cameBack = true
                        backStack.replaceAll(Top)
                    }
                    BackHandler(onBack = backToTop)
                    CampScreen(
                        camp,
                        key.tab,
                        onBackToTop = backToTop,
                        onOpenRollCall = { backStack.add(RollCallRoute(camp.id, it)) },
                    )
                }
            }
            entry<RollCallRoute> { key ->
                val camp = Store.camps.value?.firstOrNull { it.id == key.campId }
                if (camp == null) {
                    BackgroundPattern(PatternVariant.Light)
                } else {
                    RollCallScreen(camp, key.rollCallId) { backStack.removeLastOrNull() }
                }
            }
        },
    )

    if (Session.needsLogin) {
        LoginScreen {
            Session.needsLogin = false
            SendQueue.kick()
            scope.launch { bootstrap() }
        }
    }

    SendQueue.failureMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { SendQueue.failureMessage = null },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { SendQueue.failureMessage = null }) { Text("OK") } },
        )
    }
}

private fun NavBackStack<NavKey>.replaceAll(key: NavKey) {
    clear()
    add(key)
}
