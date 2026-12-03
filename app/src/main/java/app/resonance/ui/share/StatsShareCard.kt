package app.resonance.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import app.resonance.ui.components.formatCount
import app.resonance.ui.components.formatMinutes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private const val CARD_WIDTH = 1080
private const val CARD_HEIGHT = 1350
private const val PAD = 72f
private const val RIGHT = CARD_WIDTH - PAD

/**
 * Renders a shareable listening recap as a 4:5 poster. The composition is
 * deliberately editorial: one oversized number, a featured artist, and the
 * activity field carry the card instead of a stack of dashboard panels.
 */
fun renderStatsCard(
    context: Context,
    data: JSONObject,
    period: String,
    username: String,
    displayName: String?,
    accent: androidx.compose.ui.graphics.Color,
    darkTheme: Boolean,
    serverHost: String
): Bitmap {
    val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val accentInt = accent.toArgb()

    val background = if (darkTheme) Color.rgb(7, 11, 8) else Color.rgb(246, 243, 236)
    val ink = if (darkTheme) Color.rgb(242, 247, 242) else Color.rgb(16, 21, 18)
    val muted = if (darkTheme) Color.rgb(140, 160, 150) else Color.rgb(90, 101, 93)
    val hairline = withAlpha(ink, if (darkTheme) 0.10f else 0.12f)
    val accentInk = if (darkTheme) Color.rgb(5, 14, 9) else Color.WHITE
    val w = CARD_WIDTH.toFloat()
    val h = CARD_HEIGHT.toFloat()

    canvas.drawRect(0f, 0f, w, h, Paint().apply { color = background })

    // A soft accent bloom and vinyl-groove rings give the poster its identity
    // without adding another panel.
    canvas.drawRect(
        0f, 0f, w, h,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.94f, -h * 0.04f, w * 0.92f,
                intArrayOf(withAlpha(accentInt, if (darkTheme) 0.17f else 0.11f), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    )
    canvas.drawRect(
        0f, 0f, w, h,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                -w * 0.05f, h * 1.02f, w * 0.72f,
                intArrayOf(withAlpha(accentInt, if (darkTheme) 0.07f else 0.05f), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    )
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
        color = withAlpha(accentInt, if (darkTheme) 0.10f else 0.08f)
    }
    for (radius in listOf(150f, 210f, 270f, 330f, 390f)) {
        canvas.drawCircle(w + 46f, 4f, radius, ringPaint)
    }

    canvas.drawRoundRect(
        RectF(22f, 22f, w - 22f, h - 22f),
        44f, 44f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
            color = withAlpha(ink, if (darkTheme) 0.12f else 0.14f)
        }
    )

    val semibold = Typeface.create("sans-serif", Typeface.BOLD)
    val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val regular = Typeface.create("sans-serif", Typeface.NORMAL)

    // Header
    drawLogo(canvas, context, accentInt, PAD, 70f, 44)
    canvas.drawText(
        "resonance", PAD + 58f, 108f,
        paint(38f, ink, semibold, spacing = -0.025f)
    )
    canvas.drawText(
        "LISTENING RECAP", RIGHT, 84f,
        paint(15f, accentInt, medium, spacing = 0.18f).apply {
            textAlign = Paint.Align.RIGHT
        }
    )
    canvas.drawText(
        LocalDate.now().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
            .uppercase(Locale.getDefault()),
        RIGHT, 112f,
        paint(17f, muted, regular).apply { textAlign = Paint.Align.RIGHT }
    )

    // Identity
    val handle = "@$username"
    val shownName = displayName?.trim()?.takeIf { it.isNotBlank() && !it.equals(username, true) }
    val identityLabel = shownName ?: handle
    val initial = (shownName ?: username).trim().firstOrNull()?.uppercaseChar() ?: 'R'

    canvas.drawCircle(PAD + 36f, 200f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentInt })
    val initialPaint = paint(34f, accentInk, semibold).apply { textAlign = Paint.Align.CENTER }
    val initialBaseline = 200f - (initialPaint.ascent() + initialPaint.descent()) / 2f
    canvas.drawText(initial.toString(), PAD + 36f, initialBaseline, initialPaint)

    val periodText = periodLabel(period).uppercase(Locale.getDefault())
    val chipPaint = paint(14f, accentInt, medium, spacing = 0.14f)
    val chipWidth = chipPaint.measureText(periodText) + 30f
    val chipLeft = RIGHT - chipWidth
    val chipTop = 183f
    val chipShape = RectF(chipLeft, chipTop, RIGHT, chipTop + 33f)
    canvas.drawRoundRect(
        chipShape, 17f, 17f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(accentInt, if (darkTheme) 0.14f else 0.10f)
        }
    )
    canvas.drawRoundRect(
        chipShape, 17f, 17f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            color = withAlpha(accentInt, 0.46f)
        }
    )
    canvas.drawText(periodText, chipLeft + 15f, chipTop + 22f, chipPaint)

    canvas.drawText(
        "LISTENING AS", PAD + 94f, 176f,
        paint(14f, muted, medium, spacing = 0.18f)
    )
    val namePaint = paint(46f, ink, semibold, spacing = -0.02f)
    canvas.drawEllipsized(
        identityLabel,
        PAD + 94f,
        226f,
        chipLeft - 24f - (PAD + 94f),
        namePaint
    )
    if (shownName != null) {
        canvas.drawText(handle, PAD + 94f, 258f, paint(20f, muted, regular))
    }

    canvas.drawRect(PAD, 298f, RIGHT, 299f, Paint().apply { color = hairline })

    // Hero numbers
    val plays = data.optLong("total_plays", 0L)
    val minutes = data.optLong("minutes", 0L)
    val daysActive = data.optLong("days_active", 0L)
    val avg = data.optDouble("avg_daily_plays", 0.0)
    val longest = data.optLong("longest_streak", 0L)
    val streak = data.optLong("streak_days", 0L)

    canvas.drawText(
        "${periodLabel(period).uppercase(Locale.getDefault())} · LISTENS",
        PAD, 350f,
        paint(15f, accentInt, medium, spacing = 0.18f)
    )

    val playsText = formatCount(plays)
    val playsSize = when {
        playsText.length <= 3 -> 258f
        playsText.length == 4 -> 214f
        playsText.length == 5 -> 184f
        else -> 156f
    }
    canvas.drawText(
        playsText, PAD - 8f, 570f,
        paint(playsSize, ink, semibold, spacing = -0.045f)
    )

    val activeLine = buildString {
        append(daysActive)
        append(if (daysActive == 1L) " active day" else " active days")
        if (avg > 0.0) {
            append(" · ")
            append(String.format(Locale.US, "%.1f", avg))
            append(" per day")
        }
    }
    canvas.drawText(activeLine, PAD, 612f, paint(21f, muted, regular))

    canvas.drawText(
        "LISTENING TIME", RIGHT, 350f,
        paint(14f, muted, medium, spacing = 0.16f).apply { textAlign = Paint.Align.RIGHT }
    )
    canvas.drawText(
        formatMinutes(minutes), RIGHT, 412f,
        paint(54f, ink, semibold, spacing = -0.025f).apply { textAlign = Paint.Align.RIGHT }
    )
    canvas.drawRect(742f, 440f, RIGHT, 441f, Paint().apply { color = hairline })
    canvas.drawText(
        "LONGEST STREAK", RIGHT, 478f,
        paint(14f, muted, medium, spacing = 0.16f).apply { textAlign = Paint.Align.RIGHT }
    )
    canvas.drawText(
        if (longest > 0) "$longest ${if (longest == 1L) "day" else "days"}" else "—",
        RIGHT, 530f,
        paint(34f, accentInt, semibold, spacing = -0.02f).apply { textAlign = Paint.Align.RIGHT }
    )
    if (streak > 0) {
        canvas.drawText(
            "$streak ${if (streak == 1L) "day" else "days"} and counting",
            RIGHT, 558f,
            paint(17f, muted, regular).apply { textAlign = Paint.Align.RIGHT }
        )
    }

    // Top artists: one featured name, two quiet follow-ups.
    canvas.drawText(
        "TOP ARTISTS", PAD, 706f,
        paint(14f, muted, medium, spacing = 0.18f)
    )
    val artists = data.optLong("total_artists", 0L)
    val tracks = data.optLong("total_tracks", 0L)
    if (artists > 0 || tracks > 0) {
        val summary = buildList {
            if (artists > 0) add("${formatCount(artists)} ARTISTS")
            if (tracks > 0) add("${formatCount(tracks)} TRACKS")
        }.joinToString("  ·  ")
        canvas.drawText(
            summary, RIGHT, 706f,
            paint(14f, muted, regular).apply { textAlign = Paint.Align.RIGHT }
        )
    }

    val topArtists = data.optJSONArray("top_artists")
    val top = artistsFrom(topArtists)
    if (top.isEmpty()) {
        canvas.drawText(
            "Keep listening to unlock your chart.",
            PAD, 782f,
            paint(28f, muted, regular)
        )
    } else {
        val leader = top.first()
        canvas.drawText("01", PAD, 764f, paint(22f, accentInt, semibold))
        canvas.drawEllipsized(
            leader.first, PAD + 46f, 774f, RIGHT - PAD - 46f - 120f,
            paint(50f, ink, semibold, spacing = -0.025f)
        )
        if (leader.second > 0) {
            canvas.drawText(
                formatCount(leader.second), RIGHT, 766f,
                paint(22f, muted, regular).apply { textAlign = Paint.Align.RIGHT }
            )
        }
        canvas.drawRect(PAD, 798f, RIGHT, 800f, Paint().apply { color = hairline })
        canvas.drawRect(PAD, 798f, RIGHT, 800f, Paint().apply { color = withAlpha(accentInt, 0.9f) })

        top.drop(1).take(2).forEachIndexed { index, artist ->
            val baseline = 850f + index * 44f
            canvas.drawText(
                (index + 2).toString().padStart(2, '0'),
                PAD, baseline,
                paint(19f, accentInt, medium)
            )
            canvas.drawEllipsized(
                artist.first, PAD + 46f, baseline, RIGHT - PAD - 46f - 100f,
                paint(27f, ink, medium)
            )
            canvas.drawText(
                formatCount(artist.second), RIGHT, baseline,
                paint(18f, muted, regular).apply { textAlign = Paint.Align.RIGHT }
            )
        }
    }

    // Activity field
    canvas.drawText(
        "ACTIVITY", PAD, 968f,
        paint(14f, muted, medium, spacing = 0.18f)
    )
    canvas.drawText(
        "LAST 26 WEEKS", RIGHT, 968f,
        paint(14f, muted, regular).apply { textAlign = Paint.Align.RIGHT }
    )

    val weeks = recentWeeks(data.optJSONObject("activity")?.optJSONArray("weeks"))
    if (weeks.isEmpty()) {
        canvas.drawText(
            "No activity yet.",
            PAD, 1040f,
            paint(26f, muted, regular)
        )
    } else {
        drawActivity(
            canvas = canvas,
            weeks = weeks,
            accent = accentInt,
            empty = withAlpha(ink, if (darkTheme) 0.09f else 0.08f),
            muted = muted,
            medium = medium,
            darkTheme = darkTheme
        )
        drawLegend(
            canvas = canvas,
            accent = accentInt,
            empty = withAlpha(ink, if (darkTheme) 0.09f else 0.08f),
            muted = muted,
            medium = medium
        )
    }

    // Current streak sits beside the activity field, not in another card.
    canvas.drawText(
        "CURRENT STREAK", RIGHT, 1032f,
        paint(12f, muted, medium, spacing = 0.12f).apply { textAlign = Paint.Align.RIGHT }
    )
    canvas.drawText(
        if (streak > 0) "$streak" else "—", RIGHT, 1092f,
        paint(54f, accentInt, semibold, spacing = -0.03f).apply { textAlign = Paint.Align.RIGHT }
    )
    if (streak > 0) {
        canvas.drawText(
            if (streak == 1L) "day" else "days", RIGHT, 1122f,
            paint(19f, muted, regular).apply { textAlign = Paint.Align.RIGHT }
        )
    }

    // Footer
    canvas.drawRect(PAD, 1258f, RIGHT, 1259f, Paint().apply { color = hairline })
    drawLogo(canvas, context, withAlpha(accentInt, 0.85f), PAD, 1280f, 20)
    canvas.drawText(
        serverHost, PAD + 30f, 1297f,
        paint(18f, withAlpha(ink, 0.66f), medium)
    )
    canvas.drawText(
        LocalDate.now().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())),
        RIGHT, 1297f,
        paint(18f, muted, regular).apply { textAlign = Paint.Align.RIGHT }
    )

    return bitmap
}

/** Writes the card into the app cache and opens the Android share sheet. */
fun shareStatsCard(context: Context, bitmap: Bitmap): Boolean {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "resonance-stats-${System.currentTimeMillis()}.png")
    file.outputStream().use { stream ->
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) return false
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "My listening on Resonance")
        clipData = ClipData.newRawUri("Resonance stats card", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share stats card"))
    return true
}

private fun drawLogo(
    canvas: Canvas,
    context: Context,
    tint: Int,
    left: Float,
    top: Float,
    size: Int
) {
    val diameter = size.toFloat()
    canvas.drawCircle(left + diameter / 2f, top + diameter / 2f, diameter / 2f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint })
    val logoPaint = paint(diameter * 0.72f, Color.WHITE, Typeface.create("sans-serif", Typeface.BOLD)).apply {
        textAlign = Paint.Align.CENTER
    }
    val baseline = top + diameter / 2f - (logoPaint.ascent() + logoPaint.descent()) / 2f
    canvas.drawText("R", left + diameter / 2f, baseline, logoPaint)
}

private data class ArtistRow(val first: String, val second: Long)

private fun artistsFrom(items: JSONArray?): List<ArtistRow> {
    if (items == null) return emptyList()
    val result = mutableListOf<ArtistRow>()
    for (index in 0 until minOf(items.length(), 3)) {
        val item = items.optJSONObject(index) ?: continue
        val name = item.optString("artist").ifBlank { "Unknown artist" }
        result += ArtistRow(name, item.optLong("plays", 0L))
    }
    return result
}

private fun drawActivity(
    canvas: Canvas,
    weeks: List<List<Int?>>,
    accent: Int,
    empty: Int,
    muted: Int,
    medium: Typeface,
    darkTheme: Boolean
) {
    val cell = 23f
    val gap = 5f
    val pitch = cell + gap
    val gridLeft = PAD + 22f
    val gridTop = 996f
    val max = weeks.flatten().filterNotNull().maxOrNull()?.coerceAtLeast(1) ?: 1
    val todayIndex = LocalDate.now().dayOfWeek.value - 1

    val labelPaint = paint(9f, muted, medium, spacing = 0.02f).apply {
        textAlign = Paint.Align.RIGHT
    }
    listOf(0 to "M", 2 to "W", 4 to "F").forEach { (day, label) ->
        val center = gridTop + day * pitch + cell / 2f
        val baseline = center - (labelPaint.ascent() + labelPaint.descent()) / 2f
        canvas.drawText(label, PAD + 14f, baseline, labelPaint)
    }

    val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    weeks.forEachIndexed { weekIndex, week ->
        week.forEachIndexed { dayIndex, count ->
            if (count == null) return@forEachIndexed
            val left = gridLeft + weekIndex * pitch
            val top = gridTop + dayIndex * pitch
            cellPaint.color = heatColor(count, max, accent, empty)
            canvas.drawRoundRect(
                RectF(left, top, left + cell, top + cell),
                6f, 6f, cellPaint
            )
            if (weekIndex == weeks.lastIndex && dayIndex == todayIndex && count != null) {
                canvas.drawRoundRect(
                    RectF(left, top, left + cell, top + cell),
                    6f, 6f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.5f
                        color = accent
                    }
                )
            }
        }
    }
}

private fun drawLegend(
    canvas: Canvas,
    accent: Int,
    empty: Int,
    muted: Int,
    medium: Typeface
) {
    val baseline = 1234f
    val labelPaint = paint(11f, muted, medium, spacing = 0.14f)
    canvas.drawText("LESS", PAD, baseline, labelPaint)
    var x = PAD + 42f
    listOf(0, 1, 4, 8).forEach { level ->
        canvas.drawRoundRect(
            RectF(x, baseline - 13f, x + 13f, baseline),
            4f, 4f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = heatColor(level, 8, accent, empty)
            }
        )
        x += 17f
    }
    canvas.drawText("MORE", x + 4f, baseline, labelPaint)
}

private fun paint(
    size: Float,
    color: Int,
    typeface: Typeface,
    spacing: Float = 0f
): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
    textSize = size
    this.color = color
    this.typeface = typeface
    letterSpacing = spacing
}

private fun Canvas.drawEllipsized(
    text: String,
    x: Float,
    baseline: Float,
    maxWidth: Float,
    paint: Paint
) {
    if (paint.measureText(text) <= maxWidth) {
        drawText(text, x, baseline, paint)
        return
    }
    val ellipsis = "…"
    val available = (maxWidth - paint.measureText(ellipsis)).coerceAtLeast(0f)
    val fitted = paint.breakText(text, true, available, null)
    drawText(text.take(fitted).trimEnd() + ellipsis, x, baseline, paint)
}

private fun recentWeeks(weeks: JSONArray?): List<List<Int?>> {
    if (weeks == null) return emptyList()
    val result = mutableListOf<List<Int?>>()
    for (i in 0 until weeks.length()) {
        val week = weeks.optJSONArray(i) ?: continue
        result += (0..6).map { day ->
            if (week.isNull(day)) null else week.optInt(day, 0)
        }
    }
    return result.takeLast(26)
}

private fun heatColor(count: Int, max: Int, accent: Int, empty: Int): Int {
    if (count <= 0) return empty
    val fraction = count.toFloat() / max.coerceAtLeast(1)
    val alpha = when {
        fraction < 0.25f -> 0.26f
        fraction < 0.5f -> 0.45f
        fraction < 0.75f -> 0.68f
        else -> 1f
    }
    return withAlpha(accent, alpha)
}

private fun withAlpha(color: Int, alpha: Float): Int =
    Color.argb(
        (alpha * 255).roundToInt().coerceIn(0, 255),
        Color.red(color),
        Color.green(color),
        Color.blue(color)
    )

private fun periodLabel(period: String): String = when (period) {
    "day" -> "Today"
    "week" -> "This week"
    "month" -> "This month"
    "year" -> "This year"
    else -> "All time"
}
