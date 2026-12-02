package jp.trap.rucq

import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.DurationEvent
import jp.trap.rucq.api.EventColor
import jp.trap.rucq.api.MomentEvent
import jp.trap.rucq.api.OfficialEvent
import jp.trap.rucq.features.schedule.EventLayout
import jp.trap.rucq.features.schedule.GridRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

class LogicTest {
    private fun jst(s: String) = OffsetDateTime.parse(s).toInstant()

    @Test
    fun layoutSeparatesDaysAndGroups() {
        val camp = Camp(1, "c", "c", "", false, true, true, "2027-03-05", "2027-03-07")
        val events = listOf(
            OfficialEvent(id = 1, name = "集合・出発", description = "", location = "最寄り駅",
                timeStart = jst("2027-03-05T09:00:00+09:00"), timeEnd = jst("2027-03-05T10:00:00+09:00")),
            DurationEvent(id = 2, name = "ボードゲーム大会", description = "", location = "大広間",
                timeStart = jst("2027-03-05T19:00:00+09:00"), timeEnd = jst("2027-03-05T21:00:00+09:00"),
                organizerId = "alice", displayColor = EventColor.Blue),
            DurationEvent(id = 4, name = "重なり", description = "", location = "x",
                timeStart = jst("2027-03-05T20:00:00+09:00"), timeEnd = jst("2027-03-05T22:00:00+09:00"),
                organizerId = "bob", displayColor = EventColor.Red),
            MomentEvent(id = 3, name = "夕食", description = "", location = "", time = jst("2027-03-06T18:00:00+09:00")),
        )
        val days = EventLayout.layout(events, camp)
        assertEquals(3, days.size)
        assertEquals(5, days[0].groups.size)
        val overlap = days[0].groups[3]
        assertEquals(2, overlap.columns)
        assertEquals(setOf(0, 1), overlap.durationEvents.map { it.column }.toSet())
        assertTrue(days[1].groups.flatMap { it.rows }.any { it.stampAlign == GridRow.StampAlign.Center })
        assertTrue(days[2].groups.isEmpty())
    }
}
