package jp.trap.rucq.features.rooms

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.Room
import jp.trap.rucq.api.RoomStatus
import jp.trap.rucq.api.RoomStatusKind
import jp.trap.rucq.data.PendingOp
import jp.trap.rucq.data.SendQueue
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.Avatar
import jp.trap.rucq.design.CircleIconButton
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.reddit
import jp.trap.rucq.design.roomStatusColor
import jp.trap.rucq.support.DateText
import kotlinx.coroutines.launch

private fun statusLabel(t: RoomStatusKind?) = when (t) {
    RoomStatusKind.Active -> "アクティブ"
    RoomStatusKind.Inactive -> "休憩中"
    null -> "未設定"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomStatusSheet(camp: Camp, room: Room, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val logs = Store.statusLogs(room.id)
    var status by rememberSaveable { mutableStateOf(room.status.type) }
    var word by rememberSaveable { mutableStateOf(room.status.topic) }
    var showHistory by remember { mutableStateOf(false) }
    LaunchedEffect(room.id) { logs.load(campEnded = camp.isEnded()) }

    val tooLong = word.length > 64
    val disabled = tooLong || (status == room.status.type && word == room.status.topic)
    fun close() = scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        CircleIconButton("close", onClick = { close() }, modifier = Modifier.padding(start = 16.dp, top = 14.dp).testTag("closeRoomStatus"))
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(room.name, style = reddit(24, FontWeight.Bold).copy(letterSpacing = 2.4.sp), color = RucQColor.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                room.members.forEach { Avatar(it.id, size = 30.dp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Radio("アクティブ", status == RoomStatusKind.Active, RucQColor.green, Modifier.testTag("radio-active")) { status = RoomStatusKind.Active }
                Radio("休憩中", status == RoomStatusKind.Inactive, RucQColor.red, Modifier.testTag("radio-inactive")) { status = RoomStatusKind.Inactive }
            }
            Box(Modifier.fillMaxWidth()) {
                BasicTextField(
                    word,
                    { word = it },
                    textStyle = mplus(15).copy(color = Color.Black),
                    cursorBrush = SolidColor(Color.Black),
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .border(1.dp, if (tooLong) RucQColor.red else RucQColor.fieldBorder, RoundedCornerShape(6.dp))
                        .padding(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 12.dp)
                        .testTag("roomTopic"),
                )
                Text(
                    "ひとこと",
                    style = mplus(11),
                    color = if (tooLong) RucQColor.red else RucQColor.label,
                    modifier = Modifier.offset(x = 7.dp, y = (-7).dp).background(Color.White).padding(horizontal = 4.dp),
                )
            }
            if (tooLong) {
                Text("ひとことが長すぎます", style = mplus(12), color = RucQColor.red, modifier = Modifier.fillMaxWidth())
            }
            val list = logs.value
            if (!list.isNullOrEmpty()) {
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag("showHistory")
                            .flatClickable { showHistory = !showHistory }
                            .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MDIIcon("history", size = 20.dp)
                        Text("履歴を見る", style = mplus(14, FontWeight.Bold), color = Color.Black, modifier = Modifier.padding(start = 8.dp))
                        Spacer(Modifier.weight(1f))
                        MDIIcon(if (showHistory) "chevron-up" else "chevron-down", size = 22.dp)
                    }
                    AnimatedVisibility(showHistory) {
                        Column {
                            list.forEach { log ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(DateText.historyStamp(log.updatedAt), style = reddit(12, FontWeight.SemiBold), color = RucQColor.gray666)
                                    Box(Modifier.padding(start = 12.dp).size(10.dp).background(roomStatusColor(log.type), CircleShape))
                                    Text(statusLabel(log.type), style = mplus(13, FontWeight.Bold), color = Color.Black, modifier = Modifier.padding(start = 6.dp))
                                    Spacer(Modifier.weight(1f).width(8.dp))
                                    Text(log.topic, style = mplus(13), color = Color.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            Text(
                "更新",
                style = mplus(14, FontWeight.Bold).copy(letterSpacing = 1.4.sp),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("updateRoomStatus")
                    .background(if (disabled) Color(0xFFFFB06B) else RucQColor.primary, RoundedCornerShape(5.dp))
                    .flatClickable(enabled = !disabled) {
                        SendQueue.enqueue(PendingOp.RoomStatusOp(camp.id, room.id, RoomStatus(status, word)))
                        close()
                    }
                    .padding(vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun Radio(label: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.flatClickable(onClick = onClick), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioMark(selected, if (selected) color else RucQColor.gray666, color)
        Text(label, style = mplus(15), color = Color.Black)
    }
}

@Composable
fun RadioMark(selected: Boolean, ring: Color, dot: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(20.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(18.dp).border(2.dp, ring, CircleShape))
        if (selected) Box(Modifier.size(10.dp).background(dot, CircleShape))
    }
}
