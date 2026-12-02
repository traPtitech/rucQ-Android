package jp.trap.rucq.features.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.api.CampEvent
import jp.trap.rucq.api.DurationEvent
import jp.trap.rucq.design.Avatar
import jp.trap.rucq.design.CircleIconButton
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.color
import jp.trap.rucq.design.markdown.MarkdownView
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.reddit
import jp.trap.rucq.support.DateText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailSheet(event: CampEvent, canEdit: Boolean, onDismiss: () -> Unit, onEdit: () -> Unit) {
    val textColor = if (event.isMoment) Color.Black else Color.White
    val timeText = if (event.isMoment) {
        DateText.timeNoPad(event.startTime)
    } else {
        "${DateText.timeNoPad(event.startTime)} - ${DateText.timeNoPad(event.endTime)}"
    }
    val organizer = (event as? DurationEvent)?.organizerId ?: "traP"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp)) {
                CircleIconButton("close", onClick = onDismiss, modifier = Modifier.testTag("closeEventDetail"))
                Spacer(Modifier.weight(1f))
                if (canEdit && event is DurationEvent) {
                    CircleIconButton("square-edit-outline", onClick = onEdit, color = event.color, modifier = Modifier.testTag("editEvent"))
                }
            }
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 44.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().background(event.color, RoundedCornerShape(6.dp)).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(event.name, style = mplus(24, FontWeight.Bold).copy(letterSpacing = 0.48.sp), color = textColor)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${DateText.dayNoPad(event.startTime)} (${DateText.weekday(event.startTime)})", style = reddit(14, FontWeight.Bold), color = textColor)
                        Text(timeText, style = reddit(14, FontWeight.Bold), color = textColor)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        MDIIcon("map-marker-outline", size = 16.dp, color = textColor)
                        Text(event.location, style = mplus(14, FontWeight.Bold), color = textColor)
                    }
                }
                MarkdownView(event.description, Modifier.padding(horizontal = 4.dp), bodySize = 15, lineHeight = 1.6f)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(RucQColor.organizerBackground, RoundedCornerShape(5.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("主催", style = mplus(12, FontWeight.Bold), color = RucQColor.organizerLabel)
                    Avatar(organizer, size = 26.dp)
                    Text("@$organizer", style = mplus(15, FontWeight.Medium), color = Color.Black)
                }
            }
        }
    }
}
