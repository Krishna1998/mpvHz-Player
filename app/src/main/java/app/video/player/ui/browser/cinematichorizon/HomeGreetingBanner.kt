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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.background.FestivalDates
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppWallpaperActive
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
  val showFestival by appearancePreferences.showIndianFestivalWishes.collectAsState()
  val wallpaperActive = LocalAppWallpaperActive.current
  val isDark = rememberSurfaceIsDark()
  val reducedMotion = AppMotion.shouldReduceMotion()

  val today = remember { LocalDate.now() }
  val timeGreeting = remember { currentTimeGreeting() }
  val festivalWish = remember(today) { IndianFestivalCalendar.todayWish(today) }

  val activeFestival = if (showFestival) festivalWish else null

  // Option C: permanent minimal borderless text greeting (never dismissed, no card box or gradient).
  AnimatedVisibility(
    visible = true,
    enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(220)) + expandVertically(tween(240)),
    exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(160)) + shrinkVertically(tween(200)),
  ) {
    val emoji = activeFestival?.emoji ?: timeGreeting.emoji
    val title = activeFestival?.title ?: timeGreeting.title
    val subtitle =
      if (activeFestival != null) "${timeGreeting.title} • ${activeFestival.subtitle}"
      else timeGreeting.subtitle
    val useLightInk = wallpaperActive && isDark
    val useDarkInk = wallpaperActive && !isDark
    val textShadow =
      when {
        useLightInk ->
          Shadow(
            color = Color.Black.copy(alpha = 0.78f),
            offset = Offset(0f, 1.5f),
            blurRadius = 6f,
          )
        useDarkInk ->
          Shadow(
            color = Color.White.copy(alpha = 0.72f),
            offset = Offset(0f, 1f),
            blurRadius = 4f,
          )
        else -> null
      }

    Row(
      modifier = modifier
        .fillMaxWidth()
        .padding(horizontal = 4.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Show emblem only on festivals; keep everyday greetings clean text-only.
      if (activeFestival != null) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(
              when {
                useLightInk -> Color.Black.copy(alpha = 0.42f)
                useDarkInk -> Color.White.copy(alpha = 0.56f)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
              },
            )
            .then(
              if (wallpaperActive) {
                Modifier.border(
                  BorderStroke(0.8.dp, if (useLightInk) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)),
                  CircleShape,
                )
              } else {
                Modifier
              },
            ),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = emoji,
            fontSize = 22.sp,
          )
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall.copy(
            fontSize = 24.sp,
            lineHeight = 29.sp,
            letterSpacing = (-0.3).sp,
            shadow = textShadow,
          ),
          fontWeight = FontWeight.ExtraBold,
          color = when {
            useLightInk -> Color.White
            useDarkInk -> Color(0xFF111318)
            else -> MaterialTheme.colorScheme.onSurface
          },
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            shadow = textShadow,
          ),
          fontWeight = FontWeight.Medium,
          color = when {
            useLightInk -> Color.White.copy(alpha = 0.85f)
            useDarkInk -> Color(0xFF111318).copy(alpha = 0.78f)
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          },
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
        )
      }
    }
  }
}
