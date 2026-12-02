package jp.trap.rucq

import android.app.Activity
import android.view.KeyEvent
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import jp.trap.rucq.app.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runners.MethodSorters
import java.net.HttpURLConnection
import java.net.URL

/**
 * ローカルの rucQ（シードデータ入り）に対して主要な操作を通す。書き換えたデータはテスト内で元に戻す。
 * 端末の localhost:3002 を `adb reverse tcp:3002 tcp:<rucQ の Caddy のポート>` でホストに向けておく。
 * TimePicker の contentDescription を英語で引くため、端末の言語は英語にしておく。
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SmokeUITest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitFor(m: SemanticsMatcher, timeout: Long = 15_000) =
        rule.waitUntil(timeout) { rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    private fun waitGone(m: SemanticsMatcher, timeout: Long = 10_000) =
        rule.waitUntil(timeout) { rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }

    private fun text(s: String) = hasText(s)

    private fun node(m: SemanticsMatcher) = rule.onAllNodes(m).onFirst()

    private fun click(m: SemanticsMatcher) {
        waitFor(m)
        node(m).performClick()
    }

    private fun tab(name: String) = click(hasTestTag("tab-$name"))

    private fun api(path: String, method: String = "GET", body: String? = null): String {
        val c = URL(BuildConfig.BASE_URL + "/api" + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        return (if (c.responseCode < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
    }

    private fun eventually(path: String, contains: String, timeout: Long = 15_000) {
        val end = System.currentTimeMillis() + timeout
        while (System.currentTimeMillis() < end) {
            if (api(path).contains(contains)) return
            Thread.sleep(500)
        }
        fail("$path に $contains が含まれない: ${api(path)}")
    }

    /** 時計の文字盤で時、続いて分を選ぶ。 */
    private fun pickTime(field: String, hour: Int, minute: Int) {
        click(hasTestTag(field))
        waitFor(hasTestTag("confirmTime"))
        click(hasContentDescription("$hour hours"))
        click(hasContentDescription("Select minutes", substring = true))
        click(hasContentDescription("$minute minutes"))
        click(hasTestTag("confirmTime"))
        waitGone(hasTestTag("confirmTime"))
    }

    @Test
    fun test01_TopGuidebookMenu() {
        waitFor(text("目次"))
        waitFor(text("夜間の外出は禁止です。"))

        click(hasTestTag("headerMenu"))
        click(text("トップページに戻る"))
        waitFor(hasTestTag("latestCamp"))
        waitFor(text("合宿アーカイブ"))
        waitFor(text("2025年度夏合宿"))

        click(hasTestTag("latestCamp"))
        waitFor(text("合宿への参加"))
        node(hasTestTag("tab-User")).assertIsSelected()

        click(hasTestTag("headerMenu"))
        click(text("トップページに戻る"))
        click(text("2025年度夏合宿"))
        waitFor(text("合宿オプション"))
        tab("Guide")
        waitFor(text("終了した合宿です。"))
        tab("Schedule")
        waitFor(hasText("Day 1 - ", substring = true))
        assertFalse("終了済み合宿では作成不可", rule.onAllNodes(hasTestTag("newEvent")).fetchSemanticsNodes().isNotEmpty())
        tab("Room")
        waitFor(text("2025年度夏合宿の部屋割は未定です"))
    }

    @Test
    fun test02_Schedule() {
        tab("Schedule")
        waitFor(text("Day 1 - 3/05"))
        waitFor(text("集合・出発"))
        waitFor(text("夕食"))

        click(text("ボードゲーム大会"))
        waitFor(text("持ち寄りで遊ぶ"))
        waitFor(text("@alice"))
        waitFor(hasText("3/05 (金)", substring = true))

        click(hasTestTag("editEvent"))
        waitFor(hasTestTag("deleteEvent"))
        click(text("概 要"))
        waitFor(hasTestTag("eventDescription"))
        click(hasTestTag("closeEditor"))

        click(hasTestTag("newEvent"))
        waitFor(hasTestTag("eventTitle"))
        node(hasTestTag("saveEvent")).assertIsNotEnabled()
        node(hasTestTag("eventTitle")).performTextInput("UIテスト企画")
        node(hasTestTag("eventLocation")).performTextInput("体育館")
        pickTime("startTime", 15, 0)
        pickTime("endTime", 16, 30)
        waitFor(text("15:00"))
        waitFor(text("16:30"))
        click(text("概 要"))
        waitFor(hasTestTag("eventDescription"))
        node(hasTestTag("eventDescription")).performTextInput("説明テキスト")
        node(hasTestTag("saveEvent")).assertIsEnabled()
        click(hasTestTag("saveEvent"))

        try {
            waitFor(text("UIテスト企画"))
            eventually("/camps/4/events", contains = "UIテスト企画")
            click(text("UIテスト企画"))
            waitFor(text("説明テキスト"))
            waitFor(text("@traq"))
            click(hasTestTag("editEvent"))
            click(hasTestTag("deleteEvent"))
            waitFor(text("イベントを削除"))
            click(text("削除"))
            waitGone(text("UIテスト企画"))
            assertFalse(api("/camps/4/events").contains("UIテスト企画"))
        } finally {
            Regex(""""id":(\d+)[^}]*"name":"UIテスト企画"""").findAll(api("/camps/4/events"))
                .forEach { api("/events/${it.groupValues[1]}", "DELETE") }
        }
    }

    @Test
    fun test03_UserInfo() {
        tab("User")
        waitFor(text("参加登録済み"))
        waitFor(text("201"))
        waitFor(text("合宿オプション"))
        waitFor(text("参加に関する質問"))

        click(hasTestTag("unregister"))
        waitFor(text("参加取り消しの確認"))
        click(text("キャンセル"))

        waitFor(text("24"))
        node(hasTestTag("editQuestionGroup-1")).performScrollTo().performClick()
        waitFor(hasTestTag("saveAnswers-1"))
        node(hasTestTag("answer-5")).performScrollTo().performTextReplacement("25")
        node(hasTestTag("saveAnswers-1")).performScrollTo().performClick()
        waitFor(text("25"))
        try {
            eventually("/me/question-groups/1/answers", contains = "\"content\":25")
        } finally {
            api("/answers/24", "PUT", """{"type":"free_number","questionId":5,"content":24}""")
        }

        node(hasTestTag("showAnswers-1")).performScrollTo().performClick()
        waitFor(text("元気です"))
        waitFor(text("宿泊棟はどこが良いですか"))
        rule.onAllNodes(text("宿泊棟はどこが良いですか")).onLast().performClick()
        waitFor(text("東棟"))
        click(hasTestTag("closeAnswers"))
    }

    @Test
    fun test04_Rooms() {
        tab("Room")
        waitFor(text("東棟"))
        waitFor(text("ボドゲ中"))

        click(hasTestTag("room-101"))
        click(hasTestTag("showHistory"))
        waitFor(text("アクティブ"))
        click(hasTestTag("closeRoomStatus"))
        waitGone(hasTestTag("closeRoomStatus"))

        click(hasTestTag("room-201"))
        waitFor(hasTestTag("updateRoomStatus"))
        node(hasTestTag("updateRoomStatus")).assertIsNotEnabled()
        click(hasTestTag("radio-active"))
        node(hasTestTag("roomTopic")).performTextReplacement("UIテスト中")
        click(hasTestTag("updateRoomStatus"))
        try {
            eventually("/camps/4/room-groups", contains = "\"topic\":\"UIテスト中\",\"type\":\"active\"")
        } finally {
            api("/rooms/3/status", "PUT", """{"type":null,"topic":""}""")
        }
    }

    @Test
    fun test05_ActivitiesRollCall() {
        tab("Activity")
        waitFor(text("朝の点呼"))
        waitFor(text("12,000 円の支払いが作成されました"))
        waitFor(text("回答項目「アレルギー調査」"))

        click(hasTestTag("rollCall-1"))
        waitFor(text("食堂に集まれる人は参加を押してください"))
        waitFor(hasTestTag("option-参加") and isSelected())
        try {
            click(hasTestTag("option-遅れる"))
            eventually("/roll-calls/1/reactions", contains = "\"content\":\"遅れる\",\"id\":15")
            click(hasTestTag("option-参加"))
            eventually("/roll-calls/1/reactions", contains = "\"content\":\"参加\",\"id\":15")
        } finally {
            api("/reactions/15", "PUT", """{"content":"参加"}""")
        }
        click(hasTestTag("closeRollCall"))

        click(hasTestTag("rollCall-2"))
        waitFor(text("点呼の対象外です"))
        click(hasTestTag("closeRollCall"))
        waitFor(text("朝の点呼"))
    }

    /** 実機の戻るキーと同じく、フォーカスのあるウィンドウ（シートなど）に届ける。 */
    private fun pressBack(): Activity {
        lateinit var activity: Activity
        rule.activityRule.scenario.onActivity { activity = it }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        return activity
    }

    @Test
    fun test06_Back() {
        tab("Schedule")
        click(text("ボードゲーム大会"))
        waitFor(text("持ち寄りで遊ぶ"))
        pressBack()
        waitGone(text("持ち寄りで遊ぶ"))
        waitFor(text("Day 1 - 3/05"))
        node(hasTestTag("tab-Schedule")).assertIsSelected()

        click(text("ボードゲーム大会"))
        click(hasTestTag("editEvent"))
        waitFor(hasTestTag("deleteEvent"))
        pressBack()
        waitGone(hasTestTag("deleteEvent"))
        waitFor(text("Day 1 - 3/05"))
        node(hasTestTag("tab-Schedule")).assertIsSelected()

        tab("Activity")
        click(hasTestTag("rollCall-1"))
        waitFor(text("食堂に集まれる人は参加を押してください"))

        pressBack()
        waitFor(text("朝の点呼"))
        node(hasTestTag("tab-Activity")).assertIsSelected()

        pressBack()
        waitFor(hasTestTag("latestCamp"))

        val activity = pressBack()
        rule.waitUntil(5_000) { activity.isFinishing || activity.isDestroyed }
    }
}
