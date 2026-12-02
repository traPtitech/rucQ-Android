package jp.trap.rucq.features.rooms

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.Room
import jp.trap.rucq.data.SendQueue
import jp.trap.rucq.data.Session
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.Avatar
import jp.trap.rucq.design.EmptyStateView
import jp.trap.rucq.design.FlowLayout
import jp.trap.rucq.design.LoadingWithText
import jp.trap.rucq.design.RetryView
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.StaleBadge
import jp.trap.rucq.design.cardShadow
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.reddit
import jp.trap.rucq.design.roomStatusColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 送信待ちの状態があれば、それを反映した部屋。 */
private fun displayed(room: Room): Room =
    SendQueue.pendingRoomStatus(room.id)?.let { room.copy(status = it) } ?: room

@Composable
fun RoomsScreen(camp: Camp) {
    val remote = Store.roomGroups(camp.id)
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Room?>(null) }
    LaunchedEffect(camp.id) {
        remote.load(campEnded = camp.isEnded())
        if (camp.isEnded()) return@LaunchedEffect
        while (true) {
            delay(30_000)
            remote.load()
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                remote.load(force = true)
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (remote.showsStale) StaleBadge(remote.fetchedAt)
            val groups = remote.value
            when {
                remote.showsRetry -> RetryView { scope.launch { remote.load(force = true) } }
                groups != null -> {
                    if (groups.isEmpty()) EmptyStateView("view-grid", "${camp.name}の部屋割は未定です")
                    groups.forEach { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(group.name, style = mplus(15, FontWeight.Bold), color = Color.Black)
                                Box(Modifier.size(240.dp, 1.dp).background(Color.Black))
                            }
                            val cols = group.rooms.size.coerceIn(1, 2)
                            group.rooms.chunked(cols).forEach { row ->
                                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    row.forEach { room ->
                                        RoomCard(
                                            displayed(room),
                                            Modifier.weight(1f).fillMaxHeight().testTag("room-${room.name}").flatClickable { selected = room },
                                        )
                                    }
                                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                else -> LoadingWithText("部屋割を読み込み中…")
            }
        }
    }

    selected?.let { room -> RoomStatusSheet(camp, displayed(room), onDismiss = { selected = null }) }
}

@Composable
private fun RoomCard(room: Room, modifier: Modifier) {
    val me = Session.userId ?: ""
    val isMine = room.members.any { it.id == me }
    val ids = room.members.map { it.id }.let { all -> if (isMine) listOf(me) + all.filter { it != me } else all }
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier
            .cardShadow(shape)
            .background(if (isMine) RucQColor.primary else RucQColor.primaryLight, shape)
            .padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            room.name,
            style = reddit(20, FontWeight.Bold).copy(letterSpacing = 2.sp),
            color = if (isMine) Color.White else RucQColor.primary,
        )
        Spacer(Modifier.weight(1f))
        FlowLayout(7.dp, Modifier.fillMaxWidth(), centered = true) {
            ids.forEach { Avatar(it, size = 26.dp, border = if (isMine && it == me) Color.White else null) }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(1.dp).background(if (isMine) Color.White else RucQColor.primary))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .border(1.5.dp, Color.White, CircleShape)
                    .padding(1.5.dp)
                    .background(roomStatusColor(room.status.type), CircleShape),
            )
            Text(
                room.status.topic.ifEmpty { "未設定" },
                style = mplus(11, FontWeight.Bold),
                color = if (isMine) Color.White else Color.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(IntrinsicSize.Max),
            )
        }
    }
}
