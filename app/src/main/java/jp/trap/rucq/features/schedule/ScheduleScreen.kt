package jp.trap.rucq.features.schedule

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.CampEvent
import jp.trap.rucq.api.DurationEvent
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.LoadingWithText
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.RetryView
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.StaleBadge
import jp.trap.rucq.design.color
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.reddit
import jp.trap.rucq.support.DateText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** 編集シートの対象。event が null なら新規作成。 */
private data class EditorTarget(val event: DurationEvent?)

@Composable
fun ScheduleScreen(camp: Camp) {
    val remote = Store.events(camp.id)
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<CampEvent?>(null) }
    var editing by remember { mutableStateOf<EditorTarget?>(null) }
    LaunchedEffect(camp.id) { remote.load(campEnded = camp.isEnded()) }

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
                .padding(start = 10.dp, end = 16.dp, top = 4.dp),
        ) {
            if (remote.showsStale) StaleBadge(remote.fetchedAt)
            if (Store.isOperable(camp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .testTag("newEvent")
                        .flatClickable { editing = EditorTarget(null) }
                        .padding(top = 8.dp, bottom = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MDIIcon("plus", size = 56.dp)
                    Text("新規イベント作成", style = mplus(14, FontWeight.Bold), color = Color.Black)
                }
            }
            val events = remote.value
            when {
                remote.showsRetry -> RetryView { scope.launch { remote.load(force = true) } }
                events != null -> {
                    val days = remember(events, camp) { EventLayout.layout(events, camp) }
                    days.forEachIndexed { i, day ->
                        Column(Modifier.padding(bottom = 24.dp)) {
                            Text(
                                "Day ${i + 1} - ${DateText.dayNoPad(day.date)}",
                                style = reddit(22, FontWeight.Bold),
                                color = Color.Black,
                                modifier = Modifier.padding(bottom = 14.dp),
                            )
                            day.groups.forEachIndexed { g, group ->
                                val next = day.groups.drop(g + 1).asSequence().flatMap { it.rows }.map { it.time }
                                    .firstOrNull { t -> group.rows.all { t.isAfter(it.time) } }
                                EventGroupView(group, next) { detail = it }
                            }
                        }
                    }
                }
                else -> LoadingWithText("スケジュールを読み込み中…")
            }
        }
    }

    detail?.let { event ->
        EventDetailSheet(
            event = event,
            canEdit = Store.isOperable(camp),
            onDismiss = { detail = null },
            onEdit = {
                if (event is DurationEvent) {
                    detail = null
                    scope.launch {
                        delay(350)
                        editing = EditorTarget(event)
                    }
                }
            },
        )
    }
    editing?.let { target ->
        EventEditorSheet(camp, target.event, onDismiss = { editing = null })
    }
}

private val LABEL_WIDTH = 40.dp
private val BLOCK_INSET = 46.dp

private fun rowHeights(group: EventGroup, nextTime: Instant?): List<Dp> = group.rows.mapIndexed { i, row ->
    val covered = row.events.any { it != null && !it.isMoment }
    val next = group.rows.drop(i + 1).firstOrNull { it.time.isAfter(row.time) }?.time ?: nextTime
    val proportional = if (covered && next != null) {
        maxOf(74f, Duration.between(row.time, next).seconds / 3600f * 64f + 10f)
    } else {
        0f
    }
    when (row.stampAlign) {
        GridRow.StampAlign.None -> maxOf(8f, proportional)
        GridRow.StampAlign.Center -> maxOf(20f, proportional)
        GridRow.StampAlign.Start -> if (covered) proportional else 20f
    }.dp
}

@Composable
private fun EventGroupView(group: EventGroup, nextTime: Instant?, onSelect: (CampEvent) -> Unit) {
    val heights = rowHeights(group, nextTime)
    val tops = heights.runningFold(0.dp) { acc, h -> acc + h }
    BoxWithConstraints(Modifier.fillMaxWidth().height(tops.last())) {
        val width = maxWidth
        val cols = maxOf(group.columns, 1)
        val colWidth = (width - BLOCK_INSET - 4.dp * (cols - 1)) / cols
        group.rows.forEachIndexed { i, row ->
            when (row.stampAlign) {
                GridRow.StampAlign.None -> Unit
                GridRow.StampAlign.Start -> Row(
                    Modifier.offset(y = tops[i] - 8.dp).width(width).height(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimeLabel(row.time)
                    Canvas(Modifier.weight(1f).height(1.dp)) {
                        drawLine(
                            RucQColor.line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
                        )
                    }
                }
                GridRow.StampAlign.Center -> {
                    val moment = row.events.firstOrNull()
                    if (moment != null && moment.isMoment) {
                        Row(
                            Modifier.offset(y = tops[i]).width(width).height(heights[i]),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TimeLabel(row.time)
                            Text(
                                moment.name,
                                style = mplus(13, FontWeight.Medium),
                                color = Color.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.flatClickable { onSelect(moment) },
                            )
                        }
                    }
                }
            }
        }
        group.durationEvents.forEach { pos ->
            val y = tops[pos.startRow] + 9.dp
            val h = maxOf(tops[pos.endRow] - tops[pos.startRow] - 18.dp, 40.dp)
            EventBlock(
                pos.event,
                Modifier
                    .offset(x = BLOCK_INSET + (colWidth + 4.dp) * pos.column, y = y)
                    .size(colWidth, h)
                    .flatClickable { onSelect(pos.event) },
            )
        }
    }
}

@Composable
private fun TimeLabel(time: Instant) {
    Text(DateText.timeNoPad(time), style = reddit(12, FontWeight.Bold), color = Color.Black, modifier = Modifier.width(LABEL_WIDTH))
}

@Composable
fun EventBlock(event: CampEvent, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier
            .dropShadow(shape, Shadow(1.5.dp, Color.Black.copy(alpha = 0.2f), offset = DpOffset(0.dp, 1.dp)))
            .background(event.color, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(event.name, style = mplus(14, FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(event.location, style = mplus(12, FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
