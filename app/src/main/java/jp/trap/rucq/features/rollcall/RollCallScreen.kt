package jp.trap.rucq.features.rollcall

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import jp.trap.rucq.R
import jp.trap.rucq.api.AppConfig
import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.RollCallReaction
import jp.trap.rucq.data.PendingOp
import jp.trap.rucq.data.RollCallLive
import jp.trap.rucq.data.SendQueue
import jp.trap.rucq.data.Session
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.Avatar
import jp.trap.rucq.design.BackgroundPattern
import jp.trap.rucq.design.CircleIconButton
import jp.trap.rucq.design.FlowAvatars
import jp.trap.rucq.design.LoadingWithText
import jp.trap.rucq.design.PatternVariant
import jp.trap.rucq.design.RetryView
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.cardShadow
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import jp.trap.rucq.features.rooms.RadioMark
import kotlinx.coroutines.launch

private data class Respondents(val title: String, val ids: List<String>)

private data class OptionGroup(val name: String, val ids: List<String>)

@Composable
fun RollCallScreen(camp: Camp, rollCallId: Int, onClose: () -> Unit) {
    val live = remember(rollCallId) { RollCallLive(rollCallId) }
    val rollCalls = Store.rollCalls(camp.id)
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var respondents by remember { mutableStateOf<Respondents?>(null) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(camp.id) { rollCalls.load(campEnded = camp.isEnded()) }
    LifecycleStartEffect(live) {
        live.start(campEnded = camp.isEnded())
        onStopOrDispose { live.stop() }
    }

    val rollCall = rollCalls.value?.firstOrNull { it.id == rollCallId }
    val me = Session.userId ?: ""
    val isSubject = rollCall?.subjects?.contains(me) ?: false
    val reactions = live.reactions.let { list ->
        val pending = SendQueue.pendingReaction(rollCallId) ?: return@let list
        if (list.any { it.userId == me }) {
            list.map { if (it.userId == me) it.copy(content = pending) else it }
        } else {
            list + RollCallReaction(-1, me, pending)
        }
    }
    val myChoice = reactions.firstOrNull { it.userId == me }?.content
    val options = rollCall?.options?.map { name -> OptionGroup(name, reactions.filter { it.content == name }.map { it.userId }) } ?: emptyList()
    val answered = options.flatMap { it.ids }.toSet()
    val unanswered = rollCall?.subjects?.filter { it !in answered } ?: emptyList()

    fun ordered(ids: List<String>) = if (me in ids) listOf(me) + ids.filter { it != me } else ids

    fun choose(content: String) {
        if (!isSubject || myChoice == content) return
        SendQueue.enqueue(PendingOp.Reaction(camp.id, rollCallId, content))
    }

    @Composable
    fun AvatarRow(ids: List<String>, title: String) {
        Row(
            Modifier.then(if (ids.size >= 7) Modifier.flatClickable { respondents = Respondents(title, ids) } else Modifier),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ids.take(8).forEach { Avatar(it, size = 30.dp, border = if (it == me) Color.White else null) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        BackgroundPattern(PatternVariant.Light)
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    live.remote.refresh()
                    refreshing = false
                }
            },
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when {
                    rollCall != null -> {
                        val fg = if (isSubject) Color.White else Color.Black
                        Box(Modifier.fillMaxWidth().heightIn(min = 420.dp).clipToBounds()) {
                            BackgroundPattern(if (isSubject) PatternVariant.Primary else PatternVariant.Light, Modifier.matchParentSize())
                            Column(
                                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 118.dp, bottom = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(rollCall.name, style = mplus(20, FontWeight.Bold).copy(letterSpacing = 4.sp), color = fg)
                                Text(rollCall.description, style = mplus(12), color = fg, textAlign = TextAlign.Center)
                                Column(
                                    Modifier.padding(top = 20.dp, bottom = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text("未回答", style = mplus(14, FontWeight.Bold), color = fg)
                                    val ids = ordered(unanswered)
                                    if (ids.isNotEmpty()) AvatarRow(ids, "未回答")
                                    Text("${ids.size}人", style = mplus(14, FontWeight.Bold), color = fg)
                                }
                                Row(
                                    Modifier
                                        .cardShadow(RoundedCornerShape(4.dp))
                                        .background(Color.White, RoundedCornerShape(4.dp))
                                        .flatClickable { uriHandler.openUri(AppConfig.traQChannelURL) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Image(painterResource(R.drawable.traq), null, Modifier.size(18.dp))
                                    Text("traQ で連絡する", style = mplus(13, FontWeight.Bold), color = Color.Black)
                                }
                                if (!isSubject) {
                                    Text(
                                        "点呼の対象外です",
                                        style = mplus(14, FontWeight.Bold).copy(letterSpacing = 1.4.sp),
                                        color = RucQColor.primary,
                                        modifier = Modifier.padding(top = 12.dp),
                                    )
                                }
                            }
                        }
                        Column(
                            Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            options.forEach { opt ->
                                val selected = myChoice == opt.name
                                val optFg = if (selected) Color.White else Color.Black
                                val shape = RoundedCornerShape(6.dp)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .testTag("option-${opt.name}")
                                        .semantics {
                                            role = Role.RadioButton
                                            this.selected = selected
                                        }
                                        .cardShadow(shape)
                                        .background(if (selected) RucQColor.primary else Color.White, shape)
                                        .flatClickable { choose(opt.name) }
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioMark(
                                        selected,
                                        if (selected) Color.White else RucQColor.gray666,
                                        Color.White,
                                        Modifier.alpha(if (isSubject) 1f else 0.4f),
                                    )
                                    Spacer(Modifier.weight(1f).width(8.dp))
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(opt.name, style = mplus(15, FontWeight.Bold).copy(letterSpacing = 1.5.sp), color = optFg)
                                        val ids = ordered(opt.ids)
                                        if (ids.isNotEmpty()) AvatarRow(ids, opt.name)
                                        Text("${ids.size}人", style = mplus(13, FontWeight.Bold), color = optFg)
                                    }
                                    Spacer(Modifier.weight(1f).width(28.dp))
                                }
                            }
                        }
                    }
                    rollCalls.showsRetry -> Box(Modifier.padding(top = 140.dp)) {
                        RetryView { scope.launch { rollCalls.load(force = true) } }
                    }
                    else -> Box(Modifier.padding(top = 140.dp)) { LoadingWithText("点呼を読み込み中…") }
                }
            }
        }
        CircleIconButton(
            "close",
            onClick = onClose,
            modifier = Modifier.statusBarsPadding().padding(start = 16.dp, top = 8.dp).testTag("closeRollCall"),
        )
    }

    respondents?.let { r -> RespondentsSheet(r.title, r.ids) { respondents = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RespondentsSheet(title: String, ids: List<String>, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 64.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton("close", onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } })
            Text(title, style = mplus(16, FontWeight.Bold), color = Color.Black, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp)) {
            FlowAvatars(ids, 36.dp, 9.dp)
        }
    }
}
