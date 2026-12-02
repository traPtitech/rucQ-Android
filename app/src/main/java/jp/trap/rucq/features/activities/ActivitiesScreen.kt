package jp.trap.rucq.features.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.api.Activity
import jp.trap.rucq.api.Camp
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.EmptyStateView
import jp.trap.rucq.design.LoadingWithText
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.RetryView
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.StaleBadge
import jp.trap.rucq.design.cardShadow
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.markdown.bodyStyle
import jp.trap.rucq.design.reddit
import jp.trap.rucq.support.DateText
import jp.trap.rucq.support.NumberText
import kotlinx.coroutines.launch

@Composable
fun ActivitiesScreen(camp: Camp, onOpenRollCall: (Int) -> Unit) {
    val remote = Store.activities(camp.id)
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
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
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (remote.showsStale) StaleBadge(remote.fetchedAt)
            val list = remote.value
            when {
                remote.showsRetry -> RetryView { scope.launch { remote.load(force = true) } }
                list != null -> {
                    if (list.isEmpty()) EmptyStateView("email-outline", "${camp.name}のアクティビティはまだありません")
                    list.groupBy { DateText.startOfDayJST(it.time) }.toSortedMap(reverseOrder()).forEach { (day, items) ->
                        Text(DateText.monthDayNoPad(day), style = reddit(18, FontWeight.Bold), color = Color.Black, modifier = Modifier.padding(top = 8.dp))
                        items.sortedByDescending { it.time }.forEach { ActivityRow(it, onOpenRollCall) }
                    }
                }
                else -> LoadingWithText("アクティビティを読み込み中…")
            }
        }
    }
}

private data class RowStyle(val color: Color, val pale: Color?, val icon: String)

@Composable
private fun ActivityRow(activity: Activity, onOpenRollCall: (Int) -> Unit) {
    val s = when (activity.type) {
        Activity.Kind.RoomCreated -> RowStyle(RucQColor.pink, null, "view-grid")
        Activity.Kind.PaymentCreated, Activity.Kind.PaymentAmountChanged, Activity.Kind.PaymentPaidChanged ->
            RowStyle(RucQColor.green, null, "currency-jpy")
        Activity.Kind.RollCallCreated -> RowStyle(RucQColor.primary, RucQColor.primaryLight, "hand-back-left-outline")
        Activity.Kind.QuestionCreated -> RowStyle(RucQColor.blue, RucQColor.blueLight, "format-list-checks")
    }
    val isActive = when (activity.type) {
        Activity.Kind.RollCallCreated -> activity.isSubject ?: false
        Activity.Kind.QuestionCreated -> activity.needsResponse ?: false
        else -> true
    }
    val leadFG = if (isActive) Color.White else s.color
    val shape = RoundedCornerShape(5.dp)
    Row(Modifier.fillMaxWidth().cardShadow(shape).clip(shape).background(Color.White)) {
        Column(
            Modifier.width(40.dp).height(60.dp).background(if (isActive) s.color else s.pale ?: s.color).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(DateText.timeNoPad(activity.time), style = reddit(10, FontWeight.Bold), color = leadFG)
            MDIIcon(s.icon, size = 22.dp, color = leadFG)
        }
        Row(
            Modifier.weight(1f).heightIn(min = 60.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { Content(activity, s.color, onOpenRollCall) }
    }
}

@Composable
private fun RowScope.Content(activity: Activity, color: Color, onOpenRollCall: (Int) -> Unit) {
    val amount = NumberText.grouped(activity.amount ?: 0)
    when (activity.type) {
        Activity.Kind.RoomCreated -> Plain("部屋情報が公開されました", color)
        Activity.Kind.PaymentCreated -> Plain("$amount 円の支払いが作成されました", color)
        Activity.Kind.PaymentAmountChanged -> Plain("支払い金額が $amount 円に変更されました", color)
        Activity.Kind.PaymentPaidChanged -> Plain("合宿係が $amount 円の振込を確認しました", color)
        Activity.Kind.RollCallCreated -> {
            val subject = activity.isSubject ?: false
            val answered = activity.answered ?: false
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(activity.name ?: "", style = mplus(14), color = color)
                when {
                    subject && answered -> Caption("check", RucQColor.green, "回答済み")
                    subject -> Caption("alert-circle-outline", RucQColor.red, "未回答")
                    else -> Caption("minus-circle-outline", RucQColor.grey, "対象外")
                }
            }
            val needsAnswer = subject && !answered
            val buttonShape = RoundedCornerShape(4.dp)
            Text(
                if (needsAnswer) "回答する" else "確認する",
                style = mplus(13, FontWeight.Bold).copy(letterSpacing = 1.3.sp),
                color = if (needsAnswer) Color.White else RucQColor.primary,
                modifier = Modifier
                    .testTag("rollCall-${activity.rollCallId ?: 0}")
                    .then(if (needsAnswer) Modifier.background(RucQColor.primary, buttonShape) else Modifier.border(1.dp, RucQColor.primary, buttonShape))
                    .flatClickable { activity.rollCallId?.let(onOpenRollCall) }
                    .padding(horizontal = 16.dp, vertical = if (needsAnswer) 7.dp else 6.dp),
            )
        }
        Activity.Kind.QuestionCreated -> {
            val needs = activity.needsResponse ?: false
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("回答項目「${activity.name ?: ""}」", style = mplus(14), color = color)
                if (needs) Caption("alert-circle-outline", RucQColor.red, "未回答") else Caption("check", RucQColor.green, "回答済み")
            }
            val dueColor = if (needs) RucQColor.red else RucQColor.blue
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(DateText.monthDayNoPad(DateText.jstDate(activity.due ?: "")), style = reddit(14, FontWeight.Bold), color = dueColor)
                MDIIcon("clock-time-four-outline", size = 15.dp, color = dueColor)
            }
        }
    }
}

@Composable
private fun RowScope.Plain(text: String, color: Color) {
    Text(text, style = bodyStyle(15, 1.27f), color = color, modifier = Modifier.weight(1f))
}

@Composable
private fun Caption(icon: String, color: Color, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        MDIIcon(icon, size = 13.dp, color = color)
        Text(text, style = mplus(10, FontWeight.Bold), color = Color.Black)
    }
}

