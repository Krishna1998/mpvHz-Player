/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.cinematichorizon

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.background.FestivalDates
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.theme.AppMotion
import org.koin.compose.koinInject
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay

private data class HomeFestivalWish(
  val id: String,
  val title: String,
  val subtitle: String,
  val emoji: String,
  val accentColor: Color,
)

private object IndianFestivalCalendar {
  private val eidUlFitr: Map<Int, LocalDate> = mapOf(
    2025 to LocalDate.of(2025, 3, 31),
    2026 to LocalDate.of(2026, 3, 21),
    2027 to LocalDate.of(2027, 3, 10),
    2028 to LocalDate.of(2028, 2, 27),
    2029 to LocalDate.of(2029, 2, 15),
    2030 to LocalDate.of(2030, 2, 5),
    2031 to LocalDate.of(2031, 1, 25),
  )

  private val eidUlAdha: Map<Int, LocalDate> = mapOf(
    2025 to LocalDate.of(2025, 6, 7),
    2026 to LocalDate.of(2026, 5, 27),
    2027 to LocalDate.of(2027, 5, 17),
    2028 to LocalDate.of(2028, 5, 5),
    2029 to LocalDate.of(2029, 4, 24),
    2030 to LocalDate.of(2030, 4, 14),
    2031 to LocalDate.of(2031, 4, 3),
  )

  private val rakshaBandhan: Map<Int, LocalDate> = mapOf(
    2025 to LocalDate.of(2025, 8, 9),
    2026 to LocalDate.of(2026, 8, 28),
    2027 to LocalDate.of(2027, 8, 17),
    2028 to LocalDate.of(2028, 8, 5),
    2029 to LocalDate.of(2029, 8, 24),
    2030 to LocalDate.of(2030, 8, 13),
    2031 to LocalDate.of(2031, 8, 2),
  )

  private val janmashtami: Map<Int, LocalDate> = mapOf(
    2025 to LocalDate.of(2025, 8, 16),
    2026 to LocalDate.of(2026, 9, 4),
    2027 to LocalDate.of(2027, 8, 25),
    2028 to LocalDate.of(2028, 8, 13),
    2029 to LocalDate.of(2029, 9, 1),
    2030 to LocalDate.of(2030, 8, 21),
    2031 to LocalDate.of(2031, 8, 10),
  )

  private val ganeshChaturthi: Map<Int, LocalDate> = mapOf(
    2025 to LocalDate.of(2025, 8, 27),
    2026 to LocalDate.of(2026, 9, 14),
    2027 to LocalDate.of(2027, 9, 4),
    2028 to LocalDate.of(2028, 8, 23),
    2029 to LocalDate.of(2029, 9, 11),
    2030 to LocalDate.of(2030, 9, 1),
    2031 to LocalDate.of(2031, 8, 21),
  )

  private val dussehra: Map<Int, LocalDate> = mapOf(
    2025 to LocalDate.of(2025, 10, 2),
    2026 to LocalDate.of(2026, 10, 20),
    2027 to LocalDate.of(2027, 10, 9),
    2028 to LocalDate.of(2028, 9, 27),
    2029 to LocalDate.of(2029, 10, 16),
    2030 to LocalDate.of(2030, 10, 6),
    2031 to LocalDate.of(2031, 10, 25),
  )

  private val chhathPuja: Map<Int, LocalDate> = mapOf(
    2025 to LocalDate.of(2025, 10, 27),
    2026 to LocalDate.of(2026, 11, 15),
    2027 to LocalDate.of(2027, 11, 4),
    2028 to LocalDate.of(2028, 10, 23),
    2029 to LocalDate.of(2029, 11, 11),
    2030 to LocalDate.of(2030, 11, 1),
    2031 to LocalDate.of(2031, 11, 20),
  )

  fun todayWish(date: LocalDate = LocalDate.now()): HomeFestivalWish? {
    val y = date.year
    val md = MonthDay.from(date)
    return when {
      FestivalDates.diwali[y]?.let { date in it.minusDays(2)..it.plusDays(2) } == true ->
        HomeFestivalWish("diwali", "Happy Diwali", "Festival of Lights!", "\uD83E\uDE94", Color(0xFFFFB74D))
      FestivalDates.holi[y]?.let { date in it.minusDays(1)..it } == true ->
        HomeFestivalWish("holi", "Happy Holi", "Festival of Colors!", "\uD83C\uDFA8", Color(0xFFFF5CA8))
      md == MonthDay.of(1, 26) ->
        HomeFestivalWish("republic_day", "Happy Republic Day", "26 January Special", "\uD83C\uDDEE\uD83C\uDDF3", Color(0xFFFF9933))
      md == MonthDay.of(8, 15) ->
        HomeFestivalWish("independence_day", "Happy Independence Day", "15 August Special", "\uD83C\uDDEE\uD83C\uDDF3", Color(0xFFFF9933))
      md in MonthDay.of(1, 13)..MonthDay.of(1, 15) ->
        HomeFestivalWish("sankranti", "Happy Makar Sankranti", "Lohri & Pongal Wishes!", "\uD83C\uDF3E", Color(0xFFFFCA28))
      eidUlFitr[y]?.let { date == it } == true ->
        HomeFestivalWish("eid_fitr", "Eid Mubarak", "Wishing you joy & peace!", "\uD83C\uDF19", Color(0xFFFFD54F))
      eidUlAdha[y]?.let { date == it } == true ->
        HomeFestivalWish("eid_adha", "Eid-ul-Adha Mubarak", "Warm wishes to you!", "\uD83C\uDF19", Color(0xFFFFD54F))
      rakshaBandhan[y]?.let { date == it } == true ->
        HomeFestivalWish("rakhi", "Happy Raksha Bandhan", "Celebrating the bond!", "\uD83C\uDF80", Color(0xFFF06292))
      janmashtami[y]?.let { date == it } == true ->
        HomeFestivalWish("janmashtami", "Happy Janmashtami", "Jai Shri Krishna!", "\uD83E\uDD9A", Color(0xFF4FC3F7))
      ganeshChaturthi[y]?.let { date == it } == true ->
        HomeFestivalWish("ganesh", "Ganpati Bappa Morya", "Happy Ganesh Chaturthi!", "\uD83D\uDE4F", Color(0xFFFFA726))
      dussehra[y]?.let { date == it } == true ->
        HomeFestivalWish("dussehra", "Happy Dussehra", "Victory of Good over Evil!", "\uD83C\uDFF9", Color(0xFFFF8A65))
      chhathPuja[y]?.let { date == it } == true ->
        HomeFestivalWish("chhath", "Happy Chhath Puja", "Jai Chhathi Maiya!", "\uD83C\uDF05", Color(0xFFFFB74D))
      md == MonthDay.of(12, 25) ->
        HomeFestivalWish("christmas", "Merry Christmas", "Warm wishes to you!", "\uD83C\uDF84", Color(0xFFEF5350))
      md == MonthDay.of(12, 31) || md == MonthDay.of(1, 1) ->
        HomeFestivalWish("new_year", "Happy New Year", "Cheers to a great year!", "\uD83C\uDF86", Color(0xFF7C4DFF))
      else -> null
    }
  }
}

private data class TimeGreeting(
  val id: String,
  val title: String,
  val subtitle: String,
  val emoji: String,
)

private fun currentTimeGreeting(hour: Int = LocalTime.now().hour): TimeGreeting =
  when (hour) {
    in 5..11 -> TimeGreeting("morning", "Good Morning", "Start your day with great media", "\u2600\uFE0F")
    in 12..16 -> TimeGreeting("afternoon", "Good Afternoon", "Hope you're having a great day", "\uD83C\uDF24\uFE0F")
    in 17..20 -> TimeGreeting("evening", "Good Evening", "Time to unwind & enjoy", "\uD83C\uDF06")
    else -> TimeGreeting("night", "Good Night", "Relax with music or a movie", "\uD83C\uDF19")
  }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeGreetingBanner(
  modifier: Modifier = Modifier,
) {
  val appearancePreferences = koinInject<AppearancePreferences>()
  val showDaily by appearancePreferences.showDailyGreeting.collectAsState()
  val showFestival by appearancePreferences.showIndianFestivalWishes.collectAsState()
  val dismissedKey by appearancePreferences.dismissedGreetingKey.collectAsState()
  val borderScale = rememberSurfaceBorderScale()
  val reducedMotion = AppMotion.shouldReduceMotion()

  val today = remember { LocalDate.now() }
  val timeGreeting = remember { currentTimeGreeting() }
  val festivalWish = remember(today) { IndianFestivalCalendar.todayWish(today) }

  val activeFestival = if (showFestival) festivalWish else null
  val activeDaily = if (showDaily) timeGreeting else null

  val dismissKey =
    when {
      activeFestival != null -> "${today}:${activeFestival.id}"
      activeDaily != null -> "${today}:daily"
      else -> ""
    }

  val shouldShow = dismissKey.isNotEmpty() && dismissedKey != dismissKey

  AnimatedVisibility(
    visible = shouldShow,
    enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(220)) + expandVertically(tween(240)),
    exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(160)) + shrinkVertically(tween(200)),
  ) {
    val accent = activeFestival?.accentColor ?: MaterialTheme.colorScheme.primary
    val primary = MaterialTheme.colorScheme.primary
    val emoji = activeFestival?.emoji ?: activeDaily?.emoji.orEmpty()
    val title = activeFestival?.title ?: activeDaily?.title.orEmpty()
    val subtitle =
      when {
        activeFestival != null && activeDaily != null -> "${activeDaily.title} • ${activeFestival.subtitle}"
        activeFestival != null -> activeFestival.subtitle
        else -> activeDaily?.subtitle.orEmpty()
      }
    val shape = RoundedCornerShape(18.dp)
    val bgBrush = remember(accent, primary) {
      Brush.horizontalGradient(
        colors = listOf(
          accent.copy(alpha = 0.20f),
          primary.copy(alpha = 0.12f),
        ),
      )
    }

    val interfaceStyle = rememberSurfaceInterfaceStyle()
    val isDark = rememberSurfaceIsDark()
    val bannerColor = interfaceStyle.styledSolidBackground(
      isDark = isDark,
      fallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
    )
    val bannerBorder = interfaceStyle.styledBorderStroke(isDark, borderScale)
      ?: if (borderScale > 0f && interfaceStyle != app.video.player.preferences.SurfaceInterfaceStyle.MaterialExpressive) {
        BorderStroke(0.85.dp, accent.copy(alpha = 0.30f * borderScale))
      } else {
        null
      }
    Surface(
      modifier = modifier,
      shape = shape,
      color = bannerColor,
      border = bannerBorder,
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(bgBrush)
          .padding(start = 12.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.18f)),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = emoji,
            fontSize = 18.sp,
          )
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
          )
        }

        Box(
          modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
            .clickable { appearancePreferences.dismissedGreetingKey.set(dismissKey) },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Close,
            contentDescription = "Hide greeting for today",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp),
          )
        }
      }
    }
  }
}
