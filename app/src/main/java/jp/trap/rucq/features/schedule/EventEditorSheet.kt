package jp.trap.rucq.features.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.api.APIClient
import jp.trap.rucq.api.APIError
import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.CampEvent
import jp.trap.rucq.api.DurationEvent
import jp.trap.rucq.api.DurationEventRequest
import jp.trap.rucq.api.EventColor
import jp.trap.rucq.data.Session
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.CircleIconButton
import jp.trap.rucq.design.ProminentIconButton
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.UnderlinedField
import jp.trap.rucq.design.color
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.markdown.MarkdownEditor
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.reddit
import jp.trap.rucq.support.DateText
import kotlinx.coroutines.launch
import java.time.Instant

private enum class EditorTab { Settings, Description }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditorSheet(camp: Camp, event: DurationEvent?, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(EditorTab.Settings) }
    var name by rememberSaveable { mutableStateOf(event?.name ?: "") }
    var location by rememberSaveable { mutableStateOf(event?.location ?: "") }
    var color by rememberSaveable { mutableStateOf(event?.displayColor ?: EventColor.entries.random()) }
    var organizerId by rememberSaveable { mutableStateOf(event?.organizerId ?: Session.userId ?: "") }
    var dayNum by rememberSaveable { mutableIntStateOf(event?.let { DateText.daysBetweenJST(camp.startDate, it.timeStart) } ?: 0) }
    var startMinute by rememberSaveable { mutableStateOf(event?.let { minuteOfDay(it.timeStart) }) }
    var endMinute by rememberSaveable { mutableStateOf(event?.let { minuteOfDay(it.timeEnd) }) }
    var description by rememberSaveable { mutableStateOf(event?.description ?: "") }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val participants = Store.participants(camp.id)
    LaunchedEffect(camp.id) { participants.load() }

    val s = startMinute
    val e = endMinute
    val isValid = name.isNotEmpty() && location.isNotEmpty() && organizerId.isNotEmpty() && s != null && e != null && s < e
    val days = remember(camp) {
        val result = mutableListOf<String>()
        var d = camp.startDate
        while (!d.isAfter(camp.endDate)) {
            result += "${result.size + 1}日目 (${DateText.dayNoPad(d)})"
            d = DateText.addDaysJST(d, 1)
        }
        result
    }
    val organizerCandidates = (participants.value?.map { it.id } ?: emptyList()).let { ids ->
        if (organizerId.isNotEmpty() && organizerId !in ids) listOf(organizerId) + ids else ids
    }

    fun close() = scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }

    fun handle(error: Throwable, message: String) {
        if (error == APIError.AuthExpired) Session.requireLogin() else errorMessage = message
    }

    fun date(minute: Int): Instant = DateText.addDaysJST(camp.startDate, dayNum.toLong()).plusSeconds(minute * 60L)

    fun save() {
        val start = startMinute ?: return
        val end = endMinute ?: return
        sending = true
        scope.launch {
            val body = DurationEventRequest(
                name = name, description = description, location = location,
                timeStart = DateText.isoJST(date(start)), timeEnd = DateText.isoJST(date(end)),
                organizerId = organizerId, displayColor = color,
            )
            val remote = Store.events(camp.id)
            try {
                if (event != null) {
                    val updated: CampEvent = APIClient.json("PUT", "/api/events/${event.id}", body)
                    remote.update { list -> list.map { if (it.id == updated.id) updated else it } }
                } else {
                    val created: CampEvent = APIClient.json("POST", "/api/camps/${camp.id}/events", body)
                    if (remote.value == null) remote.set(listOf(created)) else remote.update { it + created }
                }
                close()
            } catch (t: Throwable) {
                handle(t, if (event == null) "イベントの作成に失敗しました" else "イベントの更新に失敗しました")
            } finally {
                sending = false
            }
        }
    }

    fun deleteEvent() {
        val target = event ?: return
        scope.launch {
            try {
                APIClient.noContent("DELETE", "/api/events/${target.id}")
                Store.events(camp.id).update { list -> list.filter { it.id != target.id } }
                close()
            } catch (t: Throwable) {
                handle(t, "イベントの削除に失敗しました")
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        Column(Modifier.fillMaxHeight()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton("close", onClick = { close() }, modifier = Modifier.testTag("closeEditor"))
                Spacer(Modifier.weight(1f))
                ProminentIconButton("check", onClick = { save() }, color = color.color, enabled = isValid && !sending, modifier = Modifier.testTag("saveEvent"))
            }
            Row {
                TabButton("設 定", tab == EditorTab.Settings, color.color, Modifier.weight(1f)) { tab = EditorTab.Settings }
                TabButton("概 要", tab == EditorTab.Description, color.color, Modifier.weight(1f)) { tab = EditorTab.Description }
            }
            when (tab) {
                EditorTab.Settings -> Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    UnderlinedField("タイトル", hasValue = true) {
                        PlainField(name, { name = it }, Modifier.testTag("eventTitle"))
                    }
                    UnderlinedField("場所", hasValue = true, icon = "map-marker-outline") {
                        PlainField(location, { location = it }, Modifier.testTag("eventLocation"))
                    }
                    MenuField("開催日", "calendar-blank", days.getOrElse(dayNum) { "" }, days) { dayNum = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                        TimeField("開始時刻", startMinute, Modifier.weight(1f).testTag("startTime")) { pickingStart = true }
                        TimeField("終了時刻", endMinute, Modifier.weight(1f).testTag("endTime")) { pickingStart = false }
                    }
                    MenuField("主催者", "crown-outline", organizerId, organizerCandidates) { organizerId = organizerCandidates[it] }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                        EventColor.entries.forEachIndexed { i, c ->
                            val selected = color == c
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .background(if (selected) c.color else c.color.copy(alpha = 0.15f), CircleShape)
                                    .flatClickable { color = c },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${i + 1}", style = reddit(13, FontWeight.Bold), color = if (selected) Color.White else c.color)
                            }
                        }
                    }
                    if (event != null) {
                        Text(
                            "イベントを削除する",
                            style = mplus(14),
                            color = RucQColor.red,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().testTag("deleteEvent").flatClickable { confirmDelete = true },
                        )
                    }
                }
                EditorTab.Description -> MarkdownEditor(description, { description = it }, color.color)
            }
        }
    }

    pickingStart?.let { isStart ->
        val initial = (if (isStart) startMinute else endMinute)
            ?: if (isStart) endMinute?.let { maxOf(it - 60, 0) } ?: (12 * 60) else startMinute?.let { minOf(it + 60, 23 * 60 + 59) } ?: (13 * 60)
        TimePickerSheet(
            title = if (isStart) "開始時刻を設定" else "終了時刻を設定",
            color = color.color,
            minute = initial,
            onDismiss = { pickingStart = null },
        ) { value -> if (isStart) startMinute = value else endMinute = value }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("イベントを削除") },
            text = { Text("続行しますか？ この操作は取り消せません") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("戻る") } },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    deleteEvent()
                }) { Text("削除", color = RucQColor.danger) }
            },
        )
    }
    errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { errorMessage = null },
            title = { Text(message) },
            confirmButton = { TextButton(onClick = { errorMessage = null }) { Text("OK") } },
        )
    }
}

private fun minuteOfDay(t: Instant): Int = t.atZone(DateText.jst).let { it.hour * 60 + it.minute }

@Composable
private fun TabButton(title: String, selected: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.flatClickable(onClick = onClick), contentAlignment = Alignment.BottomCenter) {
        Text(
            title,
            style = mplus(13, FontWeight.Bold).copy(letterSpacing = 3.9.sp),
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp),
        )
        if (selected) Box(Modifier.fillMaxWidth().height(2.dp).background(color))
    }
}

@Composable
private fun PlainField(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    BasicTextField(
        value, onChange,
        singleLine = true,
        textStyle = mplus(16).copy(color = Color.Black),
        cursorBrush = SolidColor(Color.Black),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun MenuField(label: String, icon: String, value: String, options: List<String>, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        UnderlinedField(label, hasValue = true, icon = icon, showsChevron = true, modifier = Modifier.flatClickable { open = true }) {
            Text(value, style = mplus(16), color = Color.Black, modifier = Modifier.weight(1f))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, option ->
                DropdownMenuItem(text = { Text(option, style = mplus(16)) }, onClick = {
                    open = false
                    onSelect(i)
                })
            }
        }
    }
}

@Composable
private fun TimeField(label: String, minute: Int?, modifier: Modifier, onClick: () -> Unit) {
    UnderlinedField(label, hasValue = minute != null, icon = "clock-outline", modifier = modifier.flatClickable(onClick = onClick)) {
        Text(minute?.let { "%02d:%02d".format(it / 60, it % 60) } ?: "", style = mplus(16), color = Color.Black)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerSheet(title: String, color: Color, minute: Int, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    val sheet: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val state = rememberTimePickerState(minute / 60, minute % 60, is24Hour = true)
    fun close() = scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        Column(Modifier.padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton("close", onClick = { close() })
                Text(title, style = mplus(16, FontWeight.Bold), color = Color.Black)
                Spacer(Modifier.weight(1f))
                ProminentIconButton("check", onClick = {
                    onDone(state.hour * 60 + state.minute)
                    close()
                }, color = color, modifier = Modifier.testTag("confirmTime"))
            }
            TimePicker(
                state,
                colors = TimePickerDefaults.colors(
                    selectorColor = color,
                    timeSelectorSelectedContainerColor = color.copy(alpha = 0.15f),
                    timeSelectorSelectedContentColor = color,
                ),
            )
        }
    }
}
