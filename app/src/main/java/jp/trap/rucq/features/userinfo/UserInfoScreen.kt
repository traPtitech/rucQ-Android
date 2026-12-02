package jp.trap.rucq.features.userinfo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.EventColor
import jp.trap.rucq.api.Payment
import jp.trap.rucq.api.Room
import jp.trap.rucq.data.PendingOp
import jp.trap.rucq.data.SendQueue
import jp.trap.rucq.data.Session
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.Avatar
import jp.trap.rucq.design.LoadingWithText
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.RetryView
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.StaleBadge
import jp.trap.rucq.design.cardShadow
import jp.trap.rucq.design.color
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.reddit
import jp.trap.rucq.support.NumberText
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private suspend fun load(camp: Camp, force: Boolean) {
    val ended = camp.isEnded()
    Store.me(camp.id).load(force = force, campEnded = ended)
    Store.questionGroups(camp.id).load(force = force, campEnded = ended)
    if (Store.me(camp.id).value?.registered == true) {
        coroutineScope {
            Store.questionGroups(camp.id).value.orEmpty().forEach { g ->
                launch { Store.myAnswers(g.id).load(force = force, campEnded = ended) }
            }
        }
    }
}

@Composable
fun UserInfoScreen(camp: Camp) {
    val me = Store.me(camp.id)
    val groups = Store.questionGroups(camp.id)
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var confirmRegister by remember { mutableStateOf(false) }
    var confirmUnregister by remember { mutableStateOf(false) }
    val registered = SendQueue.pendingRegistration(camp.id) ?: me.value?.registered
    LaunchedEffect(camp.id) { load(camp, force = false) }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                load(camp, force = true)
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (me.showsStale || groups.showsStale) StaleBadge(me.fetchedAt)
            when {
                me.showsRetry || groups.showsRetry -> RetryView { scope.launch { load(camp, force = true) } }
                registered != null -> {
                    if (camp.isRegistrationOpen) {
                        RegistrationCard(registered, onRegister = { confirmRegister = true }, onUnregister = { confirmUnregister = true })
                    }
                    if (registered) {
                        val room = me.value?.dashboard?.room
                        if (room != null) RoomSection(room) else PaymentInfo(me.value?.dashboard?.payment)
                    } else {
                        Spacer(Modifier.height(180.dp))
                    }
                    Text(
                        "合宿オプション",
                        style = mplus(16, FontWeight.Bold).copy(letterSpacing = 2.4.sp),
                        color = Color.Black,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        groups.value.orEmpty().forEach { QuestionGroupPanel(camp, it, registered) }
                    }
                }
                else -> LoadingWithText("読み込み中…")
            }
        }
    }

    if (confirmRegister) {
        ConfirmDialog(
            title = "合宿への参加確認",
            message = "この合宿に参加しますか？",
            confirm = "参加する",
            destructive = false,
            onDismiss = { confirmRegister = false },
        ) { SendQueue.enqueue(PendingOp.Registration(camp.id, true)) }
    }
    if (confirmUnregister) {
        ConfirmDialog(
            title = "参加取り消しの確認",
            message = "この合宿への参加を取り消しますか？",
            confirm = "参加を取り消す",
            destructive = true,
            onDismiss = { confirmUnregister = false },
        ) { SendQueue.enqueue(PendingOp.Registration(camp.id, false)) }
    }
}

@Composable
private fun ConfirmDialog(title: String, message: String, confirm: String, destructive: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(confirm, color = if (destructive) RucQColor.danger else RucQColor.primary) }
        },
    )
}

@Composable
private fun RegistrationCard(registered: Boolean, onRegister: () -> Unit, onUnregister: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier.fillMaxWidth().cardShadow(shape).background(Color.White, shape).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(Session.userId ?: "", size = 30.dp)
            Text("合宿への参加", style = mplus(20, FontWeight.Bold), color = Color.Black)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (registered) {
                    MDIIcon("check-circle-outline", size = 18.dp, color = RucQColor.green)
                    Text("参加登録済み", style = mplus(15), color = Color.Black)
                } else {
                    MDIIcon("close-circle-outline", size = 18.dp, color = RucQColor.secondary)
                    Text("未登録", style = mplus(15), color = Color.Black)
                }
            }
            val buttonShape = RoundedCornerShape(3.dp)
            if (registered) {
                Text(
                    "参加を取り消す",
                    style = mplus(12, FontWeight.Bold),
                    color = RucQColor.danger,
                    modifier = Modifier
                        .testTag("unregister")
                        .border(1.dp, RucQColor.danger, buttonShape)
                        .flatClickable(onClick = onUnregister)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            } else {
                Text(
                    "合宿に参加する",
                    style = mplus(12, FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier
                        .testTag("register")
                        .background(RucQColor.primary, buttonShape)
                        .flatClickable(onClick = onRegister)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun RoomSection(room: Room) {
    val me = Session.userId ?: ""
    val ids = listOf(me) + room.members.map { it.id }.filter { it != me }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(room.name, style = reddit(30, FontWeight.Bold).copy(letterSpacing = 3.sp), color = Color.Black)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { ids.forEach { Avatar(it, size = 36.dp) } }
    }
}

@Composable
private fun PaymentInfo(payment: Payment?) {
    Column(Modifier.fillMaxWidth().heightIn(min = 200.dp), verticalArrangement = Arrangement.Center) {
        if (payment != null) {
            val amount = NumberText.grouped(payment.amount)
            if (payment.amount == payment.amountPaid) {
                Banner("check-circle-outline", "¥ $amount 支払い済みです", RucQColor.green)
            } else {
                Banner("alert-circle-outline", "¥ $amount の支払いが完了していません", EventColor.Orange.color)
            }
        } else {
            Banner("information-outline", "支払いに関する登録情報はありません", RucQColor.blue)
        }
    }
}

@Composable
private fun Banner(icon: String, text: String, color: Color) {
    Row(
        Modifier.fillMaxWidth().background(color, RoundedCornerShape(6.dp)).padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MDIIcon(icon, size = 24.dp, color = Color.White)
        Text(text, style = mplus(14), color = Color.White, modifier = Modifier.weight(1f))
    }
}
