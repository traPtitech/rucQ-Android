package jp.trap.rucq.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.R
import jp.trap.rucq.data.AvatarCache
import jp.trap.rucq.support.DateText
import java.time.Instant

enum class PatternVariant { Light, Primary }

/** rucQ ロゴを -30° 傾けて敷き詰めた背景。 */
@Composable
fun BackgroundPattern(variant: PatternVariant, modifier: Modifier = Modifier) {
    val bg = if (variant == PatternVariant.Primary) RucQColor.primary else RucQColor.background
    val logoColor = if (variant == PatternVariant.Primary) RucQColor.patternOnPrimary else RucQColor.surface
    val logo: Painter = painterResource(R.drawable.logo_bg)
    Canvas(modifier.fillMaxSize()) {
        drawRect(bg)
        val unit = density
        val tileW = 1400f * unit
        val tileH = 1050f * unit
        val logoH = 1400f * 700f / 1700f * unit
        val filter = ColorFilter.tint(logoColor)
        translate(size.width / 2 + 2000 * unit, size.height / 2 + 2000 * unit) {
            rotate(-30f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                translate(-4000 * unit, -4000 * unit) {
                    for (layer in 0..1) {
                        val ox = if (layer == 0) 0f else 700f * unit
                        val oy = if (layer == 0) 0f else 525f * unit
                        var y = oy - tileH
                        while (y < 8000 * unit) {
                            var x = ox - tileW
                            while (x < 8000 * unit) {
                                translate(x, y + (tileH - logoH) / 2) {
                                    with(logo) { draw(androidx.compose.ui.geometry.Size(tileW, logoH), colorFilter = filter) }
                                }
                                x += tileW
                            }
                            y += tileH
                        }
                    }
                }
            }
        }
    }
}

/** 白い円形のアイコンボタン（閉じるボタンなど）。 */
@Composable
fun CircleIconButton(icon: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Color.Black) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp).dropShadow(CircleShape, Shadow(radius = 4.dp, color = Color.Black.copy(alpha = 0.12f), offset = DpOffset(0.dp, 1.dp))),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = color),
    ) { MDIIcon(icon, size = 24.dp, color = color) }
}

@Composable
fun ProminentIconButton(icon: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = RucQColor.primary, enabled: Boolean = true) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .dropShadow(CircleShape, Shadow(radius = 3.dp, color = RucQColor.primary.copy(alpha = 0.3f), offset = DpOffset(0.dp, 4.dp))),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = color, contentColor = Color.White,
            disabledContainerColor = color, disabledContentColor = Color.White,
        ),
    ) { MDIIcon(icon, size = 24.dp, color = Color.White) }
}

@Composable
fun Avatar(userId: String, modifier: Modifier = Modifier, size: Dp = 30.dp, border: Color? = null) {
    var image by remember(userId) { mutableStateOf(AvatarCache.cached(userId)) }
    LaunchedEffect(userId) { image = AvatarCache.image(userId) }
    Box(
        modifier
            .size(size)
            .then(if (border != null) Modifier.border(2.dp, border, CircleShape).padding(1.dp) else Modifier)
            .clip(CircleShape)
            .background(RucQColor.avatarPlaceholder)
            .semantics { contentDescription = "@$userId" },
    ) {
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
fun NavHeader(title: String, isArchived: Boolean, onBackToTop: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(54.dp).padding(start = 8.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(if (isArchived) R.drawable.camp_icon_archived else R.drawable.camp_icon),
            null,
            Modifier.size(54.dp),
        )
        Text(
            title,
            style = mplus(24, FontWeight.Bold),
            color = if (isArchived) RucQColor.archivedIcon else RucQColor.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp).testTag("headerMenu")) {
                MDIIcon("dots-vertical", color = RucQColor.primary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("トップページに戻る", style = mplus(16)) },
                    leadingIcon = { MDIIcon("home", color = RucQColor.secondary) },
                    onClick = {
                        menu = false
                        onBackToTop()
                    },
                )
            }
        }
    }
}

@Composable
fun RetryView(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 200.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("読み込みに失敗しました", style = mplus(14, FontWeight.Bold))
        Text(
            "再試行",
            style = mplus(13, FontWeight.Bold),
            color = RucQColor.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, RucQColor.primary, RoundedCornerShape(4.dp))
                .clickable(onClick = onRetry)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun StaleBadge(fetchedAt: Instant?) {
    if (fetchedAt == null) return
    Text(
        "最終更新 ${DateText.displayDate(fetchedAt)}",
        style = mplus(11),
        color = RucQColor.label,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
fun LoadingWithText(message: String) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 300.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = RucQColor.primary, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
        Text(message, style = mplus(14), color = RucQColor.secondary)
    }
}

@Composable
fun EmptyStateView(icon: String, message: String) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 400.dp).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MDIIcon(icon, size = 64.dp)
        Text(message, style = mplus(16, FontWeight.Bold), textAlign = TextAlign.Center)
    }
}

/** ラベルが値の上に縮んで載る、下線だけの入力欄。値が無いときはラベルを値の位置に出す。 */
@Composable
fun UnderlinedField(
    label: String,
    hasValue: Boolean,
    modifier: Modifier = Modifier,
    icon: String? = null,
    labelSize: Int = 11,
    showsChevron: Boolean = false,
    dimmed: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    Column(modifier.alpha(if (dimmed) 0.5f else 1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (hasValue) Text(label, style = mplus(labelSize), color = RucQColor.label)
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) MDIIcon(icon, size = 20.dp, color = RucQColor.secondary)
            if (hasValue) content() else Text(label, style = mplus(16), color = RucQColor.label)
            Spacer(Modifier.weight(1f))
            if (showsChevron) Text("▼", fontSize = 9.sp, color = RucQColor.gray666)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(RucQColor.fieldBorder))
    }
}

/** 押下中だけ少し薄くなるクリック（iOS の FlatButtonStyle 相当）。 */
@Composable
fun Modifier.flatClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    return alpha(if (pressed) 0.8f else 1f).clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

@Composable
fun FlowAvatars(ids: List<String>, size: Dp, spacing: Dp) {
    FlowLayout(spacing) { ids.forEach { Avatar(it, size = size) } }
}

/** 上端に固定するバーと、その下に重ならないように並ぶ本文。 */
@Composable
fun TopBarScaffold(bar: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.92f))) { bar() }
        content()
    }
}

