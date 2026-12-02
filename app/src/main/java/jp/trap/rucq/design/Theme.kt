package jp.trap.rucq.design

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import jp.trap.rucq.R
import jp.trap.rucq.api.CampEvent
import jp.trap.rucq.api.DurationEvent
import jp.trap.rucq.api.EventColor
import jp.trap.rucq.api.MomentEvent
import jp.trap.rucq.api.OfficialEvent
import jp.trap.rucq.api.RoomStatusKind

object RucQColor {
    val background = Color(0xFFF6F6F6)
    val surface = Color.White
    val primary = Color(0xFFFF7300)
    val primaryLight = Color(0xFFFFE5C9)
    val patternOnPrimary = Color(0xFFFF8200)
    val secondary = Color(0xFF444444)
    val line = Color(0xFFC0C0C0)
    val link = Color(0xFF0066FF)
    val archivedIcon = Color(0xFF8D8D8D)
    val grayBorder = Color(0xFFE0E0E0)
    val fieldBorder = Color(0xFF949494)
    val label = Color(0xFF6B6B6B)
    val avatarPlaceholder = Color(0xFFC7C7CC)
    val errorBanner = Color(0xFFB00020)
    val danger = Color(0xFFDE0000)
    val green = Color(0xFF4CAF50)
    val red = Color(0xFFF44336)
    val grey = Color(0xFF9E9E9E)
    val blue = Color(0xFF2196F3)
    val blueLight = Color(0xFFBBDEFB)
    val pink = Color(0xFFFF80AB)
    val indigo = Color(0xFF3F51B5)
    val gray666 = Color(0xFF666666)
    val organizerBackground = Color(0xFFF2F2F7)
    val organizerLabel = Color(0xFF6B6B73)
    val tocDivider = Color(0xFFBFBFBF)
    val tabTint = Color(0xFFFF8D28)
}

val EventColor.color: Color
    get() = when (this) {
        EventColor.Orange -> Color(0xFFFB8C00)
        EventColor.Green -> Color(0xFF4CAF50)
        EventColor.Red -> Color(0xFFF44336)
        EventColor.Blue -> Color(0xFF2196F3)
        EventColor.Purple -> Color(0xFF9C27B0)
        EventColor.Pink -> Color(0xFFFF80AB)
    }

val CampEvent.color: Color
    get() = when (this) {
        is DurationEvent -> displayColor.color
        is OfficialEvent -> RucQColor.indigo
        is MomentEvent -> Color.White
    }

fun roomStatusColor(type: RoomStatusKind?): Color = when (type) {
    RoomStatusKind.Active -> RucQColor.green
    RoomStatusKind.Inactive -> RucQColor.red
    null -> RucQColor.grey
}

private val MPlus = FontFamily(
    Font(R.font.mplus2_400, FontWeight.Normal),
    Font(R.font.mplus2_500, FontWeight.Medium),
    Font(R.font.mplus2_700, FontWeight.Bold),
)

private val Reddit = FontFamily(
    Font(R.font.reddit_sans_400, FontWeight.Normal),
    Font(R.font.reddit_sans_600, FontWeight.SemiBold),
    Font(R.font.reddit_sans_700, FontWeight.Bold),
)

private val Code = FontFamily(Font(R.font.mplus_code_500, FontWeight.Medium))

fun mplus(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = MPlus, fontSize = size.sp, fontWeight = weight)
fun reddit(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Reddit, fontSize = size.sp, fontWeight = weight)
fun code(size: Int, weight: FontWeight = FontWeight.Medium) = TextStyle(fontFamily = Code, fontSize = size.sp, fontWeight = weight)

/** iOS 版と同じく文字サイズを端末設定で拡大しない（固定高さのレイアウトを崩さないため）。 */
@Composable
fun RucQTheme(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = RucQColor.primary,
            onPrimary = Color.White,
            primaryContainer = RucQColor.primaryLight,
            secondary = RucQColor.secondary,
            background = RucQColor.background,
            surface = RucQColor.surface,
            surfaceContainerLow = RucQColor.surface,
            error = RucQColor.danger,
        ),
        typography = MaterialTheme.typography.run {
            copy(
                bodyLarge = bodyLarge.copy(fontFamily = MPlus),
                bodyMedium = bodyMedium.copy(fontFamily = MPlus),
                labelLarge = labelLarge.copy(fontFamily = MPlus),
                labelMedium = labelMedium.copy(fontFamily = MPlus),
                titleLarge = titleLarge.copy(fontFamily = MPlus),
                headlineSmall = headlineSmall.copy(fontFamily = MPlus),
            )
        },
    ) {
        CompositionLocalProvider(LocalDensity provides Density(density.density, 1f), content = content)
    }
}

private val mdiIcons = mapOf(
    "account-circle" to R.drawable.mdi_account_circle,
    "account-circle-outline" to R.drawable.mdi_account_circle_outline,
    "alert-circle-outline" to R.drawable.mdi_alert_circle_outline,
    "archive" to R.drawable.mdi_archive,
    "book-open-blank-variant" to R.drawable.mdi_book_open_blank_variant,
    "book-open-blank-variant-outline" to R.drawable.mdi_book_open_blank_variant_outline,
    "calendar-blank" to R.drawable.mdi_calendar_blank,
    "calendar-clock" to R.drawable.mdi_calendar_clock,
    "check" to R.drawable.mdi_check,
    "check-circle-outline" to R.drawable.mdi_check_circle_outline,
    "chevron-down" to R.drawable.mdi_chevron_down,
    "chevron-right" to R.drawable.mdi_chevron_right,
    "chevron-up" to R.drawable.mdi_chevron_up,
    "clock" to R.drawable.mdi_clock,
    "clock-outline" to R.drawable.mdi_clock_outline,
    "clock-time-four-outline" to R.drawable.mdi_clock_time_four_outline,
    "close" to R.drawable.mdi_close,
    "close-circle" to R.drawable.mdi_close_circle,
    "close-circle-outline" to R.drawable.mdi_close_circle_outline,
    "crown-outline" to R.drawable.mdi_crown_outline,
    "currency-jpy" to R.drawable.mdi_currency_jpy,
    "dots-vertical" to R.drawable.mdi_dots_vertical,
    "email" to R.drawable.mdi_email,
    "email-outline" to R.drawable.mdi_email_outline,
    "eye" to R.drawable.mdi_eye,
    "format-bold" to R.drawable.mdi_format_bold,
    "format-italic" to R.drawable.mdi_format_italic,
    "format-list-checks" to R.drawable.mdi_format_list_checks,
    "format-strikethrough" to R.drawable.mdi_format_strikethrough,
    "hand-back-left-outline" to R.drawable.mdi_hand_back_left_outline,
    "history" to R.drawable.mdi_history,
    "home" to R.drawable.mdi_home,
    "information-outline" to R.drawable.mdi_information_outline,
    "map-marker-outline" to R.drawable.mdi_map_marker_outline,
    "minus-circle-outline" to R.drawable.mdi_minus_circle_outline,
    "plus" to R.drawable.mdi_plus,
    "square-edit-outline" to R.drawable.mdi_square_edit_outline,
    "view-grid" to R.drawable.mdi_view_grid,
    "view-grid-outline" to R.drawable.mdi_view_grid_outline,
)

/** Material Design Icons（rucQ-UI と同じアイコン）。名前は `mdi-` を除いたもの。 */
@Composable
fun MDIIcon(name: String, size: Dp = 24.dp, color: Color = Color.Black, modifier: Modifier = Modifier) {
    Icon(painterResource(mdiIcons.getValue(name)), contentDescription = null, tint = color, modifier = modifier.size(size))
}

fun Modifier.cardShadow(shape: Shape): Modifier =
    dropShadow(shape, Shadow(radius = 2.dp, color = Color.Black.copy(alpha = 0.12f), offset = DpOffset(0.dp, 2.dp)))
