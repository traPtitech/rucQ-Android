package jp.trap.rucq.features.camp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import jp.trap.rucq.api.Camp
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.BackgroundPattern
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.NavHeader
import jp.trap.rucq.design.PatternVariant
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.TopBarScaffold
import jp.trap.rucq.features.activities.ActivitiesScreen
import jp.trap.rucq.features.guidebook.GuidebookScreen
import jp.trap.rucq.features.rooms.RoomsScreen
import jp.trap.rucq.features.schedule.ScheduleScreen
import jp.trap.rucq.features.userinfo.UserInfoScreen
import kotlinx.serialization.Serializable

@Serializable
enum class CampTab(val title: String, val label: String, val icon: String) {
    Guide("合宿のしおり", "Guide", "book-open-blank-variant"),
    Schedule("スケジュール", "Schedule", "clock"),
    Room("部屋情報", "Room", "view-grid"),
    Activity("アクティビティ", "Activity", "email"),
    User("ユーザー情報", "User", "account-circle"),
}

@Composable
fun CampScreen(camp: Camp, initialTab: CampTab, onBackToTop: () -> Unit, onOpenRollCall: (Int) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    val pages = rememberSaveableStateHolder()
    LaunchedEffect(camp.id) { Store.me(camp.id).load(campEnded = camp.isEnded()) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            BackgroundPattern(PatternVariant.Light)
            TopBarScaffold(bar = {
                Box(Modifier.statusBarsPadding()) { NavHeader(tab.title, camp.isEnded(), onBackToTop) }
            }) {
                pages.SaveableStateProvider(tab) {
                    when (tab) {
                        CampTab.Guide -> GuidebookScreen(camp)
                        CampTab.Schedule -> ScheduleScreen(camp)
                        CampTab.Room -> RoomsScreen(camp)
                        CampTab.Activity -> ActivitiesScreen(camp, onOpenRollCall)
                        CampTab.User -> UserInfoScreen(camp)
                    }
                }
            }
        }
        NavigationBar(containerColor = Color.White) {
            CampTab.entries.forEach { t ->
                val selected = t == tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { tab = t },
                    icon = {
                        MDIIcon(
                            if (selected) t.icon else "${t.icon}-outline",
                            color = if (selected) RucQColor.tabTint else RucQColor.secondary,
                        )
                    },
                    label = { Text(t.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = RucQColor.tabTint,
                        unselectedTextColor = RucQColor.secondary,
                        indicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.testTag("tab-${t.name}"),
                )
            }
        }
    }
}
