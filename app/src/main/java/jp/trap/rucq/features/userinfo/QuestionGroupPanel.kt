package jp.trap.rucq.features.userinfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.api.AnswerRequest
import jp.trap.rucq.api.AnswerValue
import jp.trap.rucq.api.Camp
import jp.trap.rucq.api.Question
import jp.trap.rucq.api.QuestionGroup
import jp.trap.rucq.api.QuestionKind
import jp.trap.rucq.data.PendingOp
import jp.trap.rucq.data.SendQueue
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.cardShadow
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.markdown.MarkdownView
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.reddit
import jp.trap.rucq.support.DateText
import jp.trap.rucq.support.NumberText

private fun display(q: Question, v: AnswerValue?): String = when (v) {
    is AnswerValue.Text -> v.value
    is AnswerValue.Number -> NumberText.format(v.value)
    is AnswerValue.Single -> q.options?.firstOrNull { it.id == v.optionId }?.content ?: ""
    is AnswerValue.Multiple -> q.options.orEmpty().filter { it.id in v.optionIds }.joinToString(", ") { it.content }
    null -> ""
}

/** rucQ-UI と同じ並べ方。自由記述と複数選択は 1 行を占め、それ以外は 2 つずつ並べる。 */
private fun units(questions: List<Question>): List<List<Question>> {
    data class Unit(val size: Int, val qs: MutableList<Question>)
    val units = mutableListOf<Unit>()
    for (q in questions) {
        val last = units.lastOrNull()
        when {
            q.type == QuestionKind.FreeText || q.type == QuestionKind.Multiple -> units += Unit(2, mutableListOf(q))
            last != null && last.size == 1 -> last.qs += q
            else -> units += Unit(1, mutableListOf(q))
        }
    }
    var i = units.size - 1
    while (i >= 0) {
        if (units[i].size == 1 && units[i].qs.size % 2 == 1) {
            val q = units[i].qs.removeAt(units[i].qs.lastIndex)
            units.add(i + 1, Unit(2, mutableListOf(q)))
            if (units[i].qs.isEmpty()) units.removeAt(i)
        }
        i -= 1
    }
    return units.flatMap { u -> if (u.size == 2) listOf(u.qs) else u.qs.chunked(2) }
}

@Composable
fun QuestionGroupPanel(camp: Camp, group: QuestionGroup, registered: Boolean) {
    var editing by remember(group.id) { mutableStateOf<Boolean?>(null) }
    val draft = remember(group.id) { mutableStateMapOf<Int, AnswerValue>() }
    var showAnswers by remember { mutableStateOf(false) }

    val savedValues: Map<Int, AnswerValue> = SendQueue.pendingAnswers(group.id)
        ?.reversed()?.associate { it.questionId to it.value }
        ?: Store.myAnswers(group.id).value.orEmpty().mapNotNull { a -> a.value?.let { a.questionId to it } }.toMap()
    val isAnswered = savedValues.isNotEmpty()
    val isOperable = Store.isOperable(camp)
    val isEditable = isOperable && group.questions.any { it.isOpen }
    val isReady = !registered || Store.myAnswers(group.id).value != null
    val inEditMode = editing ?: (isReady && !isAnswered && isOperable)
    val hasPublic = group.questions.any { it.isPublic }
    val rows = remember(group.questions) { units(group.questions) }

    fun draftValue(q: Question): AnswerValue? = when (q.type) {
        QuestionKind.FreeText -> draft[q.id] ?: AnswerValue.Text("")
        QuestionKind.Multiple -> draft[q.id] ?: AnswerValue.Multiple(emptyList())
        else -> draft[q.id]
    }
    val allChecked = group.questions.all { draftValue(it) != null }

    LaunchedEffect(inEditMode) {
        if (inEditMode) {
            draft.clear()
            draft.putAll(savedValues)
        }
    }

    val shape = RoundedCornerShape(6.dp)
    Column(Modifier.fillMaxWidth().cardShadow(shape).clip(shape).background(Color.White)) {
        if (inEditMode) {
            Row(Modifier.fillMaxWidth().background(RucQColor.primary).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(group.name, style = mplus(17, FontWeight.Bold).copy(letterSpacing = 1.7.sp), color = Color.White, modifier = Modifier.weight(1f))
                if (isAnswered) {
                    MDIIcon("close", size = 22.dp, color = Color.White, modifier = Modifier.testTag("closeQuestionGroup-${group.id}").flatClickable { editing = false })
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(DateText.day(DateText.jstDate(group.due)), style = reddit(15, FontWeight.Bold), color = Color.White)
                        MDIIcon("calendar-clock", size = 22.dp, color = Color.White)
                    }
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
                group.description?.takeIf { it.isNotEmpty() }?.let { MarkdownView(it, Modifier.padding(top = 4.dp)) }
                rows.forEach { unit ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                        unit.forEach { q ->
                            Box(Modifier.weight(1f)) {
                                EditField(q, draft[q.id]) { v -> if (v == null) draft.remove(q.id) else draft[q.id] = v }
                            }
                        }
                    }
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (hasPublic) AnswersLink(group.id) { showAnswers = true }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .testTag("saveAnswers-${group.id}")
                        .background(if (allChecked) RucQColor.primary else Color(0xFFFFB06B), RoundedCornerShape(5.dp))
                        .flatClickable(enabled = allChecked) {
                            val answers = group.questions.mapNotNull { q -> draftValue(q)?.let { AnswerRequest(q.type, q.id, it) } }
                            SendQueue.enqueue(PendingOp.Answers(camp.id, group.id, answers))
                            editing = false
                        }
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("保存", style = mplus(15, FontWeight.Bold).copy(letterSpacing = 1.5.sp), color = Color.White)
                    MDIIcon("check", size = 18.dp, color = Color.White)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().background(RucQColor.primaryLight).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(group.name, style = mplus(17, FontWeight.Bold).copy(letterSpacing = 1.7.sp), color = RucQColor.primary, modifier = Modifier.weight(1f))
                MDIIcon(
                    "square-edit-outline",
                    size = 22.dp,
                    color = RucQColor.primary,
                    modifier = Modifier
                        .testTag("editQuestionGroup-${group.id}")
                        .alpha(if (isEditable) 1f else 0.5f)
                        .flatClickable(enabled = isEditable) { editing = true },
                )
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
                rows.forEach { unit ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                        unit.forEach { q ->
                            Column(Modifier.weight(1f).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(q.title, style = mplus(12), color = RucQColor.label)
                                Text(
                                    if (isReady) display(q, savedValues[q.id]) else " ",
                                    style = mplus(16),
                                    color = Color.Black,
                                    modifier = Modifier.heightIn(min = 20.dp),
                                )
                                Spacer(Modifier.height(2.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(RucQColor.grayBorder))
                            }
                        }
                    }
                }
                if (hasPublic) Box(Modifier.padding(top = 14.dp)) { AnswersLink(group.id) { showAnswers = true } }
            }
        }
    }

    if (showAnswers) AnswersSheet(group.questions.filter { it.isPublic }) { showAnswers = false }
}


@Composable
private fun AnswersLink(groupId: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text(
            "参加者の回答を見る",
            style = mplus(12),
            color = RucQColor.link,
            modifier = Modifier.testTag("showAnswers-$groupId").flatClickable(onClick = onClick),
        )
    }
}

@Composable
private fun EditField(q: Question, value: AnswerValue?, onChange: (AnswerValue?) -> Unit) {
    Column(Modifier.fillMaxWidth().alpha(if (q.isOpen) 1f else 0.5f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (q.type) {
            QuestionKind.FreeText -> {
                val text = (value as? AnswerValue.Text)?.value ?: ""
                Floating(q, hasValue = text.isNotEmpty()) {
                    InputField(text, q.isOpen, KeyboardType.Text, "answer-${q.id}") { onChange(AnswerValue.Text(it)) }
                }
            }
            QuestionKind.FreeNumber -> {
                val number = (value as? AnswerValue.Number)?.value
                var text by remember(q.id) { mutableStateOf(number?.let(NumberText::format) ?: "") }
                LaunchedEffect(number) { if (text.toDoubleOrNull() != number) text = number?.let(NumberText::format) ?: "" }
                Floating(q, hasValue = value != null) {
                    InputField(text, q.isOpen, KeyboardType.Decimal, "answer-${q.id}") {
                        text = it
                        onChange(it.toDoubleOrNull()?.let(AnswerValue::Number))
                    }
                }
            }
            QuestionKind.Single -> {
                var open by remember { mutableStateOf(false) }
                Box {
                    Floating(q, hasValue = value != null, chevron = true, modifier = Modifier.flatClickable(enabled = q.isOpen) { open = true }) {
                        Text(display(q, value), style = mplus(16), color = Color.Black)
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        q.options.orEmpty().forEach { opt ->
                            DropdownMenuItem(text = { Text(opt.content, style = mplus(16)) }, onClick = {
                                open = false
                                onChange(AnswerValue.Single(opt.id))
                            })
                        }
                    }
                }
            }
            QuestionKind.Multiple -> {
                var open by remember { mutableStateOf(false) }
                val selected = (value as? AnswerValue.Multiple)?.optionIds.orEmpty()
                Box {
                    Floating(q, hasValue = display(q, value).isNotEmpty(), chevron = true, modifier = Modifier.flatClickable(enabled = q.isOpen) { open = true }) {
                        Text(display(q, value), style = mplus(16), color = Color.Black)
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        q.options.orEmpty().forEach { opt ->
                            val on = opt.id in selected
                            DropdownMenuItem(
                                text = { Text(opt.content, style = mplus(16)) },
                                leadingIcon = {
                                    Checkbox(on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = RucQColor.primary))
                                },
                                onClick = {
                                    val ids = if (on) selected - opt.id else selected + opt.id
                                    onChange(AnswerValue.Multiple(q.options.orEmpty().map { it.id }.filter { it in ids }))
                                },
                            )
                        }
                    }
                }
            }
        }
        q.description?.takeIf { it.isNotEmpty() }?.let { Text(it, style = mplus(11), color = RucQColor.label) }
    }
}

@Composable
private fun InputField(value: String, enabled: Boolean, keyboard: KeyboardType, tag: String, onChange: (String) -> Unit) {
    BasicTextField(
        value,
        onChange,
        enabled = enabled,
        singleLine = true,
        textStyle = mplus(16).copy(color = Color.Black),
        cursorBrush = SolidColor(Color.Black),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun Floating(
    q: Question,
    hasValue: Boolean,
    chevron: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isInput = q.type == QuestionKind.FreeText || q.type == QuestionKind.FreeNumber
    Column(modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (hasValue) Text(q.title, style = mplus(12), color = RucQColor.label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (hasValue || isInput) {
                    if (!hasValue && isInput) Text(q.title, style = mplus(16), color = RucQColor.label)
                    content()
                } else {
                    Text(q.title, style = mplus(16), color = RucQColor.label)
                }
            }
            if (chevron) Text("▼", fontSize = 9.sp, color = RucQColor.gray666)
        }
        BottomRule()
    }
}

@Composable
private fun ColumnScope.BottomRule() {
    Spacer(Modifier.height(2.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(RucQColor.fieldBorder))
}
