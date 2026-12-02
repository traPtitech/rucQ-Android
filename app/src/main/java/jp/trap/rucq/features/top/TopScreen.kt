package jp.trap.rucq.features.top

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import jp.trap.rucq.R
import jp.trap.rucq.api.AppConfig
import jp.trap.rucq.api.Camp
import jp.trap.rucq.data.Store
import jp.trap.rucq.design.BackgroundPattern
import jp.trap.rucq.design.MDIIcon
import jp.trap.rucq.design.PatternVariant
import jp.trap.rucq.design.RucQColor
import jp.trap.rucq.design.flatClickable
import jp.trap.rucq.design.mplus
import jp.trap.rucq.design.markdown.bodyStyle
import jp.trap.rucq.support.DateText
import kotlinx.coroutines.launch

private fun Camp.range() = "${DateText.dayNoPad(startDate)} - ${DateText.dayNoPad(endDate)}"

@Composable
fun TopScreen(onOpen: (Camp) -> Unit, onRetry: () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        BackgroundPattern(PatternVariant.Primary)
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    Store.camps.load(force = true)
                    refreshing = false
                }
            },
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val viewport = maxHeight
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = viewport)
                            .padding(horizontal = 16.dp, vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Image(painterResource(R.drawable.logo_white), null, Modifier.size(273.dp, 104.dp))
                        Content(onOpen, onRetry)
                    }
                }
            }
        }
        Text(
            "rucQ-Android v${AppConfig.version}",
            style = mplus(15),
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun Content(onOpen: (Camp) -> Unit, onRetry: () -> Unit) {
    val latest = Store.latestCamp
    when {
        latest != null -> {
            var menu by remember { mutableStateOf(false) }
            Row(
                Modifier
                    .padding(top = 30.dp)
                    .size(315.dp, 40.dp)
                    .dropShadow(RoundedCornerShape(6.dp), Shadow(3.dp, Color.Black.copy(alpha = 0.2f), offset = DpOffset(0.dp, 2.dp)))
                    .background(Color.White, RoundedCornerShape(6.dp))
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).fillMaxHeight().testTag("latestCamp").flatClickable { onOpen(latest) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        latest.name, style = mplus(17, FontWeight.Bold), color = Color(0xFF1A1A1A),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(latest.range(), style = mplus(15), color = Color(0xFF1A1A1A))
                }
                Box(Modifier.fillMaxHeight()) {
                    Box(
                        Modifier.fillMaxHeight().testTag("campMenu").flatClickable { menu = true }.padding(start = 10.dp, end = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { MDIIcon("chevron-right", size = 18.dp, color = Color(0xFF1A1A1A)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        Store.publishedCamps.filter { !it.isEnded() }.forEach { camp ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(camp.name, style = mplus(16))
                                        Text(camp.range(), style = mplus(13), color = RucQColor.label)
                                    }
                                },
                                onClick = {
                                    menu = false
                                    onOpen(camp)
                                },
                            )
                        }
                    }
                }
            }

            val archives = Store.publishedCamps.drop(1)
            if (archives.isNotEmpty()) {
                Text("合宿アーカイブ", style = mplus(17, FontWeight.Bold), color = Color.White, modifier = Modifier.padding(top = 34.dp))
                Column(Modifier.padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    archives.forEach { camp ->
                        Row(
                            Modifier
                                .size(315.dp, 40.dp)
                                .border(2.dp, Color.White, RoundedCornerShape(5.dp))
                                .flatClickable { onOpen(camp) }
                                .padding(horizontal = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                camp.name, style = mplus(17), color = Color.White, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(camp.range(), style = mplus(15), color = Color.White)
                        }
                    }
                }
            }
        }
        Store.camps.value != null -> Row(
            Modifier
                .padding(top = 32.dp)
                .width(358.dp)
                .background(RucQColor.errorBanner, RoundedCornerShape(6.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.mdi_close_circle), null, Modifier.size(24.dp))
            Text(
                "最新の合宿が見つかりませんでした。\n管理者にお問い合わせください",
                style = bodyStyle(14, 1.5f),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
        }
        Store.camps.showsRetry -> Text(
            "再試行",
            style = mplus(15, FontWeight.Bold),
            color = Color.White,
            modifier = Modifier
                .padding(top = 32.dp)
                .border(2.dp, Color.White, RoundedCornerShape(5.dp))
                .flatClickable(onClick = onRetry)
                .padding(horizontal = 20.dp, vertical = 8.dp),
        )
        else -> CircularProgressIndicator(color = Color.White, modifier = Modifier.padding(top = 32.dp).size(28.dp), strokeWidth = 3.dp)
    }
}

