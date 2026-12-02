package jp.trap.rucq.features.userinfo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import jp.trap.rucq.api.Question
import jp.trap.rucq.api.QuestionKind
import jp.trap.rucq.data.Remote
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.CircleIconButton
import jp.trap.rucq.design.FlowAvatars
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.RetryView
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnswersSheet(questions: List<Question>, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(questions.firstOrNull()?.id) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Color.White) {
        CircleIconButton(
            "close",
            onClick = { scope.launch { sheet.hide() }.invokeOnCompletion { onDismiss() } },
            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp).testTag("closeAnswers"),
        )
        Column(Modifier.verticalScroll(rememberScrollState())) {
            questions.forEachIndexed { i, q ->
                QuestionAnswersRow(q, expanded == q.id, i == 0) { expanded = if (expanded == q.id) null else q.id }
            }
        }
    }
}

@Composable
private fun QuestionAnswersRow(question: Question, isExpanded: Boolean, isFirst: Boolean, onToggle: () -> Unit) {
    val remote = Store.questionAnswers(question.id)
    val scope = rememberCoroutineScope()
    val grouped: List<Pair<String, List<String>>> = run {
        val map = linkedMapOf<String, MutableList<String>>()
        if (question.type == QuestionKind.Single || question.type == QuestionKind.Multiple) {
            question.options.orEmpty().forEach { map[it.content] = mutableListOf() }
        }
        remote.value.orEmpty().filter { it.type == question.type }.forEach { a ->
            a.displayContents.forEach { c -> map.getOrPut(c) { mutableListOf() } += a.userId }
        }
        map.map { it.key to it.value }
    }
    Column {
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (isExpanded) RucQColor.primaryLight else Color.White)
                    .flatClickable(onClick = onToggle)
                    .padding(start = 24.dp, end = 16.dp, top = if (isExpanded) 16.dp else 14.dp, bottom = if (isExpanded) 16.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(question.title, style = mplus(14), color = if (isExpanded) RucQColor.primary else Color.Black, modifier = Modifier.weight(1f))
                MDIIcon(if (isExpanded) "chevron-up" else "chevron-down", size = 22.dp, color = if (isExpanded) RucQColor.primary else RucQColor.secondary)
            }
            if (!isExpanded && !isFirst) Box(Modifier.fillMaxWidth().height(1.dp).background(RucQColor.grayBorder))
        }
        AnimatedVisibility(isExpanded) {
            LaunchedEffect(question.id) { remote.load() }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp)) {
                if (remote.value == null && remote.phase == Remote.Phase.Failed) {
                    RetryView { scope.launch { remote.load(force = true) } }
                } else if (remote.value == null) {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RucQColor.primary, modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                    }
                }
                grouped.forEach { (text, ids) ->
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text(text, style = mplus(15), color = Color.Black)
                        Box(Modifier.padding(top = 8.dp, bottom = 10.dp).heightIn(min = 26.dp)) { FlowAvatars(ids, 26.dp, 7.dp) }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(RucQColor.grayBorder))
                    }
                }
            }
        }
    }
}
