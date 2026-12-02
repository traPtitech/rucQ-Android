package jp.trap.rucq.features.schedule

import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.CampEvent
import jp.trap.rucq.api.DurationEvent
import jp.trap.rucq.api.OfficialEvent
import jp.trap.rucq.support.DateText
import java.time.Instant

/** スケジュール表の 1 行。時刻の目盛りと、その行にかかるイベント（列ごと）を持つ。 */
data class GridRow(
    val time: Instant,
    val events: MutableList<CampEvent?>,
    var minHeight: Height,
    var stampAlign: StampAlign,
) {
    enum class Height { Narrow, Wide }
    enum class StampAlign { None, Start, Center }
}

data class DurationEventPos(val column: Int, val startRow: Int, val endRow: Int, val event: CampEvent)

data class EventGroup(val columns: Int, val rows: List<GridRow>, val durationEvents: List<DurationEventPos>)

data class DayEventGroups(val date: Instant, val groups: List<EventGroup>)

/** rucQ-UI の DayEventGrid と同じ手順で行を組み、重なる期間イベントを列に振り分ける。 */
class DayEventGrid(stamps: Set<Instant>) {
    val rows: MutableList<GridRow> =
        stamps.sorted().map { GridRow(it, mutableListOf(), GridRow.Height.Wide, GridRow.StampAlign.Start) }.toMutableList()

    private fun index(t: Instant) = rows.indexOfFirst { it.time == t }.takeIf { it >= 0 }
    private fun lastIndex(t: Instant) = rows.indexOfLast { it.time == t }.takeIf { it >= 0 }

    private fun spacer(time: Instant) = GridRow(time, mutableListOf(), GridRow.Height.Narrow, GridRow.StampAlign.None)

    fun formatRows(durationStarts: Set<Instant>, durationEnds: Set<Instant>) {
        var i = rows.size - 1
        while (i > 0) {
            val current = rows[i]
            val previous = rows[i - 1]
            if (previous.events.size == 1 && current.events.isEmpty()) rows.add(i, spacer(previous.time))
            if (previous.events.isEmpty() && current.events.size == 1) rows[i - 1].minHeight = GridRow.Height.Narrow
            i -= 1
        }
        i = rows.size - 1
        while (i > 0) {
            val current = rows[i]
            val previous = rows[i - 1]
            if (previous.events.size == 1 && current.events.size == 1) {
                if (previous.time in durationStarts || current.time in durationEnds) rows.add(i, spacer(previous.time))
            }
            i -= 1
        }
        val first = rows.firstOrNull()
        if (first != null && first.events.isEmpty()) rows.add(0, spacer(Instant.EPOCH))
    }

    fun addMoment(e: CampEvent) {
        val i = index(e.startTime) ?: return
        if (rows[i].events.isNotEmpty()) return
        rows[i].events.add(e)
        rows[i].stampAlign = GridRow.StampAlign.Center
    }

    fun addDuration(e: CampEvent) {
        val s = lastIndex(e.startTime) ?: return
        val end = index(e.endTime) ?: return
        if (s >= end) return
        var col = 0
        while (true) {
            var free = true
            for (r in s until end) {
                while (col >= rows[r].events.size) rows[r].events.add(null)
                if (rows[r].events[col] != null) free = false
            }
            if (free) {
                for (r in s until end) rows[r].events[col] = e
                return
            }
            col += 1
        }
    }

    fun export(): List<EventGroup> {
        val groups = mutableListOf<EventGroup>()
        var current = mutableListOf<GridRow>()
        rows.forEachIndexed { i, row ->
            val separated = row.events.withIndex().all { (idx, ev) ->
                if (i == 0) return@all true
                val prev = rows[i - 1].events
                if (ev == null || idx >= prev.size) return@all true
                val last = prev[idx] ?: return@all true
                ev.id != last.id
            }
            if (separated && current.isNotEmpty()) {
                groups += exportGroup(current)
                current = mutableListOf()
            }
            current += row
        }
        if (current.isNotEmpty()) groups += exportGroup(current)
        return groups
    }

    private fun exportGroup(rows: List<GridRow>): EventGroup {
        val columns = rows.maxOfOrNull { it.events.size } ?: 0
        val durations = mutableListOf<DurationEventPos>()
        val seen = mutableSetOf<Int>()
        for (row in rows) {
            row.events.forEachIndexed { col, ev ->
                if (ev == null || ev.id in seen) return@forEachIndexed
                seen += ev.id
                if (!ev.isMoment) {
                    val start = rows.indexOfFirst { it.events.size > col && it.events[col]?.id == ev.id }.takeIf { it >= 0 } ?: 0
                    val end = (rows.indexOfLast { it.events.size > col && it.events[col]?.id == ev.id }.takeIf { it >= 0 } ?: start) + 1
                    durations += DurationEventPos(col, start, end, ev)
                }
            }
        }
        return EventGroup(columns, rows, durations)
    }
}

object EventLayout {
    fun layout(events: List<CampEvent>, camp: Camp): List<DayEventGroups> {
        val days = mutableListOf<DayEventGroups>()
        var date = camp.startDate
        while (!date.isAfter(camp.endDate)) {
            val d = date
            val dayEvents = events.filter { DateText.startOfDayJST(it.startTime) == d }
            days += DayEventGroups(d, arrange(dayEvents))
            date = DateText.addDaysJST(date, 1)
        }
        return days
    }

    private fun arrange(events: List<CampEvent>): List<EventGroup> {
        val stamps = (events.map { it.startTime } + events.map { it.endTime }).toSet()
        val grid = DayEventGrid(stamps)
        events.filter { it.isMoment }.sortedBy { it.startTime }.forEach(grid::addMoment)
        val durations = events.filter { !it.isMoment }
        grid.formatRows(durations.map { it.startTime }.toSet(), durations.map { it.endTime }.toSet())
        val order = compareBy<CampEvent>({ it.startTime }, { it.endTime })
        durations.filterIsInstance<OfficialEvent>().sortedWith(order).forEach(grid::addDuration)
        durations.filterIsInstance<DurationEvent>().sortedWith(order).forEach(grid::addDuration)
        return grid.export()
    }
}
