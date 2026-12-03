package app.resonance.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import app.resonance.data.ResonanceApi
import app.resonance.data.SecureStore
import app.resonance.ui.components.DestinationTitle
import app.resonance.ui.components.ArtworkImage
import app.resonance.ui.components.EmptyState
import app.resonance.ui.components.Eyebrow
import app.resonance.ui.components.InlineMessage
import app.resonance.ui.components.PageLoading
import app.resonance.ui.components.PeriodSelector
import app.resonance.ui.components.ResonanceCard
import app.resonance.ui.components.SectionHeader
import app.resonance.ui.components.StatCell
import app.resonance.ui.components.StatusPill
import app.resonance.ui.components.formatCount
import app.resonance.ui.components.formatMinutes
import app.resonance.ui.share.renderStatsCard
import app.resonance.ui.share.shareStatsCard
import app.resonance.ui.theme.Amber
import app.resonance.ui.theme.LocalResonanceDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PeriodOptions = listOf(
    "day" to "Day",
    "week" to "Week",
    "month" to "Month",
    "year" to "Year",
    "all" to "All"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    store: SecureStore,
    username: String?,
    serverHost: String,
    floatingBarBottomPadding: Dp,
    hazeState: HazeState,
    onRequestLogin: () -> Unit
) {
    var period by rememberSaveable { mutableStateOf("month") }
    var recap by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var sharing by remember { mutableStateOf(false) }
    var shareError by remember { mutableStateOf<String?>(null) }
    var artworkUrls by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accentColor = MaterialTheme.colorScheme.primary
    val darkTheme = LocalResonanceDarkTheme.current

    val retry: () -> Unit = {
        refreshing = true
        refreshKey++
    }

    val shareStats: () -> Unit = share@{
        val data = recap
        val account = username
        if (data == null || account == null || sharing) return@share
        sharing = true
        shareError = null
        val cardPeriod = period
        val cardDisplayName = store.displayName()
        scope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                runCatching {
                    renderStatsCard(
                        context = context,
                        data = data,
                        period = cardPeriod,
                        username = account,
                        displayName = cardDisplayName,
                        accent = accentColor,
                        darkTheme = darkTheme,
                        serverHost = serverHost
                    )
                }.getOrNull()
            }
            if (bitmap == null) {
                shareError = "Couldn't create your stats card."
                sharing = false
                return@launch
            }
            val shared = runCatching { shareStatsCard(context, bitmap) }.isSuccess
            if (!shared) shareError = "No app is available to share the card."
            sharing = false
        }
    }

    LaunchedEffect(username, period, refreshKey) {
        val token = store.token()
        if (username == null || token == null) {
            recap = null
            loading = false
            refreshing = false
            return@LaunchedEffect
        }
        recap = store.cachedWrapped(username, period)
        loading = true
        error = null
        val result = withContext(Dispatchers.IO) {
            runCatching { ResonanceApi().wrapped(token, username, period) }
        }
        result.onSuccess {
            recap = it
            store.saveWrapped(username, period, it)
        }.onFailure {
            error = it.message ?: "Unable to load your statistics"
        }
        loading = false
        refreshing = false
    }

    LaunchedEffect(username, period, recap?.toString()) {
        val data = recap ?: return@LaunchedEffect
        val token = store.token() ?: return@LaunchedEffect
        val targets = buildList {
            fun addItems(array: JSONArray?, kind: String) {
                if (array == null) return
                for (i in 0 until minOf(5, array.length())) {
                    val item = array.optJSONObject(i) ?: continue
                    val artist = item.optString("artist").takeIf { it.isNotBlank() && it != "null" } ?: continue
                    val title = when (kind) { "artist" -> artist; "album" -> item.optString("album"); else -> item.optString("track") }.takeIf { it.isNotBlank() && it != "null" } ?: continue
                    val track = if (kind == "track") title else null
                    val album = if (kind == "album") title else item.optString("album").takeIf { it.isNotBlank() && it != "null" }
                    add(Triple("$kind|$artist|$title", artist, Triple(track, album, kind)))
                }
            }
            addItems(data.optJSONArray("top_artists"), "artist")
            addItems(data.optJSONArray("top_tracks"), "track")
            addItems(data.optJSONArray("top_albums"), "album")
        }
        val resolved = withContext(Dispatchers.IO) {
            coroutineScope {
                targets.map { (key, artist, query) ->
                    async {
                        val (track, album, _) = query
                        val url = runCatching { ResonanceApi().artwork(token, artist, track, album) }.getOrNull()
                        if (url.isNullOrBlank()) null else key to url
                    }
                }.awaitAll().filterNotNull().toMap()
            }
        }
        artworkUrls = resolved
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = retry,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).hazeSource(hazeState),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 2.dp,
                bottom = 28.dp + floatingBarBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                DestinationTitle(
                    title = "Statistics",
                    subtitle = "A portrait of your listening.",
                    trailing = {
                        if (recap != null) {
                            TextButton(
                                onClick = shareStats,
                                enabled = !sharing,
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                if (sharing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Spacer(Modifier.width(5.dp))
                                Text("Share", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                )
            }
            item {
                PeriodSelector(
                    options = PeriodOptions,
                    selected = period,
                    onSelect = { period = it }
                )
            }
            if (shareError != null) {
                item { InlineMessage(shareError ?: "", error = true) }
            }
            if (loading && recap != null) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }

            when {
                username == null -> item {
                    EmptyState(
                        icon = Icons.Rounded.BarChart,
                        title = "Your stats are waiting",
                        body = "Connect your Resonance account to see plays, streaks, top artists and your listening clock.",
                        actionLabel = "Connect account",
                        onAction = onRequestLogin
                    )
                }
                recap == null && loading -> item { PageLoading("Building your listening portrait") }
                recap == null -> item {
                    EmptyState(
                        icon = Icons.Rounded.CloudOff,
                        title = "Couldn't load statistics",
                        body = error ?: "Check your connection and try again.",
                        actionLabel = "Try again",
                        onAction = retry
                    )
                }
                else -> {
                    val data = recap ?: JSONObject()
                    if (error != null) {
                        item { InlineMessage("Couldn't refresh. Showing your saved statistics.", error = true) }
                    }
                    item { OverviewCard(data, period) }
                    item { ActivityCard(data.optJSONObject("activity"), data.optLong("streak_days", 0L)) }
                    item { ListeningClockCard(data.optJSONArray("listening_clock")) }
                    val topArtists = data.optJSONArray("top_artists")
                    val topTracks = data.optJSONArray("top_tracks")
                    val topAlbums = data.optJSONArray("top_albums")
                    val hasTopData = listOf(topArtists, topTracks, topAlbums).any { it != null && it.length() > 0 }
                    if (!hasTopData) {
                        item {
                            InlineMessage(
                                "Not enough listening data in this period yet. Keep playing and check back.",
                                error = false
                            )
                        }
                    } else {
                        if (topArtists != null && topArtists.length() > 0) {
                            item {
                                SectionHeader(
                                    title = "Top artists",
                                    supporting = "Top ${minOf(5, topArtists.length())} · ${periodLabel(period)}"
                                )
                            }
                            item { RankedCard(topArtists, "artist", artworkUrls) }
                        }
                        if (topTracks != null && topTracks.length() > 0) {
                            item {
                                SectionHeader(
                                    title = "Top tracks",
                                    supporting = "Top ${minOf(5, topTracks.length())} · ${periodLabel(period)}"
                                )
                            }
                            item { RankedCard(topTracks, "track", artworkUrls) }
                        }
                        if (topAlbums != null && topAlbums.length() > 0) {
                            item {
                                SectionHeader(
                                    title = "Top albums",
                                    supporting = "Top ${minOf(5, topAlbums.length())} · ${periodLabel(period)}"
                                )
                            }
                            item { RankedCard(topAlbums, "album", artworkUrls) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewCard(data: JSONObject, period: String) {
    val plays = data.optLong("total_plays", 0L)
    val minutes = data.optLong("minutes", 0L)
    val artists = data.optLong("total_artists", 0L)
    val tracks = data.optLong("total_tracks", 0L)
    val albums = data.optLong("total_albums", 0L)
    val daysActive = data.optLong("days_active", 0L)
    val streak = data.optLong("streak_days", 0L)
    val longest = data.optLong("longest_streak", 0L)
    val avg = data.optDouble("avg_daily_plays", 0.0)
    val newArtists = data.optInt("new_artists", 0)

    ResonanceCard(
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentPadding = PaddingValues(20.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Eyebrow(periodLabel(period) + " · plays")
                Text(
                    text = formatCount(plays),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "$daysActive active ${if (daysActive == 1L) "day" else "days"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Eyebrow("Listening")
                Text(
                    text = formatMinutes(minutes),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = String.format(Locale.US, "%.1f plays/day", avg),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StatCell(formatCount(artists), "Artists", Modifier.weight(1f))
            MiniDivider()
            StatCell(formatCount(tracks), "Tracks", Modifier.weight(1f))
            MiniDivider()
            StatCell(formatCount(albums), "Albums", Modifier.weight(1f))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = Amber,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "$streak-day streak",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "Longest $longest days · $newArtists new artists",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.End
            )
        }
    }
}

@Composable
private fun ActivityCard(activity: JSONObject?, streak: Long) {
    val weeks = activity?.optJSONArray("weeks")
    val todayLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
    ResonanceCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Eyebrow("Activity")
                Text("Last 26 weeks", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Through today, $todayLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (streak > 0) {
                StatusPill(
                    text = "$streak day streak",
                    icon = Icons.Rounded.LocalFireDepartment,
                    tint = Amber,
                    container = Amber.copy(alpha = 0.12f)
                )
            }
        }
        if (weeks == null || weeks.length() == 0) {
            Text(
                "Activity data isn't available for this period.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val recent = remember(weeks.toString()) { recentActivityWeeks(weeks) }
            ActivityHeatmap(recent)
            ActivityLegend(recent)
        }
    }
}

/** Trims the API grid to the newest 26 columns so the current week is always visible. */
private fun recentActivityWeeks(weeks: JSONArray): List<List<Int?>> {
    val result = mutableListOf<List<Int?>>()
    for (weekIndex in 0 until weeks.length()) {
        val week = weeks.optJSONArray(weekIndex) ?: continue
        result += (0..6).map { dayIndex ->
            if (week.isNull(dayIndex)) null else week.optInt(dayIndex, 0)
        }
    }
    return result.takeLast(26)
}

@Composable
private fun ActivityHeatmap(weeks: List<List<Int?>>) {
    if (weeks.isEmpty()) return
    val max = remember(weeks) {
        weeks.flatten().filterNotNull().maxOrNull()?.coerceAtLeast(1) ?: 1
    }
    val todayIndex = remember { LocalDate.now().dayOfWeek.value - 1 }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 3.dp
        val labelWidth = 18.dp
        val columns = weeks.size
        val available = (maxWidth - labelWidth - gap * (columns - 1)).coerceAtLeast(1.dp)
        val cell = (available / columns).coerceIn(6.dp, 11.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(
                Modifier.width(labelWidth).padding(end = 3.dp),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                for (day in 0..6) {
                    Box(
                        Modifier.fillMaxWidth().height(cell),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (day in setOf(0, 2, 4)) {
                            Text(
                                text = listOf("M", "W", "F")[day / 2],
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 7.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                weeks.forEachIndexed { weekIndex, week ->
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        week.forEachIndexed { dayIndex, count ->
                            val shape = RoundedCornerShape(2.5.dp)
                            val isToday = weekIndex == weeks.lastIndex &&
                                dayIndex == todayIndex && count != null
                            Box(
                                Modifier
                                    .size(cell)
                                    .clip(shape)
                                    .background(
                                        if (count == null) Color.Transparent
                                        else heatColor(count, max)
                                    )
                                    .then(
                                        if (isToday) Modifier.border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary,
                                            shape
                                        ) else Modifier
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityLegend(weeks: List<List<Int?>>) {
    val total = weeks.flatten().filterNotNull().sumOf { it.toLong() }
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Less",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(5.dp))
        listOf(0, 1, 4, 8).forEach { level ->
            Box(
                Modifier
                    .padding(horizontal = 1.5.dp)
                    .size(8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(heatColor(level, 8))
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(
            "More",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(
            "${formatCount(total)} plays",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ListeningClockCard(clock: JSONArray?) {
    ResonanceCard(contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Eyebrow("Listening clock")
                Text("When you listen", style = MaterialTheme.typography.titleMedium)
            }
            Icon(
                Icons.Rounded.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        if (clock == null || clock.length() == 0) {
            Text(
                "Listening clock data isn't available for this period.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val max = remember(clock.toString()) {
                var highest = 1
                for (hour in 0 until clock.length()) {
                    val days = clock.optJSONArray(hour) ?: continue
                    for (day in 0..6) highest = maxOf(highest, days.optInt(day, 0))
                }
                highest
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (hour in 0 until minOf(24, clock.length())) {
                    val days = clock.optJSONArray(hour)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (day in 0..6) {
                            val count = days?.optInt(day, 0) ?: 0
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(heatColor(count, max))
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("00", "06", "12", "18", "23").forEach { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "Monday to Sunday · brighter cells are busier hours",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RankedCard(items: JSONArray, kind: String, artworkUrls: Map<String, String>) {
    val count = minOf(5, items.length())
    var max = 1L
    for (index in 0 until count) {
        max = maxOf(max, items.optJSONObject(index)?.optLong("plays", 0L) ?: 0L)
    }
    ResonanceCard(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.Top
    ) {
        for (index in 0 until count) {
            val item = items.optJSONObject(index) ?: continue
            val plays = item.optLong("plays", 0L)
            val title = when (kind) {
                "artist" -> item.optString("artist")
                "album" -> item.optString("album")
                else -> item.optString("track")
            }.ifBlank { "Unknown" }
            val subtitle = when (kind) {
                "artist" -> ""
                else -> item.optString("artist")
            }
            val fraction by animateFloatAsState(
                targetValue = (plays.toFloat() / max).coerceIn(0f, 1f),
                animationSpec = tween(650),
                label = "rank-bar-$index"
            )
            Row(
                Modifier.fillMaxWidth().padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val artworkKey = "$kind|${item.optString("artist")}|$title"
                ArtworkImage(model = artworkUrls[artworkKey], contentDescription = "$title artwork", modifier = Modifier.size(42.dp), cornerRadius = 9.dp)
                Spacer(Modifier.width(10.dp))
                RankBadge(index + 1)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatCount(plays),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction)
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.82f))
                        )
                    }
                }
            }
            if (index < count - 1) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun RankBadge(rank: Int) {
    val highlighted = rank <= 3
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                else MaterialTheme.colorScheme.surfaceContainerHigh
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = rank.toString().padStart(2, '0'),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = if (highlighted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MiniDivider() {
    Box(
        Modifier
            .padding(horizontal = 12.dp)
            .width(1.dp)
            .height(30.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun heatColor(count: Int, max: Int): Color {
    if (count <= 0) return MaterialTheme.colorScheme.surfaceContainerHigh
    val fraction = count.toFloat() / max.coerceAtLeast(1)
    return MaterialTheme.colorScheme.primary.copy(
        alpha = when {
            fraction < 0.25f -> 0.24f
            fraction < 0.5f -> 0.42f
            fraction < 0.75f -> 0.64f
            else -> 1f
        }
    )
}

private fun periodLabel(period: String): String = when (period) {
    "day" -> "Today"
    "week" -> "This week"
    "month" -> "This month"
    "year" -> "This year"
    else -> "All time"
}
