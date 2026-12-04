package app.resonance.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.PeopleAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.resonance.data.ResonanceApi
import app.resonance.data.SecureStore
import app.resonance.ui.ArtworkTarget
import app.resonance.ui.artworkKey
import app.resonance.ui.toArtworkTarget
import app.resonance.ui.components.Avatar
import app.resonance.ui.components.ArtworkImage
import app.resonance.ui.components.DestinationTitle
import app.resonance.ui.components.EmptyState
import app.resonance.ui.components.InlineMessage
import app.resonance.ui.components.PeriodSelector
import app.resonance.ui.components.ResonanceCard
import app.resonance.ui.components.SectionHeader
import app.resonance.ui.components.StatCell
import app.resonance.ui.components.TrackRow
import app.resonance.ui.components.formatCount
import app.resonance.ui.components.formatListenTime
import app.resonance.ui.components.formatMinutes
import app.resonance.ui.components.memberSince
import app.resonance.ui.resolveArtwork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

private enum class CommunityPage {
    FEED,
    FOLLOWERS,
    FRIENDS,
    PROFILE
}

private const val CommunityAvatarPrefix = "community-avatar|"
private val ProfileBadgeColors = listOf(
    Color(0xFFB99AFF),
    Color(0xFFFF9A7A),
    Color(0xFF71D9E7),
    Color(0xFFFFCB67)
)

private data class CommunityFeedResponses(
    val feed: Result<List<JSONObject>>,
    val friends: Result<List<String>>
)

private data class PublicArtworkTarget(
    val kind: String,
    val cacheKey: String,
    val name: String,
    val artist: String,
    val track: String?,
    val album: String?,
    val plays: Long,
    val artwork: String?
)

private data class CommunityProfileResponses(
    val profile: Result<ResonanceApi.Profile>,
    val relationship: Result<Boolean>,
    val recap: Result<JSONObject>,
    val comparison: Result<JSONObject?>
)

private data class CommunitySearchHit(
    val username: String,
    val displayName: String,
    val avatar: String?,
    val following: Boolean
)

private val CommunityPeriods = listOf(
    "week" to "Week",
    "month" to "Month",
    "year" to "Year",
    "all" to "All"
)

@Composable
fun CommunityScreen(
    store: SecureStore,
    username: String?,
    floatingBarBottomPadding: Dp,
    onRequestLogin: () -> Unit
) {
    if (username == null) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 2.dp,
                bottom = 28.dp + floatingBarBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                DestinationTitle(
                    title = "Community",
                    subtitle = "Find listeners and share what you play."
                )
            }
            item {
                EmptyState(
                    icon = Icons.Rounded.PeopleAlt,
                    title = "Your listening circle starts here",
                    body = "Sign in to find listeners, follow friends, and see their recent activity.",
                    actionLabel = "Sign in",
                    onAction = onRequestLogin
                )
            }
        }
        return
    }

    var page by rememberSaveable { mutableStateOf(CommunityPage.FEED) }
    var people by remember { mutableStateOf(emptyList<String>()) }
    var friends by remember { mutableStateOf(emptyList<String>()) }
    var feed by remember { mutableStateOf(emptyList<JSONObject>()) }
    var feedArtworkUrls by remember(username) {
        mutableStateOf(store.cachedArtworkUrls(username))
    }
    var profileAvatarUrls by remember(username) {
        mutableStateOf(
            store.cachedArtworkUrls(username).filterKeys {
                it.startsWith(CommunityAvatarPrefix)
            }
        )
    }
    var viewedUsername by rememberSaveable { mutableStateOf("") }
    var following by rememberSaveable { mutableStateOf(false) }
    var followingKnown by rememberSaveable { mutableStateOf(false) }
    var profile by remember { mutableStateOf<ResonanceApi.Profile?>(null) }
    var profileNowPlaying by remember { mutableStateOf<JSONObject?>(null) }
    var profileNowPlayingError by remember { mutableStateOf<String?>(null) }
    var profileRecentScrobbles by remember { mutableStateOf(emptyList<JSONObject>()) }
    var profileRecentScrobblesLoading by remember { mutableStateOf(false) }
    var profileRecentScrobblesUnavailable by remember { mutableStateOf(false) }
    var profileRecentScrobblesError by remember { mutableStateOf<String?>(null) }
    var recap by remember { mutableStateOf<JSONObject?>(null) }
    var profileArtworkUrls by remember(username) {
        mutableStateOf(emptyMap<String, String>())
    }
    var comparison by remember { mutableStateOf<JSONObject?>(null) }
    var period by rememberSaveable { mutableStateOf("month") }
    var searchUsername by rememberSaveable { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(emptyList<CommunitySearchHit>()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchSubmitted by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchGeneration by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var actionLoading by remember { mutableStateOf(false) }
    var profileActionGeneration by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var circleError by remember { mutableStateOf<String?>(null) }
    var recapError by remember { mutableStateOf<String?>(null) }
    var comparisonError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var relationshipError by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = page != CommunityPage.FEED) {
        page = CommunityPage.FEED
    }

    fun openProfile(target: String, isFriend: Boolean) {
        profileActionGeneration++
        actionLoading = false
        viewedUsername = target
        following = isFriend
        followingKnown = isFriend
        searchGeneration++
        searchLoading = false
        profile = null
        profileNowPlaying = null
        profileNowPlayingError = null
        profileRecentScrobbles = emptyList()
        profileRecentScrobblesLoading = false
        profileRecentScrobblesUnavailable = false
        profileRecentScrobblesError = null
        recap = null
        comparison = null
        profileArtworkUrls = emptyMap()
        actionError = null
        relationshipError = null
        page = CommunityPage.PROFILE
    }

    LaunchedEffect(page, username, viewedUsername, period, refreshKey) {
        val token = store.token()
        if (token == null) {
            loading = false
            error = "Your session has expired. Sign in again to view community profiles."
            return@LaunchedEffect
        }

        val api = ResonanceApi()
        loading = true
        error = null
        when (page) {
            CommunityPage.FEED -> {
                circleError = null
                val results = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val feedRequest = async {
                            runCatching { parseFeedItems(api.friendFeed(token, username)) }
                        }
                        val friendsRequest = async {
                            runCatching {
                                parseSocialUsernames(api.friends(token, username), "friends")
                            }
                        }
                        CommunityFeedResponses(
                            feed = feedRequest.await(),
                            friends = friendsRequest.await()
                        )
                    }
                }
                results.feed.onSuccess { feed = it }
                    .onFailure { error = it.message ?: "Couldn't load your friends' feed." }
                results.friends.onSuccess { friends = it }
                    .onFailure { circleError = it.message ?: "Couldn't load your friends." }
            }
            CommunityPage.FOLLOWERS, CommunityPage.FRIENDS -> {
                val kind = if (page == CommunityPage.FOLLOWERS) "followers" else "friends"
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val response = if (kind == "followers") {
                            api.followers(token, username)
                        } else {
                            api.friends(token, username)
                        }
                        parseSocialUsernames(response, kind)
                    }
                }
                result.onSuccess { people = it }
                    .onFailure { error = it.message ?: "Couldn't load $kind." }
            }
            CommunityPage.PROFILE -> {
                recap = store.cachedWrapped(viewedUsername, period)
                recapError = null
                comparisonError = null
                relationshipError = null
                val results = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val profileRequest = async { runCatching { api.profile(token, viewedUsername) } }
                        val relationshipRequest = async {
                            runCatching {
                                if (viewedUsername.equals(username, ignoreCase = true)) {
                                    true
                                } else {
                                    val targetFollowers = parseSocialUsernames(
                                        api.followers(token, viewedUsername),
                                        "followers"
                                    )
                                    targetFollowers.any { it.equals(username, ignoreCase = true) }
                                }
                            }
                        }
                        val recapRequest = async { runCatching { api.wrapped(token, viewedUsername, period) } }
                        val compareRequest = async {
                            if (viewedUsername.equals(username, ignoreCase = true)) {
                                Result.success(null)
                            } else {
                                runCatching { api.compareTaste(token, username, viewedUsername) }
                            }
                        }
                        CommunityProfileResponses(
                            profile = profileRequest.await(),
                            relationship = relationshipRequest.await(),
                            recap = recapRequest.await(),
                            comparison = compareRequest.await()
                        )
                    }
                }
                results.profile.onSuccess { profile = it }
                    .onFailure { error = it.message ?: "Couldn't load this profile." }
                results.relationship.onSuccess {
                    following = it
                    followingKnown = true
                }.onFailure {
                    followingKnown = false
                    relationshipError = it.message ?: "Couldn't check follow status."
                }
                results.recap.onSuccess {
                    recap = it
                    store.saveWrapped(viewedUsername, period, it)
                    recapError = null
                }.onFailure { recapError = it.message ?: "Listening statistics aren't available." }
                results.comparison.onSuccess {
                    comparison = it
                    comparisonError = null
                }.onFailure {
                    comparisonError = it.message ?: "Taste comparison isn't available."
                }
            }
        }
        loading = false
    }

    LaunchedEffect(page, username, viewedUsername, refreshKey) {
        if (
            page != CommunityPage.PROFILE ||
            viewedUsername.isBlank() ||
            viewedUsername.equals(username, ignoreCase = true)
        ) {
            return@LaunchedEffect
        }

        profileRecentScrobblesLoading = true
        profileRecentScrobblesUnavailable = false
        profileRecentScrobblesError = null
        val result = withContext(Dispatchers.IO) {
            try {
                val response = ResonanceApi().publicRecentListens(viewedUsername, 8)
                val items = response.optJSONArray("items")
                    ?: throw IllegalStateException("The server returned an unexpected listening history response.")
                Result.success((0 until items.length()).mapNotNull(items::optJSONObject))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }
        result.onSuccess { listens ->
            profileRecentScrobbles = listens
        }.onFailure { failure ->
            profileRecentScrobbles = emptyList()
            if ((failure as? ResonanceApi.ApiException)?.statusCode == 404) {
                profileRecentScrobblesUnavailable = true
            } else {
                profileRecentScrobblesError =
                    failure.message ?: "Couldn't load recent scrobbles."
            }
        }
        profileRecentScrobblesLoading = false
    }

    LaunchedEffect(page, username, viewedUsername, refreshKey) {
        if (page != CommunityPage.PROFILE || viewedUsername.isBlank()) {
            return@LaunchedEffect
        }
        val token = store.token() ?: return@LaunchedEffect
        profileNowPlayingError = null
        val result = withContext(Dispatchers.IO) {
            try {
                Result.success(ResonanceApi().nowPlaying(token, viewedUsername))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }
        result.onSuccess {
            profileNowPlaying = it?.optJSONObject("now_playing")
        }.onFailure {
            profileNowPlaying = null
            profileNowPlayingError = it.message ?: "Couldn't load now playing."
        }
    }

    val feedArtworkTargets = remember(feed) {
        feed.mapNotNull { item ->
            val event = feedEvent(item)
            val artist = event.firstText("artist")
            val track = event.firstText("track", "title")
            if (artist.isBlank() || track.isBlank()) {
                null
            } else {
                ArtworkTarget(
                    artist = artist,
                    track = track,
                    album = event.firstText("album").takeIf(String::isNotBlank)
                )
            }
        }.distinctBy { it.key }
    }
    val sharedArtists = remember(comparison?.toString()) {
        sharedArtistNames(comparison)
    }
    val profileArtworkTargets = remember(recap, viewedUsername) {
        recap?.let { publicArtworkTargets(it, viewedUsername) }.orEmpty()
    }
    val profileTrackArtworkTargets = remember(profileRecentScrobbles, profileNowPlaying) {
        (listOfNotNull(profileNowPlaying?.toArtworkTarget()) +
            profileRecentScrobbles.mapNotNull { it.toArtworkTarget() })
            .distinctBy { it.key }
    }
    val commonArtistArtworkTargets = remember(sharedArtists, viewedUsername) {
        sharedArtists.take(12).map { artist ->
            PublicArtworkTarget(
                kind = "artists",
                cacheKey = communityArtworkKey(viewedUsername, "artists", artist, artist),
                name = artist,
                artist = artist,
                track = null,
                album = null,
                plays = 0L,
                artwork = null
            )
        }
    }
    val profileArtworkResolutionTargets = remember(
        profileArtworkTargets,
        commonArtistArtworkTargets
    ) {
        (profileArtworkTargets + commonArtistArtworkTargets).distinctBy { it.cacheKey }
    }
    val avatarTargets = remember(page, people, friends, feed) {
        val candidates = if (page == CommunityPage.FRIENDS || page == CommunityPage.FOLLOWERS) {
            people
        } else {
            friends + feed.map(::feedUsername)
        }
        candidates
            .filter(String::isNotBlank)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(24)
    }
    LaunchedEffect(username, page, feedArtworkTargets) {
        if (page != CommunityPage.FEED) return@LaunchedEffect
        feedArtworkUrls = feedArtworkUrls + store.cachedArtworkUrls(username)
        val resolved = resolveArtwork(
            store = store,
            account = username,
            targets = feedArtworkTargets,
            maxFetches = 24
        )
        if (resolved.isNotEmpty()) {
            feedArtworkUrls = feedArtworkUrls + resolved
        }
    }

    LaunchedEffect(
        username,
        page,
        viewedUsername,
        profileArtworkResolutionTargets,
        profileTrackArtworkTargets
    ) {
        if (
            page != CommunityPage.PROFILE ||
            (profileArtworkResolutionTargets.isEmpty() && profileTrackArtworkTargets.isEmpty())
        ) {
            return@LaunchedEffect
        }
        val token = store.token() ?: return@LaunchedEffect
        val cached = store.cachedArtworkUrls(username)
        val targetKeys = profileArtworkResolutionTargets.mapTo(mutableSetOf()) { it.cacheKey }
        profileArtworkUrls = profileArtworkUrls + cached.filterKeys { it in targetKeys }
        val recentTargetKeys = profileTrackArtworkTargets.mapTo(mutableSetOf()) { it.key }
        feedArtworkUrls = feedArtworkUrls + cached.filterKeys { it in recentTargetKeys }
        val missing = profileArtworkResolutionTargets.filterNot { target ->
            cached.containsKey(target.cacheKey)
        }
        val resolved = withContext(Dispatchers.IO) {
            val semaphore = Semaphore(4)
            coroutineScope {
                missing.map { target ->
                    async {
                        semaphore.withPermit {
                            val image = target.artwork ?: runCatching {
                                if (target.artist.isBlank()) null
                                else ResonanceApi().artwork(
                                    token,
                                    target.artist,
                                    target.track,
                                    target.album
                                )
                            }.getOrNull()
                            image
                                ?.takeIf { it.isCommunityArtwork() }
                                ?.let { target.cacheKey to it }
                        }
                    }
                }.awaitAll().filterNotNull().toMap()
            }
        }
        if (resolved.isNotEmpty()) {
            store.saveArtworkUrls(username, resolved)
            profileArtworkUrls = profileArtworkUrls + resolved
        }
        if (profileTrackArtworkTargets.isNotEmpty()) {
            val recentResolved = resolveArtwork(
                store = store,
                account = username,
                targets = profileTrackArtworkTargets,
                maxFetches = 9
            )
            if (recentResolved.isNotEmpty()) {
                feedArtworkUrls = feedArtworkUrls + recentResolved
            }
        }
    }

    LaunchedEffect(username, avatarTargets) {
        if (avatarTargets.isEmpty()) return@LaunchedEffect
        val cached = store.cachedArtworkUrls(username)
        val avatarCache = avatarTargets.mapNotNull { person ->
            cached[communityAvatarKey(person)]?.let { communityAvatarKey(person) to it }
        }.toMap()
        if (avatarCache.isNotEmpty()) {
            profileAvatarUrls = profileAvatarUrls + avatarCache
        }
        val missing = avatarTargets.filterNot { cached.containsKey(communityAvatarKey(it)) }
        val token = store.token() ?: return@LaunchedEffect
        if (missing.isEmpty()) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            val semaphore = Semaphore(4)
            coroutineScope {
                missing.map { person ->
                    async {
                        semaphore.withPermit {
                            runCatching { ResonanceApi().profile(token, person).avatar }
                                .getOrNull()
                                ?.takeIf(String::isCommunityArtwork)
                                ?.let { communityAvatarKey(person) to it }
                        }
                    }
                }.awaitAll().filterNotNull().toMap()
            }
        }
        if (loaded.isNotEmpty()) {
            store.saveArtworkUrls(username, loaded)
            profileAvatarUrls = profileAvatarUrls + loaded
        }
    }

    val title = when (page) {
        CommunityPage.FEED -> "Community"
        CommunityPage.FOLLOWERS -> "Your followers"
        CommunityPage.FRIENDS -> "Your friends"
        CommunityPage.PROFILE -> "Community"
    }
    val submitSearch: () -> Unit = {
        focusManager.clearFocus()
        val query = searchUsername.trim().removePrefix("@").trim()
        searchSubmitted = true
        searchResults = emptyList()
        searchError = null
        searchGeneration++
        val requestGeneration = searchGeneration
        if (query.codePointCount(0, query.length) < 2) {
            searchLoading = false
            searchError = "Enter at least 2 characters to search."
        } else {
            searchLoading = true
            scope.launch {
                val token = store.token()
                if (token == null) {
                    if (requestGeneration == searchGeneration) {
                        searchLoading = false
                        searchError = "Your session has expired. Sign in again."
                    }
                    return@launch
                }
                val result = withContext(Dispatchers.IO) {
                    try {
                        Result.success(
                            parseCommunitySearchHits(
                                ResonanceApi().searchUsers(token, query)
                            )
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        Result.failure(failure)
                    }
                }
                if (requestGeneration != searchGeneration) return@launch
                result.onSuccess {
                    searchResults = it
                }.onFailure {
                    searchError = it.message ?: "Couldn't search listeners."
                }
                searchLoading = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 2.dp,
            bottom = 28.dp + floatingBarBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(
            when (page) {
                CommunityPage.FEED -> 10.dp
                CommunityPage.PROFILE -> 8.dp
                else -> 14.dp
            }
        )
    ) {
        item {
            DestinationTitle(
                title = title,
                subtitle = when (page) {
                    CommunityPage.FEED -> "A listening circle, in motion."
                    CommunityPage.FOLLOWERS -> "People following your profile."
                    CommunityPage.FRIENDS -> "People you follow who follow you back."
                    CommunityPage.PROFILE -> "Listener profile · @$viewedUsername"
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (page != CommunityPage.FEED) {
                            IconButton(onClick = { page = CommunityPage.FEED }) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to community feed"
                                )
                            }
                        }
                        IconButton(
                            onClick = { refreshKey++ },
                            enabled = !loading
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        }

        if (loading) {
            item {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (error != null) {
            item {
                InlineMessage(error ?: "", error = true)
            }
        }

        when (page) {
            CommunityPage.FEED -> {
                item {
                    OutlinedTextField(
                        value = searchUsername,
                        onValueChange = {
                            searchUsername = it
                            searchGeneration++
                            searchResults = emptyList()
                            searchLoading = false
                            searchSubmitted = false
                            searchError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        placeholder = { Text("Search listeners") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            FilledIconButton(
                                onClick = submitSearch,
                                enabled = searchUsername.isNotBlank(),
                                modifier = Modifier.padding(end = 4.dp).size(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Search listeners"
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitSearch() })
                    )
                }
                if (searchSubmitted) {
                    item {
                        SectionHeader(
                            title = "Listeners",
                            supporting = "Matching accounts"
                        )
                    }
                    if (searchLoading) {
                        item {
                            Text(
                                "Searching listeners…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (searchError != null) {
                        item { InlineMessage(searchError.orEmpty(), error = true) }
                    } else if (searchResults.isEmpty()) {
                        item { InlineMessage("No matching listeners.", error = false) }
                    } else {
                        itemsIndexed(
                            searchResults,
                            key = { _, hit -> hit.username }
                        ) { index, hit ->
                            ListenerSearchRow(
                                hit = hit,
                                showDivider = index < searchResults.lastIndex,
                                onClick = {
                                    openProfile(hit.username, isFriend = hit.following)
                                }
                            )
                        }
                    }
                } else {
                    item {
                        SectionHeader(
                            title = "Your circle",
                            supporting = "People you follow who follow you back",
                            action = {
                                TextButton(
                                    onClick = {
                                        people = friends
                                        page = CommunityPage.FRIENDS
                                    }
                                ) {
                                    Text("See all")
                                }
                            }
                        )
                    }
                    if (circleError != null) {
                        item { InlineMessage(circleError ?: "", error = true) }
                    } else if (friends.isEmpty() && !loading) {
                        item {
                            InlineMessage(
                                "Follow listeners to build a circle and fill your feed.",
                                error = false
                            )
                        }
                    }
                    if (friends.isNotEmpty()) {
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(friends.take(16), key = { it }) { friend ->
                                    FriendChip(
                                        username = friend,
                                        image = profileAvatarUrls[communityAvatarKey(friend)],
                                        onClick = { openProfile(friend, isFriend = true) }
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    people = emptyList()
                                    page = CommunityPage.FOLLOWERS
                                }
                            ) {
                                Icon(Icons.Rounded.PeopleAlt, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Followers")
                            }
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    people = friends
                                    page = CommunityPage.FRIENDS
                                }
                            ) {
                                Icon(Icons.Rounded.Group, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Friends")
                            }
                        }
                    }
                    item {
                        SectionHeader(
                            title = "Latest activity",
                            supporting = "Recent listens from your friends"
                        )
                    }
                    if (!loading && error == null && feed.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.DynamicFeed,
                                title = "Your feed is quiet",
                                body = "Recent listens and loves from mutual friends will show up here."
                            )
                        }
                    }
                    items(feed.withIndex().toList(), key = { (index, item) ->
                        item.optString("id").ifBlank {
                            "${item.optString("username")}-${item.optString("type")}-$index"
                        }
                    }) { (index, item) ->
                        FeedCard(
                            item = item,
                            artworkUrls = feedArtworkUrls,
                            avatarUrls = profileAvatarUrls,
                            showDivider = index < feed.lastIndex
                        )
                    }
                }
            }
            CommunityPage.FOLLOWERS, CommunityPage.FRIENDS -> {
                if (!loading && error == null && people.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Person,
                            title = if (page == CommunityPage.FOLLOWERS) "No followers yet" else "No mutual friends yet",
                            body = if (page == CommunityPage.FOLLOWERS) {
                                "When someone follows you, they will appear here."
                            } else {
                                "Follow someone who follows you back and they will appear here."
                            }
                        )
                    }
                }
                itemsIndexed(people, key = { _, person -> person }) { index, person ->
                    PersonRow(
                        username = person,
                        image = profileAvatarUrls[communityAvatarKey(person)],
                        showDivider = index < people.lastIndex,
                        onClick = { openProfile(person, isFriend = page == CommunityPage.FRIENDS) }
                    )
                }
            }
            CommunityPage.PROFILE -> {
                if (loading && profile == null) {
                    item {
                        FriendProfileSkeleton(
                            showTaste = !viewedUsername.equals(username, ignoreCase = true)
                        )
                    }
                }
                profile?.let { publicProfile ->
                    item {
                        BoxWithConstraints(
                            Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            PublicProfileHero(
                                profile = publicProfile,
                                nowPlaying = profileNowPlaying,
                                nowPlayingArtwork = profileNowPlaying
                                    ?.toArtworkTarget()
                                    ?.key
                                    ?.let(feedArtworkUrls::get),
                                isSelf = publicProfile.username.equals(username, ignoreCase = true),
                                following = following,
                                followingKnown = followingKnown,
                                actionLoading = actionLoading,
                                modifier = Modifier.requiredWidth(maxWidth + 40.dp),
                                onFollowToggle = {
                                    val actionUsername = viewedUsername
                                    val shouldFollow = !following
                                    profileActionGeneration++
                                    val actionGeneration = profileActionGeneration
                                    actionLoading = true
                                    actionError = null
                                    scope.launch {
                                        val token = store.token()
                                        if (
                                            profileActionGeneration != actionGeneration ||
                                            !viewedUsername.equals(actionUsername, ignoreCase = true)
                                        ) {
                                            return@launch
                                        }
                                        if (token == null) {
                                            actionError = "Your session has expired. Sign in again."
                                            actionLoading = false
                                            return@launch
                                        }
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching {
                                                if (shouldFollow) {
                                                    ResonanceApi().follow(token, actionUsername)
                                                } else {
                                                    ResonanceApi().unfollow(token, actionUsername)
                                                }
                                            }
                                        }
                                        if (
                                            profileActionGeneration != actionGeneration ||
                                            !viewedUsername.equals(actionUsername, ignoreCase = true)
                                        ) {
                                            return@launch
                                        }
                                        val failure = result.exceptionOrNull()
                                        if (failure != null) {
                                            actionError = failure.message ?: "Couldn't update follow status."
                                        } else {
                                            following = shouldFollow
                                            followingKnown = true
                                            actionError = null
                                            relationshipError = null
                                        }
                                        actionLoading = false
                                    }
                                }
                            )
                        }
                    }
                    if (profileNowPlayingError != null) {
                        item { InlineMessage(profileNowPlayingError.orEmpty(), error = true) }
                    }
                    if (actionError != null) {
                        item { InlineMessage(actionError ?: "", error = true) }
                    }
                    if (relationshipError != null) {
                        item { InlineMessage(relationshipError ?: "", error = true) }
                    }
                    if (!publicProfile.username.equals(username, ignoreCase = true)) {
                        item {
                            ComparisonCard(
                                data = comparison,
                                loading = loading,
                                hasError = comparisonError != null,
                                currentUsername = username.orEmpty(),
                                currentAvatar = store.avatar(),
                                otherUsername = publicProfile.displayName ?: publicProfile.username,
                                otherAvatar = publicProfile.avatar
                            )
                        }
                        if (comparisonError != null && comparison != null) {
                            item { InlineMessage(comparisonError ?: "", error = true) }
                        }
                    }
                    item {
                        SectionHeader(
                            title = "Listening stats",
                            supporting = "Public recap"
                        )
                    }
                    item {
                        PeriodSelector(
                            options = CommunityPeriods,
                            selected = period,
                            onSelect = { period = it }
                        )
                    }
                    if (recapError != null) {
                        item { InlineMessage(recapError ?: "", error = true) }
                    }
                    if (loading && recap != null) {
                        item {
                            Text(
                                "Refreshing stats…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    recap?.let { data ->
                        item { PublicListeningStats(data) }
                        if (sharedArtists.isNotEmpty()) {
                            item {
                                CommonArtistsSection(
                                    artists = sharedArtists,
                                    artworkTargets = commonArtistArtworkTargets,
                                    artworkUrls = profileArtworkUrls
                                )
                            }
                        }
                    } ?: if (!loading && recapError == null) {
                        item {
                            InlineMessage(
                                "No recap data is available for this period.",
                                error = false
                            )
                        }
                    } else {
                        Unit
                    }
                    if (!publicProfile.username.equals(username, ignoreCase = true)) {
                        item {
                            SectionHeader(
                                title = "Recent scrobbles",
                                supporting = "Latest listens"
                            )
                        }
                        if (profileRecentScrobblesLoading) {
                            item {
                                Text(
                                    "Loading recent scrobbles…",
                                    Modifier.padding(vertical = 2.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (profileRecentScrobblesError != null) {
                            item {
                                InlineMessage(
                                    profileRecentScrobblesError.orEmpty(),
                                    error = true
                                )
                            }
                        } else if (profileRecentScrobblesUnavailable) {
                            item {
                                Text(
                                    "Recent scrobbles aren't shared with you.",
                                    Modifier.padding(vertical = 2.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (profileRecentScrobbles.isEmpty()) {
                            item {
                                Text(
                                    "No recent scrobbles yet.",
                                    Modifier.padding(vertical = 2.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            itemsIndexed(
                                profileRecentScrobbles,
                                key = { index, item ->
                                    item.optString("id").ifBlank {
                                        "profile-listen-$index-${feedEvent(item).firstText("listened_at", "timestamp")}"
                                    }
                                }
                            ) { index, item ->
                                val event = feedEvent(item)
                                val artist = event.firstText("artist").ifBlank { "Unknown artist" }
                                val track = event.firstText("track", "title").ifBlank { "Unknown track" }
                                val album = event.firstText("album").takeIf(String::isNotBlank)
                                val timestamp = event.firstText("listened_at", "created_at", "timestamp")
                                val directArtwork = event.firstText(
                                    "artwork",
                                    "artwork_url",
                                    "cover",
                                    "cover_url",
                                    "image"
                                ).takeIf(String::isCommunityArtwork)
                                TrackRow(
                                    track = track,
                                    artist = artist,
                                    album = album,
                                    artwork = directArtwork ?: feedArtworkUrls[artworkKey(artist, track)],
                                    trailing = timestamp.takeIf(String::isNotBlank)?.let(::formatListenTime),
                                    showDivider = index < profileRecentScrobbles.lastIndex
                                )
                            }
                        }
                    }
                    recap?.let {
                        val topArtists = profileArtworkTargets.filter { it.kind == "artists" }
                        val topAlbums = profileArtworkTargets.filter { it.kind == "albums" }
                        if (topArtists.isNotEmpty()) {
                            item {
                                PublicTopList(
                                    title = "Top artists",
                                    items = topArtists,
                                    artworkUrls = profileArtworkUrls,
                                    sharedArtists = sharedArtists
                                )
                            }
                        }
                        if (topAlbums.isNotEmpty()) {
                            item {
                                PublicTopList(
                                    title = "Top albums",
                                    items = topAlbums,
                                    artworkUrls = profileArtworkUrls,
                                    sharedArtists = sharedArtists
                                )
                            }
                        }
                    }
                    val topTracks = profileArtworkTargets.filter { it.kind == "tracks" }
                    if (topTracks.isNotEmpty()) {
                        item {
                            PublicTopList(
                                title = "Top tracks",
                                items = topTracks,
                                artworkUrls = profileArtworkUrls,
                                sharedArtists = sharedArtists
                            )
                        }
                    }
                } ?: if (!loading && error == null) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Person,
                            title = "Profile unavailable",
                            body = "Check the username and try again.",
                            actionLabel = "Try again",
                            onAction = { refreshKey++ }
                        )
                    }
                } else {
                    Unit
                }
            }
        }
    }
}

@Composable
private fun ListenerSearchRow(
    hit: CommunitySearchHit,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(image = hit.avatar, name = hit.displayName, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    hit.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    hit.username,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hit.following) {
                Text(
                    "Following",
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            } else {
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        }
    }
}

@Composable
private fun PersonRow(
    username: String,
    image: String?,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(image = image, name = username, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                text = username,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "View profile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        }
    }
}

@Composable
private fun FriendChip(username: String, image: String?, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(68.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Avatar(image = image, name = username, size = 52.dp)
        Text(
            text = username,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FeedCard(
    item: JSONObject,
    artworkUrls: Map<String, String>,
    avatarUrls: Map<String, String>,
    showDivider: Boolean
) {
    val event = feedEvent(item)
    val username = feedUsername(item)
    val actorLabel = feedDisplayName(item).ifBlank { username }
    val artist = event.firstText("artist")
    val track = event.firstText("track", "title")
    val album = event.firstText("album").takeIf(String::isNotBlank)
    val kind = item.firstText("type", "event_type").ifBlank { "listen" }
    val timestamp = event.firstText("listened_at", "created_at", "timestamp")
    val isLove = kind.contains("love", ignoreCase = true) || item.optJSONObject("love") != null
    val directArtwork = event.firstText("artwork", "artwork_url", "cover", "cover_url", "image")
        .takeIf(String::isCommunityArtwork)
    val artwork = directArtwork ?: artworkUrls[artworkKey(artist, track)]
    val avatar = feedAvatar(item) ?: avatarUrls[communityAvatarKey(username)]

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkImage(
                model = artwork,
                contentDescription = "Artwork for ${track.ifBlank { "shared track" }} by ${artist.ifBlank { "unknown artist" }}",
                modifier = Modifier.size(54.dp),
                cornerRadius = 8.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = track.ifBlank { "Shared a track" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        artist.takeIf(String::isNotBlank),
                        album
                    ).joinToString(" · ").ifBlank { "Unknown artist" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (actorLabel.isNotBlank()) {
                        Avatar(
                            image = avatar,
                            name = actorLabel,
                            size = 20.dp,
                            bordered = false
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isLove) "$actorLabel loved this" else "$actorLabel played this",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            text = if (isLove) "Loved" else "Played",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    timestamp.takeIf(String::isNotBlank)?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatListenTime(it),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        }
    }
}

private fun feedUsername(item: JSONObject): String {
    val event = feedEvent(item)
    val actors = listOfNotNull(
        item.optJSONObject("user"),
        item.optJSONObject("actor"),
        event.optJSONObject("user"),
        event.optJSONObject("actor")
    )
    return sequenceOf(
        item.firstText("username", "user_name", "actor_username"),
        actors.firstNotNullOfOrNull { it.firstText("username", "user_name", "handle") }.orEmpty(),
        (item.opt("user") as? String).orEmpty(),
        (item.opt("actor") as? String).orEmpty(),
        event.firstText("username", "user_name")
    ).firstOrNull(String::isNotBlank).orEmpty().trim()
}

private fun feedDisplayName(item: JSONObject): String {
    val event = feedEvent(item)
    val actors = listOfNotNull(
        item.optJSONObject("user"),
        item.optJSONObject("actor"),
        event.optJSONObject("user"),
        event.optJSONObject("actor")
    )
    return sequenceOf(
        item.firstText("display_name"),
        actors.firstNotNullOfOrNull { it.firstText("display_name", "name") }.orEmpty(),
        event.firstText("display_name")
    ).firstOrNull(String::isNotBlank).orEmpty().trim()
}

private fun feedAvatar(item: JSONObject): String? {
    val event = feedEvent(item)
    val actors = listOfNotNull(
        item,
        item.optJSONObject("user"),
        item.optJSONObject("actor"),
        event,
        event.optJSONObject("user"),
        event.optJSONObject("actor")
    )
    return actors.firstNotNullOfOrNull {
        it.firstText(
            "avatar",
            "avatar_url",
            "profile_picture",
            "profile_image",
            "profile_avatar",
            "image_url"
        ).takeIf(String::isCommunityArtwork)
    }
}

private fun feedEvent(item: JSONObject): JSONObject =
    item.optJSONObject("listen")
        ?: item.optJSONObject("love")
        ?: item.optJSONObject("event")
        ?: item

private fun communityAvatarKey(username: String): String =
    "$CommunityAvatarPrefix${username.lowercase(Locale.ROOT)}"

@Composable
private fun FriendProfileSkeleton(showTaste: Boolean) {
    val pulse = rememberProfileSkeletonPulse()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            ProfileSkeletonShape(Modifier.fillMaxSize(), pulse, RoundedCornerShape(24.dp))
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                ProfileSkeletonShape(Modifier.fillMaxWidth(0.65f).height(31.dp), pulse)
                ProfileSkeletonShape(Modifier.fillMaxWidth(0.48f).height(14.dp), pulse)
                ProfileSkeletonShape(
                    Modifier.width(112.dp).height(38.dp),
                    pulse,
                    RoundedCornerShape(50)
                )
            }
        }

        if (showTaste) {
            ResonanceCard(
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileSkeletonShape(Modifier.size(44.dp), pulse, CircleShape)
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProfileSkeletonShape(Modifier.fillMaxWidth(0.58f).height(20.dp), pulse)
                        ProfileSkeletonShape(Modifier.fillMaxWidth(0.88f).height(14.dp), pulse)
                    }
                }
                repeat(2) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileSkeletonShape(Modifier.weight(0.42f).height(14.dp), pulse)
                        ProfileSkeletonShape(Modifier.weight(0.58f).height(14.dp), pulse)
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title = "Listening stats")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(4) {
                    ProfileSkeletonShape(
                        Modifier.weight(1f).height(34.dp),
                        pulse,
                        RoundedCornerShape(50)
                    )
                }
            }
        }

        ResonanceCard(contentPadding = PaddingValues(17.dp)) {
            repeat(2) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ProfileSkeletonShape(Modifier.fillMaxWidth(0.62f).height(19.dp), pulse)
                            ProfileSkeletonShape(Modifier.fillMaxWidth(0.82f).height(13.dp), pulse)
                        }
                    }
                }
                if (it == 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                }
            }
        }

        repeat(2) { listIndex ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionHeader(title = if (listIndex == 0) "Top artists" else "Top tracks")
                repeat(2) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileSkeletonShape(Modifier.size(48.dp), pulse, RoundedCornerShape(8.dp))
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            ProfileSkeletonShape(Modifier.fillMaxWidth(0.66f).height(17.dp), pulse)
                            ProfileSkeletonShape(Modifier.fillMaxWidth(0.43f).height(13.dp), pulse)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberProfileSkeletonPulse(): Float {
    val transition = rememberInfiniteTransition(label = "friend-profile-skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "friend-profile-skeleton-pulse"
    )
    return pulse
}

@Composable
private fun ProfileSkeletonShape(
    modifier: Modifier,
    pulse: Float,
    shape: Shape = RoundedCornerShape(7.dp)
) {
    Box(
        modifier
            .clip(shape)
            .background(
                MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = 0.07f + pulse * 0.08f
                )
            )
    )
}

@Composable
private fun PublicProfileHero(
    profile: ResonanceApi.Profile,
    nowPlaying: JSONObject?,
    nowPlayingArtwork: String?,
    isSelf: Boolean,
    following: Boolean,
    followingKnown: Boolean,
    actionLoading: Boolean,
    modifier: Modifier = Modifier,
    onFollowToggle: () -> Unit
) {
    val member = memberSince(profile.createdAt)?.removePrefix("Member since ")
    val nowPlayingTrack = nowPlaying?.optString("track")
        ?.takeIf { it.isNotBlank() && it != "null" }
    val nowPlayingArtist = nowPlaying?.optString("artist")
        ?.takeIf { it.isNotBlank() && it != "null" }
    Box(
        modifier
            .fillMaxWidth()
            .height(336.dp)
    ) {
        if (profile.avatar.isNullOrBlank()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    )
            )
            Avatar(
                image = null,
                name = profile.displayName ?: profile.username,
                modifier = Modifier.align(Alignment.Center),
                size = 120.dp
            )
        } else {
            ArtworkImage(
                model = profile.avatar,
                contentDescription = "${profile.displayName ?: profile.username} profile photo",
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 0.dp
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                )
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                profile.displayName ?: profile.username,
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildList {
                    profile.scrobbleCount?.let { add("${formatCount(it)} scrobbles") }
                    member?.let { add("Member since $it") }
                }.joinToString(" · ").ifBlank { "@${profile.username}" },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (nowPlayingTrack != null && nowPlayingArtist != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.48f))
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(
                        model = nowPlayingArtwork,
                        contentDescription = "Artwork for $nowPlayingTrack by $nowPlayingArtist",
                        modifier = Modifier.size(44.dp),
                        cornerRadius = 8.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "NOW PLAYING",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9DE5CE)
                        )
                        Text(
                            nowPlayingTrack,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            nowPlayingArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (profile.isAdmin) {
                Text(
                    "Resonance administrator",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
            if (!isSelf && followingKnown) {
                if (following) {
                    OutlinedButton(
                        onClick = onFollowToggle,
                        enabled = !actionLoading,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            Color.White.copy(alpha = 0.72f)
                        )
                    ) {
                        if (actionLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Following")
                    }
                } else {
                    Button(
                        onClick = onFollowToggle,
                        enabled = !actionLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        if (actionLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.Black
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Follow")
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicListeningStats(data: JSONObject) {
    val plays = data.optLong("total_plays", 0L)
    val minutes = data.optLong("minutes", 0L)
    val artists = data.optLong("total_artists", 0L)
    val tracks = data.optLong("total_tracks", 0L)
    val albums = data.optLong("total_albums", 0L)
    val days = data.optLong("days_active", 0L)
    val streak = data.optLong("streak_days", 0L)
    val newArtists = data.optInt("new_artists", 0)
    val average = data.optDouble("avg_daily_plays", 0.0)

    ResonanceCard(contentPadding = PaddingValues(17.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatCell(formatCount(plays), "Plays", Modifier.weight(1f))
            StatCell(formatMinutes(minutes), "Listening", Modifier.weight(1f))
            StatCell(formatCount(days), "Active days", Modifier.weight(1f))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatCell(formatCount(artists), "Artists", Modifier.weight(1f))
            StatCell(formatCount(tracks), "Tracks", Modifier.weight(1f))
            StatCell(formatCount(albums), "Albums", Modifier.weight(1f))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        Text(
            "$streak-day streak · $newArtists new artists · ${String.format(Locale.getDefault(), "%.1f", average)} plays/day",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PublicTopList(
    title: String,
    items: List<PublicArtworkTarget>,
    artworkUrls: Map<String, String>,
    sharedArtists: List<String>
) {
    SectionHeader(title)
    Column {
        items.forEachIndexed { index, item ->
            val accent = ProfileBadgeColors[index % ProfileBadgeColors.size]
            val isArtist = item.kind == "artists"
            val isMatched = isArtist &&
                sharedArtists.any { it.equals(item.name.trim(), ignoreCase = true) }
            val supportingText = if (isArtist) {
                if (isMatched) {
                    item.plays.takeIf { it > 0L }?.let { "${formatCount(it)} plays" }.orEmpty()
                } else {
                    ""
                }
            } else {
                listOfNotNull(
                    item.artist.takeIf(String::isNotBlank),
                    item.album?.takeIf(String::isNotBlank)
                ).joinToString(" · ")
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(24.dp),
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.18f),
                    contentColor = accent
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                ArtworkImage(
                    model = item.artwork ?: artworkUrls[item.cacheKey],
                    contentDescription = "Artwork for ${item.name}",
                    modifier = Modifier.size(52.dp),
                    cornerRadius = if (isArtist) 26.dp else 8.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (supportingText.isNotBlank()) {
                        Text(
                            text = supportingText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (isMatched) {
                    ColorBadge("MATCH", accent)
                } else if (item.plays > 0L) {
                    ColorBadge("${formatCount(item.plays)} plays", accent)
                }
            }
            if (index < items.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            }
        }
    }
}

@Composable
private fun ColorBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        contentColor = color
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun CommonArtistsSection(
    artists: List<String>,
    artworkTargets: List<PublicArtworkTarget>,
    artworkUrls: Map<String, String>
) {
    val targetsByName = remember(artworkTargets) {
        artworkTargets
            .filter { it.kind == "artists" }
            .associateBy { it.name.lowercase(Locale.ROOT) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionHeader(title = "Common artists")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(
                artists.take(12),
                key = { _, artist -> artist.lowercase(Locale.ROOT) }
            ) { index, artist ->
                val target = targetsByName[artist.lowercase(Locale.ROOT)]
                val accent = ProfileBadgeColors[index % ProfileBadgeColors.size]
                val artwork = target?.artwork ?: target?.let { artworkUrls[it.cacheKey] }
                Column(
                    Modifier.width(132.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (!artwork.isNullOrBlank()) {
                        ArtworkImage(
                            model = artwork,
                            contentDescription = "Artwork for $artist",
                            modifier = Modifier.size(108.dp),
                            cornerRadius = 31.dp
                        )
                    } else {
                        Surface(
                            modifier = Modifier.size(108.dp),
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.18f),
                            contentColor = accent
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = artist.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty(),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun publicArtworkTargets(
    recap: JSONObject,
    profileUsername: String
): List<PublicArtworkTarget> = buildList {
    val collections = listOf(
        "artists" to "top_artists",
        "tracks" to "top_tracks",
        "albums" to "top_albums"
    )
    collections.forEach { (kind, key) ->
        val rows = recap.optJSONArray(key) ?: return@forEach
        for (index in 0 until minOf(5, rows.length())) {
            val raw = rows.opt(index)
            val item = raw as? JSONObject
            val name = when (kind) {
                "artists" -> item?.firstText("artist", "artist_name", "name", "title")
                "tracks" -> item?.firstText("track", "track_name", "title", "name")
                else -> item?.firstText("album", "album_name", "title", "name")
            }.orEmpty().ifBlank { (raw as? String).orEmpty().trim() }
            if (name.isBlank()) continue

            val artist = if (kind == "artists") {
                name
            } else {
                item?.firstText("artist", "artist_name").orEmpty()
            }
            val track = if (kind == "tracks") {
                name
            } else {
                item?.firstText("track", "track_name")?.takeIf(String::isNotBlank)
            }
            val album = if (kind == "albums") {
                name
            } else {
                item?.firstText("album", "album_name")?.takeIf(String::isNotBlank)
            }
            val directArtwork = item?.firstText(
                "artwork",
                "artwork_url",
                "cover",
                "cover_url",
                "image",
                "image_url",
                "artist_image",
                "thumbnail"
            )?.takeIf(String::isCommunityArtwork)
            val cacheKey = communityArtworkKey(profileUsername, kind, name, artist)
            add(
                PublicArtworkTarget(
                    kind = kind,
                    cacheKey = cacheKey,
                    name = name,
                    artist = artist,
                    track = track,
                    album = album,
                    plays = item?.optLong("plays", 0L) ?: 0L,
                    artwork = directArtwork
                )
            )
        }
    }
}.distinctBy { it.cacheKey }

private fun communityArtworkKey(
    profileUsername: String,
    kind: String,
    name: String,
    artist: String
): String =
    "community|$profileUsername|$kind|${name.lowercase(Locale.ROOT)}|${artist.lowercase(Locale.ROOT)}"

private fun String.isCommunityArtwork(): Boolean =
    startsWith("http", ignoreCase = true) || startsWith("data:image/", ignoreCase = true)

@Composable
private fun ComparisonCard(
    data: JSONObject?,
    loading: Boolean,
    hasError: Boolean,
    currentUsername: String,
    currentAvatar: String?,
    otherUsername: String,
    otherAvatar: String?
) {
    val badges = remember(data?.toString()) { comparisonBadges(data) }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(72.dp).height(48.dp)) {
                    Avatar(
                        image = currentAvatar,
                        name = currentUsername,
                        modifier = Modifier.align(Alignment.CenterStart),
                        size = 44.dp
                    )
                    Avatar(
                        image = otherAvatar,
                        name = otherUsername,
                        modifier = Modifier.align(Alignment.CenterEnd),
                        size = 44.dp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        "Taste overlap",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        "$currentUsername · $otherUsername",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            when {
                badges.isNotEmpty() -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        badges.forEach { (kind, label) ->
                            ColorBadge(
                                text = label,
                                color = when (kind) {
                                    "rating" -> ProfileBadgeColors[0]
                                    "shared" -> ProfileBadgeColors[1]
                                    "compatibility" -> ProfileBadgeColors[2]
                                    else -> ProfileBadgeColors[3]
                                }
                            )
                        }
                    }
                }
                loading -> {
                    val pulse = rememberProfileSkeletonPulse()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) {
                            ProfileSkeletonShape(
                                Modifier.weight(1f).height(27.dp),
                                pulse,
                                RoundedCornerShape(50)
                            )
                        }
                    }
                }
                hasError -> Text(
                    "Taste overlap couldn’t be loaded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                else -> Text(
                    "No shared listening details yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

private fun parseSocialUsernames(response: JSONObject, section: String): List<String> {
    val nested = response.optJSONObject("data")
    val rows = sequenceOf(
        response.optJSONArray(section),
        response.optJSONArray("users"),
        response.optJSONArray("items"),
        response.optJSONArray("results"),
        nested?.optJSONArray(section),
        nested?.optJSONArray("users"),
        nested?.optJSONArray("items")
    ).firstOrNull { it != null }
        ?: throw IllegalStateException("The server returned an unexpected $section response.")

    return (0 until rows.length()).mapNotNull { index ->
        val row = rows.opt(index)
        when (row) {
            is JSONObject -> row.firstText("username", "name").takeIf(String::isNotBlank)
            is String -> row.trim().takeIf(String::isNotBlank)
            else -> null
        }
    }.distinctBy(String::lowercase)
}

private fun parseCommunitySearchHits(response: JSONObject): List<CommunitySearchHit> {
    val items = response.optJSONArray("items")
        ?: throw IllegalStateException("The server returned an unexpected people search response.")
    return (0 until items.length()).mapNotNull { index ->
        val row = items.optJSONObject(index) ?: return@mapNotNull null
        val username = row.firstText("username").takeIf(String::isNotBlank)
            ?: return@mapNotNull null
        CommunitySearchHit(
            username = username,
            displayName = row.firstText("display_name").ifBlank { username },
            avatar = row.firstText("avatar").takeIf(String::isCommunityArtwork),
            following = row.optBoolean("following")
        )
    }
}

private fun parseFeedItems(response: JSONObject): List<JSONObject> {
    val nested = response.optJSONObject("data")
    val items = sequenceOf(
        response.optJSONArray("items"),
        response.optJSONArray("feed"),
        response.optJSONArray("events"),
        response.optJSONArray("results"),
        nested?.optJSONArray("items"),
        nested?.optJSONArray("feed")
    ).firstOrNull { it != null }
        ?: throw IllegalStateException("The server returned an unexpected friends' feed response.")

    return (0 until items.length()).mapNotNull(items::optJSONObject)
}

private fun JSONObject.firstText(vararg keys: String): String =
    keys.firstNotNullOfOrNull { key ->
        optString(key).takeIf { it.isNotBlank() && it != "null" }
    }.orEmpty()

private fun sharedArtistNames(data: JSONObject?): List<String> {
    if (data == null) return emptyList()
    val names = linkedSetOf<String>()

    fun collect(value: Any?) {
        when (value) {
            is String -> value.trim().takeIf(String::isNotBlank)?.let(names::add)
            is JSONArray -> {
                for (index in 0 until value.length()) {
                    when (val entry = value.opt(index)) {
                        is String -> entry.trim().takeIf(String::isNotBlank)?.let(names::add)
                        is JSONObject -> entry.firstText(
                            "artist",
                            "artist_name",
                            "name",
                            "title",
                            "label"
                        ).takeIf(String::isNotBlank)?.let(names::add)
                    }
                }
            }
            is JSONObject -> {
                val artist = value.firstText("artist", "artist_name", "name", "title", "label")
                if (artist.isNotBlank()) {
                    names += artist
                } else {
                    listOf("artists", "items", "names", "values").forEach { key ->
                        collect(value.opt(key))
                    }
                }
            }
        }
    }

    fun visit(source: JSONObject, depth: Int) {
        if (depth > 4) return
        val keys = source.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = source.opt(key)
            val normalizedKey = key.lowercase(Locale.ROOT)
            if (
                normalizedKey.contains("artist") &&
                (normalizedKey.contains("shared") || normalizedKey.contains("common"))
            ) {
                collect(value)
            }
            if (value is JSONObject) visit(value, depth + 1)
        }
    }

    visit(data, 0)
    return names.distinctBy { it.lowercase(Locale.ROOT) }
}

private fun comparisonBadges(data: JSONObject?): List<Pair<String, String>> {
    if (data == null) return emptyList()
    val priorities = mapOf(
        "rating" to 0,
        "shared" to 1,
        "compatibility" to 2,
        "coverage" to 3,
        "score" to 4
    )
    return comparisonFacts(data).mapNotNull { (label, value) ->
        when {
            label.contains("rating", ignoreCase = true) ->
                Triple("rating", "Rating · $value", priorities.getValue("rating"))
            label.contains("shared count", ignoreCase = true) ->
                Triple("shared", "$value shared", priorities.getValue("shared"))
            label.contains("compatibility", ignoreCase = true) ->
                Triple("compatibility", "Compat · $value", priorities.getValue("compatibility"))
            label.contains("coverage", ignoreCase = true) ->
                Triple("coverage", "Coverage · $value", priorities.getValue("coverage"))
            label.equals("score", ignoreCase = true) ->
                Triple("score", "Score · $value", priorities.getValue("score"))
            else -> null
        }
    }.distinctBy { it.first }
        .sortedBy { it.third }
        .take(3)
        .map { it.first to it.second }
}

private fun comparisonFacts(data: JSONObject): List<Pair<String, String>> {
    val facts = mutableListOf<Pair<String, String>>()
    val identityFields = setOf("user", "other", "username", "user_name", "other_user")

    fun append(source: JSONObject, prefix: String, depth: Int) {
        val keys = source.keys()
        while (keys.hasNext() && facts.size < 12) {
            val key = keys.next()
            if (key.lowercase(Locale.ROOT) in identityFields) continue
            val value = source.opt(key)
            val fieldLabel = when (key.lowercase(Locale.ROOT)) {
                "artists_user" -> "Your artists"
                "artists_other" -> "Their artists"
                "shared_artist_stats" -> "Shared artists"
                else -> key.replace('_', ' ').replaceFirstChar(Char::uppercase)
            }
            val label = listOf(prefix, fieldLabel).filter(String::isNotBlank).joinToString(" · ")
            when (value) {
                is JSONObject -> if (depth < 2) append(value, label, depth + 1)
                is JSONArray -> {
                    val names = (0 until minOf(value.length(), 4)).mapNotNull { index ->
                        val entry = value.opt(index)
                        when (entry) {
                            is JSONObject -> entry.firstText("artist", "name", "label")
                                .takeIf(String::isNotBlank)
                            is String -> entry.takeIf(String::isNotBlank)
                            else -> null
                        }
                    }
                    val summary = if (names.isNotEmpty()) names.joinToString(", ")
                    else "${value.length()} items"
                    if (value.length() > 0) facts += label to summary
                }
                is Number -> facts += label to NumberFormat.getNumberInstance(Locale.getDefault()).format(value)
                is String -> if (value.isNotBlank() && value != "null") facts += label to value
                is Boolean -> facts += label to value.toString()
            }
        }
    }

    append(data, "", 0)
    return facts
}
