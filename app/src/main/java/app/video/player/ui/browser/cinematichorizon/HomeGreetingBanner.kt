/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.cinematichorizon

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.R
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.background.FestivalDates
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import org.koin.compose.koinInject
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private data class HomeFestivalWish(
  val id: String,
  val title: String,
  val subtitle: String,
  val accentColor: Color,
  val warmColor: Color,
  @DrawableRes val artworkRes: Int,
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
        HomeFestivalWish("diwali", "Happy Diwali", "Festival of Lights!", Color(0xFFFFB74D), Color(0xFFFEF08A), R.drawable.festival_banner_diwali)
      FestivalDates.holi[y]?.let { date in it.minusDays(1)..it } == true ->
        HomeFestivalWish("holi", "Happy Holi", "Festival of Colors!", Color(0xFFFF5CA8), Color(0xFFFDE047), R.drawable.festival_banner_holi)
      md == MonthDay.of(1, 26) ->
        HomeFestivalWish("republic_day", "Happy Republic Day", "26 January Special", Color(0xFFFF9933), Color(0xFFFFB74D), R.drawable.festival_banner_india)
      md == MonthDay.of(8, 15) ->
        HomeFestivalWish("independence_day", "Happy Independence Day", "15 August Special", Color(0xFFFF9933), Color(0xFFFFB74D), R.drawable.festival_banner_india)
      md in MonthDay.of(1, 13)..MonthDay.of(1, 15) ->
        HomeFestivalWish("sankranti", "Happy Makar Sankranti", "Lohri & Pongal Wishes!", Color(0xFFFFCA28), Color(0xFFFDE68A), R.drawable.festival_banner_sankranti)
      eidUlFitr[y]?.let { date == it } == true ->
        HomeFestivalWish("eid_fitr", "Eid Mubarak", "Wishing you joy & peace!", Color(0xFF2DD4BF), Color(0xFFFDE68A), R.drawable.festival_banner_eid)
      eidUlAdha[y]?.let { date == it } == true ->
        HomeFestivalWish("eid_adha", "Eid-ul-Adha Mubarak", "Warm wishes to you!", Color(0xFF2DD4BF), Color(0xFFFDE68A), R.drawable.festival_banner_eid)
      rakshaBandhan[y]?.let { date == it } == true ->
        HomeFestivalWish("rakhi", "Happy Raksha Bandhan", "Celebrating the bond!", Color(0xFFF06292), Color(0xFFFCE7F3), R.drawable.festival_banner_rakhi)
      janmashtami[y]?.let { date == it } == true ->
        HomeFestivalWish("janmashtami", "Happy Janmashtami", "Jai Shri Krishna!", Color(0xFF4FC3F7), Color(0xFFBAE6FD), R.drawable.festival_banner_janmashtami)
      ganeshChaturthi[y]?.let { date == it } == true ->
        HomeFestivalWish("ganesh", "Ganpati Bappa Morya", "Happy Ganesh Chaturthi!", Color(0xFFFFA726), Color(0xFFFDE68A), R.drawable.festival_banner_ganesh)
      dussehra[y]?.let { date == it } == true ->
        HomeFestivalWish("dussehra", "Happy Dussehra", "Victory of Good over Evil!", Color(0xFFFF8A65), Color(0xFFFDBA74), R.drawable.festival_banner_dussehra)
      chhathPuja[y]?.let { date == it } == true ->
        HomeFestivalWish("chhath", "Happy Chhath Puja", "Jai Chhathi Maiya!", Color(0xFFFFB74D), Color(0xFFFEF08A), R.drawable.festival_banner_chhath)
      md == MonthDay.of(12, 25) ->
        HomeFestivalWish("christmas", "Merry Christmas", "Warm wishes to you!", Color(0xFFEF5350), Color(0xFFFDE68A), R.drawable.festival_banner_christmas)
      md == MonthDay.of(12, 31) || md == MonthDay.of(1, 1) ->
        HomeFestivalWish("new_year", "Happy New Year", "Cheers to a great year!", Color(0xFFA78BFA), Color(0xFFFDE68A), R.drawable.festival_banner_new_year)
      else -> null
    }
  }
}

private data class TimeGreeting(
  val id: String,
  val title: String,
  val subtitle: String,
  val softColor: Color,
  val warmColor: Color,
)

private val INLINE_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
private val DAY_OF_WEEK_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
private val MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

private fun currentTimeGreeting(hour: Int = LocalTime.now().hour): TimeGreeting =
  when (hour) {
    in 5..11 -> TimeGreeting("morning", "Good Morning", "Start your day with great media", Color(0xFFFDE68A), Color(0xFFFEF08A))
    in 12..16 -> TimeGreeting("afternoon", "Good Afternoon", "Hope you're having a great day", Color(0xFFBAE6FD), Color(0xFFF0F9FF))
    in 17..20 -> TimeGreeting("evening", "Good Evening", "Time to unwind & enjoy", Color(0xFFFDBA74), Color(0xFFFDE68A))
    else -> TimeGreeting("night", "Good Night", "Relax with music or a movie", Color(0xFFD6BCFA), Color(0xFFE9D5FF))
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

  val inlineDate = remember(today) { today.format(INLINE_DATE_FORMATTER).uppercase(Locale.ENGLISH) }
  val dayOfWeekLabel = remember(today) { today.format(DAY_OF_WEEK_FORMATTER).uppercase(Locale.ENGLISH) }
  val dayNumberLabel = remember(today) { today.dayOfMonth.toString().padStart(2, '0') }
  val monthLabel = remember(today) { today.format(MONTH_FORMATTER).uppercase(Locale.ENGLISH) }

  // Permanent greeting banner:
  // - Festival days (W1 @ 85%): borderless OLED watermark artwork + inline date eyebrow.
  // - Normal days (D2): minimal greeting + hairline divider + stacked live date stamp.
  AnimatedVisibility(
    visible = true,
    enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(220)) + expandVertically(tween(240)),
    exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(160)) + shrinkVertically(tween(200)),
  ) {
    if (activeFestival != null) {
      FestivalWatermarkBanner(
        festival = activeFestival,
        timeGreeting = timeGreeting,
        inlineDate = inlineDate,
        isDark = isDark,
        wallpaperActive = wallpaperActive,
        modifier = modifier,
      )
    } else {
      DailyDateStampBanner(
        timeGreeting = timeGreeting,
        dayOfWeekLabel = dayOfWeekLabel,
        dayNumberLabel = dayNumberLabel,
        monthLabel = monthLabel,
        isDark = isDark,
        wallpaperActive = wallpaperActive,
        modifier = modifier,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FestivalWatermarkBanner(
  festival: HomeFestivalWish,
  timeGreeting: TimeGreeting,
  inlineDate: String,
  isDark: Boolean,
  wallpaperActive: Boolean,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val artworkBitmap = remember(festival.artworkRes) {
    ImageBitmap.imageResource(context.resources, festival.artworkRes)
  }
  val useLightCardFallback = !isDark && !wallpaperActive
  val bannerStyle = rememberSurfaceInterfaceStyle()
  val bannerRetro = bannerStyle.retroPaletteOrNull()
  val bannerSig = bannerStyle.signaturePaletteOrNull()
  val bannerDashed = bannerSig?.takeIf { it.useDashedBorders }
  val bannerBorderScale = rememberSurfaceBorderScale()
  val hasStyledCard = useLightCardFallback || bannerRetro != null || bannerSig != null
  val hasHardShadow = bannerRetro != null || bannerSig?.hardShadowColor != null
  val bannerCorner = when {
    bannerRetro != null -> 0.dp
    bannerSig != null -> bannerSig.cardCornerRadius
    else -> 18.dp
  }
  val bannerShape = RoundedCornerShape(bannerCorner)
  val textShadow = Shadow(
    color = Color.Black.copy(alpha = 0.80f),
    offset = Offset(0f, 1.5f),
    blurRadius = 8f,
  )

  Box(
    modifier = modifier
      .fillMaxWidth()
      .then(if (hasHardShadow) Modifier.padding(end = 2.5.dp, bottom = 2.5.dp) else Modifier)
      .heightIn(min = 104.dp)
      .then(
        when {
          bannerRetro != null -> Modifier.retroHardShadow(bannerStyle, offset = 2.5.dp)
          bannerSig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(bannerStyle, offset = 2.5.dp, cornerRadius = bannerCorner)
          else -> Modifier
        },
      )
      .then(
        if (hasStyledCard) {
          Modifier
            .clip(bannerShape)
            .background(
              Brush.horizontalGradient(
                when {
                  bannerRetro != null -> listOf(Color(0xFF0E0D0C), Color(0xFF1A1715))
                  bannerSig?.isDark == true -> listOf(bannerSig.surface.copy(alpha = 0.92f), Color(0xFF101016))
                  else -> listOf(Color(0xFF09090D), Color(0xFF16131E))
                },
              ),
              bannerShape,
            )
            .then(Modifier.softClayHighlight(bannerStyle, cornerRadius = bannerCorner))
            .then(
              when {
                bannerRetro != null -> Modifier.border(2.dp, bannerRetro.border, bannerShape)
                bannerDashed != null -> Modifier.voidDashedBorder(
                  enabled = true,
                  color = bannerDashed.border.copy(
                    alpha = if (bannerDashed.borderRespectsScale) (bannerDashed.border.alpha * bannerBorderScale).coerceIn(0f, 1f) else bannerDashed.border.alpha,
                  ),
                  cornerRadius = bannerCorner,
                  strokeWidth = bannerDashed.borderWidth,
                )
                bannerSig != null ->
                  bannerSig.toBorderStroke(bannerBorderScale)?.let { Modifier.border(it, bannerShape) } ?: Modifier
                bannerBorderScale > 0f ->
                  Modifier.border(0.75.dp, Color.White.copy(alpha = 0.14f * bannerBorderScale), bannerShape)
                else -> Modifier
              },
            )
        } else {
          Modifier
        },
      ),
    contentAlignment = Alignment.CenterStart,
  ) {
    // Fit 16:9 artwork on the right edge inside an offscreen layer masked with a smooth
    // horizontal fade so there is zero visible rectangular seam behind the greeting text.
    Canvas(
      modifier = Modifier
        .matchParentSize()
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
      val dstH = size.height.coerceAtLeast(1f)
      val aspect = artworkBitmap.width.toFloat() / artworkBitmap.height.toFloat().coerceAtLeast(1f)
      val dstW = (dstH * aspect).coerceAtLeast(1f)
      val dstOffsetX = (size.width - dstW).roundToInt()
      drawImage(
        image = artworkBitmap,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(artworkBitmap.width, artworkBitmap.height),
        dstOffset = IntOffset(dstOffsetX, 0),
        dstSize = IntSize(dstW.roundToInt(), dstH.roundToInt()),
        alpha = 0.85f,
        blendMode = if (hasStyledCard) BlendMode.SrcOver else BlendMode.Screen,
      )
      drawRect(
        brush = Brush.horizontalGradient(
          0f to Color.Transparent,
          (dstOffsetX.toFloat() / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.72f) to Color.Transparent,
          ((dstOffsetX.toFloat() + dstW * 0.45f) / size.width.coerceAtLeast(1f)).coerceIn(0.25f, 0.96f) to Color.Black,
          1f to Color.Black,
        ),
        blendMode = BlendMode.DstIn,
      )
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(
          start = if (hasStyledCard) 16.dp else 4.dp,
          end = 108.dp,
          top = 12.dp,
          bottom = 12.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = "${timeGreeting.title.uppercase(Locale.ENGLISH)} · $inlineDate",
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 10.5.sp,
          letterSpacing = 1.3.sp,
          shadow = textShadow,
        ),
        fontWeight = FontWeight.Bold,
        color = festival.warmColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
      )
      Text(
        text = festival.title,
        style = MaterialTheme.typography.headlineSmall.copy(
          fontSize = 25.sp,
          lineHeight = 29.sp,
          letterSpacing = (-0.55).sp,
          shadow = textShadow,
        ),
        fontWeight = FontWeight.Black,
        color = Color.White,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
      )
      Text(
        text = festival.subtitle,
        style = MaterialTheme.typography.bodyMedium.copy(
          fontSize = 13.sp,
          lineHeight = 17.sp,
          shadow = textShadow,
        ),
        fontWeight = FontWeight.Medium,
        color = Color.White.copy(alpha = 0.78f),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DailyDateStampBanner(
  timeGreeting: TimeGreeting,
  dayOfWeekLabel: String,
  dayNumberLabel: String,
  monthLabel: String,
  isDark: Boolean,
  wallpaperActive: Boolean,
  modifier: Modifier = Modifier,
) {
  val bannerStyle = rememberSurfaceInterfaceStyle()
  val bannerRetro = bannerStyle.retroPaletteOrNull()
  val bannerSig = bannerStyle.signaturePaletteOrNull()
  val bannerDashed = bannerSig?.takeIf { it.useDashedBorders }
  val bannerBorderScale = rememberSurfaceBorderScale()

  // Wrap the date stamp in a theme-adaptive pill whenever a wallpaper is active (or in
  // bold styled themes) so SAT / 02 / JAN stay crisp over bright or busy backgrounds.
  val useStampChip = wallpaperActive || bannerRetro != null || bannerSig != null
  val hasHardShadow = useStampChip && (bannerRetro != null || bannerSig?.hardShadowColor != null)
  val stampCorner = when {
    bannerRetro != null -> 0.dp
    bannerSig != null -> bannerSig.controlCornerRadius.coerceAtLeast(8.dp)
    else -> 14.dp
  }
  val stampShape = RoundedCornerShape(stampCorner)
  val stampBgColor = when {
    bannerRetro != null -> bannerRetro.surface
    bannerSig != null -> bannerSig.surface
    isDark -> Color(0xFF0B0D14).copy(alpha = 0.72f)
    else -> Color.White.copy(alpha = 0.86f)
  }

  val useLightInk = wallpaperActive && isDark
  val useDarkInk = wallpaperActive && !isDark
  val textShadow =
    when {
      useStampChip -> null
      useLightInk -> Shadow(Color.Black.copy(alpha = 0.82f), Offset(0f, 1.5f), 7f)
      useDarkInk -> Shadow(Color.White.copy(alpha = 0.80f), Offset(0f, 1f), 5f)
      else -> null
    }
  val primaryTextColor = when {
    useStampChip && bannerRetro != null -> bannerRetro.ink
    useStampChip && bannerSig != null -> bannerSig.ink
    useStampChip && isDark -> Color.White
    useStampChip -> Color(0xFF111318)
    useLightInk -> Color.White
    useDarkInk -> Color(0xFF111318)
    else -> MaterialTheme.colorScheme.onSurface
  }
  val secondaryTextColor = when {
    useStampChip && bannerRetro != null -> bannerRetro.ink.copy(alpha = 0.80f)
    useStampChip && bannerSig != null -> if (bannerSig.isDark) bannerSig.ink.copy(alpha = 0.80f) else bannerSig.muted
    useStampChip && isDark -> Color.White.copy(alpha = 0.82f)
    useStampChip -> Color(0xFF1F232C).copy(alpha = 0.80f)
    useLightInk -> Color.White.copy(alpha = 0.88f)
    useDarkInk -> Color(0xFF111318).copy(alpha = 0.78f)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }
  val stampCardModifier =
    if (useStampChip) {
      Modifier
        .then(if (hasHardShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
        .then(
          when {
            bannerRetro != null -> Modifier.retroHardShadow(bannerStyle, offset = 2.dp)
            bannerSig?.hardShadowColor != null ->
              Modifier.neoBrutalShadow(bannerStyle, offset = 2.dp, cornerRadius = stampCorner)
            else -> Modifier
          },
        )
        .clip(stampShape)
        .background(stampBgColor, stampShape)
        .then(Modifier.softClayHighlight(bannerStyle, cornerRadius = stampCorner))
        .then(
          when {
            bannerRetro != null -> Modifier.border(1.5.dp, bannerRetro.border, stampShape)
            bannerDashed != null -> Modifier.voidDashedBorder(
              enabled = true,
              color = bannerDashed.border.copy(
                alpha = if (bannerDashed.borderRespectsScale) {
                  (bannerDashed.border.alpha * bannerBorderScale).coerceIn(0f, 1f)
                } else {
                  bannerDashed.border.alpha
                },
              ),
              cornerRadius = stampCorner,
              strokeWidth = bannerDashed.borderWidth,
            )
            bannerSig != null ->
              bannerSig.toBorderStroke(bannerBorderScale)?.let { Modifier.border(it, stampShape) } ?: Modifier
            bannerBorderScale > 0f ->
              Modifier.border(
                0.75.dp,
                if (isDark) {
                  Color.White.copy(alpha = 0.18f * bannerBorderScale)
                } else {
                  Color.Black.copy(alpha = 0.14f * bannerBorderScale)
                },
                stampShape,
              )
            else -> Modifier
          },
        )
    } else {
      Modifier
    }
  val stampDayColor = when {
    useStampChip && bannerRetro != null -> bannerRetro.ink.copy(alpha = 0.78f)
    useStampChip && bannerSig != null -> bannerSig.ink.copy(alpha = 0.76f)
    useStampChip && isDark -> Color.White.copy(alpha = 0.82f)
    useStampChip -> Color(0xFF1F232C).copy(alpha = 0.76f)
    else -> secondaryTextColor.copy(alpha = 0.86f)
  }
  val stampNumColor = when {
    useStampChip && bannerRetro != null -> bannerRetro.ink
    useStampChip && bannerSig != null -> if (bannerSig.isDark) bannerSig.primary else bannerSig.ink
    useStampChip && isDark -> timeGreeting.warmColor
    useStampChip -> Color(0xFF111318)
    isDark -> timeGreeting.warmColor
    else -> MaterialTheme.colorScheme.primary
  }
  val stampMonColor = when {
    useStampChip && bannerRetro != null -> bannerRetro.ink.copy(alpha = 0.86f)
    useStampChip && bannerSig != null -> bannerSig.ink.copy(alpha = 0.88f)
    useStampChip && isDark -> timeGreeting.softColor
    useStampChip -> Color(0xFF1F232C).copy(alpha = 0.86f)
    isDark -> timeGreeting.softColor
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }
  val stampTextShadow = if (useStampChip) null else textShadow
  val dividerColor = if (isDark) Color.White.copy(alpha = 0.28f) else MaterialTheme.colorScheme.outlineVariant

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 4.dp, vertical = 10.dp)
      .then(if (useStampChip) Modifier.height(IntrinsicSize.Max) else Modifier),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (useStampChip) 10.dp else 12.dp),
  ) {
    Column(
      modifier = Modifier
        .weight(1f)
        .then(
          if (useStampChip) {
            Modifier
              .fillMaxHeight()
              .then(stampCardModifier)
              .padding(horizontal = 14.dp, vertical = 10.dp)
          } else {
            Modifier
          },
        ),
      verticalArrangement = Arrangement.spacedBy(if (useStampChip) 2.dp else 3.dp, Alignment.CenterVertically),
    ) {
      Text(
        text = timeGreeting.title,
        style = MaterialTheme.typography.headlineSmall.copy(
          fontSize = if (useStampChip) 22.sp else 25.sp,
          lineHeight = if (useStampChip) 26.sp else 29.sp,
          letterSpacing = (-0.55).sp,
          shadow = textShadow,
        ),
        fontWeight = FontWeight.Black,
        color = primaryTextColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
      )
      Text(
        text = timeGreeting.subtitle,
        style = MaterialTheme.typography.bodyMedium.copy(
          fontSize = if (useStampChip) 12.sp else 13.sp,
          lineHeight = if (useStampChip) 16.sp else 17.sp,
          shadow = textShadow,
        ),
        fontWeight = FontWeight.Medium,
        color = secondaryTextColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
      )
    }

    if (!useStampChip) {
      Box(
        modifier = Modifier
          .width(1.dp)
          .height(44.dp)
          .background(
            Brush.verticalGradient(
              listOf(Color.Transparent, dividerColor, Color.Transparent),
            ),
          ),
      )
    }

    Column(
      modifier = Modifier
        .widthIn(min = if (useStampChip) 56.dp else 44.dp)
        .then(
          if (useStampChip) {
            Modifier
              .fillMaxHeight()
              .then(stampCardModifier)
              .padding(horizontal = 12.dp, vertical = 7.dp)
          } else {
            Modifier
          },
        ),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
    ) {
      Text(
        text = dayOfWeekLabel,
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 9.sp,
          lineHeight = 10.sp,
          letterSpacing = 1.4.sp,
          shadow = stampTextShadow,
        ),
        fontWeight = FontWeight.Bold,
        color = stampDayColor,
        textAlign = TextAlign.Center,
      )
      Text(
        text = dayNumberLabel,
        style = MaterialTheme.typography.titleLarge.copy(
          fontSize = 22.sp,
          lineHeight = 23.sp,
          letterSpacing = (-0.6).sp,
          shadow = stampTextShadow,
        ),
        fontWeight = FontWeight.Black,
        color = stampNumColor,
        textAlign = TextAlign.Center,
      )
      Text(
        text = monthLabel,
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 9.5.sp,
          lineHeight = 10.sp,
          letterSpacing = 1.4.sp,
          shadow = stampTextShadow,
        ),
        fontWeight = FontWeight.ExtraBold,
        color = stampMonColor,
        textAlign = TextAlign.Center,
      )
    }
  }
}
