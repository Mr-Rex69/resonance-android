package app.resonance

import android.content.Intent
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import coil.Coil
import coil.decode.SvgDecoder
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.LocalContentColor
import app.resonance.ui.components.DestinationTitle
import app.resonance.ui.components.LocalResonanceHazeState
import app.resonance.ui.screens.ProfileScreen
import app.resonance.ui.screens.StatsScreen
import app.resonance.ui.theme.AccentOption
import app.resonance.ui.theme.ResonanceTheme
import app.resonance.ui.theme.ThemeMode
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import app.resonance.data.GithubUpdateManager
import app.resonance.data.ResonanceApi
import app.resonance.data.SecureStore
import app.resonance.scrobble.DiscordRichPresence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit


class MainActivity : ComponentActivity() {
    private var detectionAccessGranted by mutableStateOf(false)
    private var appInForeground by mutableStateOf(false)
    private var resonanceImageLoader: ImageLoader? = null

    override fun onStart() {
        super.onStart()
        appInForeground = true
    }

    override fun onStop() {
        appInForeground = false
        super.onStop()
    }

    private fun updateDetectionAccess() {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        val component = ComponentName(this, app.resonance.scrobble.MediaSessionListener::class.java)
        detectionAccessGranted = enabled.split(":").any {
            it.equals(component.flattenToString(), ignoreCase = true) || it.equals(component.flattenToShortString(), ignoreCase = true)
        }
    }

    override fun onResume() {
        super.onResume()
        if (SecureStore(applicationContext).shareDiscordRichPresence()) {
            DiscordRichPresence.initialize(this)
        }
        updateDetectionAccess()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            resonanceImageLoader?.memoryCache?.clear()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (SecureStore(applicationContext).shareDiscordRichPresence()) {
            DiscordRichPresence.initialize(this)
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        val store = SecureStore(applicationContext)
        resonanceImageLoader = ImageLoader.Builder(applicationContext)
            .components { add(SvgDecoder.Factory()) }
            .memoryCache { MemoryCache.Builder(applicationContext).maxSizePercent(0.08).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("resonance-artwork")).maxSizeBytes(250L * 1024L * 1024L).build() }
            .crossfade(120)
            .build()
        Coil.setImageLoader(resonanceImageLoader!!)
        setContent {
            var accentKey by remember { mutableStateOf(store.accentKey() ?: "emerald") }
            var themeModeKey by remember { mutableStateOf(store.themeModeKey() ?: "dark") }
            ResonanceTheme(
                accent = AccentOption.fromKey(accentKey),
                mode = ThemeMode.fromKey(themeModeKey)
            ) {
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onBackground
                ) {
                    ProvideTextStyle(
                        MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onBackground)
                    ) {
                        ResonanceApp(
                            store = store,
                            accentKey = accentKey,
                            onAccentChange = { key ->
                                accentKey = key
                                store.setAccentKey(key)
                            },
                            themeModeKey = themeModeKey,
                            onThemeModeChange = { key ->
                                themeModeKey = key
                                store.setThemeModeKey(key)
                            },
                            detectionAccessGranted = { detectionAccessGranted },
                            appInForeground = { appInForeground },
                            onLogin = { username, password, onResult ->
                                lifecycleScope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { ResonanceApi().login(username, password) }
                                    }
                                    result.onSuccess {
                                        store.saveSession(it.token, it.username, it.displayName, it.avatar)
                                        onResult(Result.success(it.username))
                                    }.onFailure {
                                        onResult(Result.failure(Exception(it.message?.take(180) ?: "Login failed")))
                                    }
                                }
                            },
                            onLogout = { onResult ->
                                lifecycleScope.launch {
                                    val token = store.token()
                                    val username = store.username()
                                    if (token != null && username != null) {
                                        withContext(Dispatchers.IO) {
                                            runCatching { ResonanceApi().logout(token, username) }
                                        }
                                    }
                                    store.clearSession()
                                    onResult()
                                }
                            },
                            onEnableDetection = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                            onOpenWebsite = { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://resonance.env.pm"))) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResonanceApp(
    store: SecureStore,
    accentKey: String,
    onAccentChange: (String) -> Unit,
    themeModeKey: String,
    onThemeModeChange: (String) -> Unit,
    detectionAccessGranted: () -> Boolean,
    appInForeground: () -> Boolean,
    onLogin: (String, String, (Result<String>) -> Unit) -> Unit,
    onLogout: (() -> Unit) -> Unit,
    onEnableDetection: () -> Unit,
    onOpenWebsite: () -> Unit
) {
    var selected by remember { mutableIntStateOf(0) }
    val isAppInForeground = appInForeground()
    var startupUpdate by remember { mutableStateOf<GithubUpdateManager.Release?>(null) }
    LaunchedEffect(Unit) {
        startupUpdate = withContext(Dispatchers.IO) {
            runCatching { GithubUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME) }.getOrNull()
        }
    }
    startupUpdate?.let { release ->
        AlertDialog(
            onDismissRequest = { startupUpdate = null },
            title = { Text("Resonance update available") },
            text = { Text("Version ${release.version} is ready. Open Profile to download and install it.") },
            confirmButton = {
                TextButton(onClick = {
                    selected = 3
                    startupUpdate = null
                }) { Text("View update") }
            },
            dismissButton = {
                TextButton(onClick = { startupUpdate = null }) { Text("Later") }
            }
        )
    }
    var username by remember { mutableStateOf(store.username()) }
    val tabs = listOf("Home", "Stats", "History", "Profile")
    val icons = listOf(Icons.Default.Home, Icons.Default.BarChart, Icons.Default.History, Icons.Default.Person)
    val context = androidx.compose.ui.platform.LocalContext.current
    val hazeState = remember { HazeState() }
    var floatingNavigationBarEnabled by remember { mutableStateOf(store.floatingNavigationBarEnabled()) }
    var floatingNavigationBarBlurEnabled by remember { mutableStateOf(store.floatingNavigationBarBlurEnabled()) }
    var profileData by remember { mutableStateOf<ResonanceApi.Profile?>(null) }
    var profileLoading by remember { mutableStateOf(false) }
    var profileRefreshKey by remember { mutableIntStateOf(0) }
    var showLogin by remember { mutableStateOf(false) }
    var loginName by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var loginBusy by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }
    var floatingNowPlaying by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var floatingArtworkUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(username, floatingNowPlaying?.optString("artist"), floatingNowPlaying?.optString("track")) {
        val current = floatingNowPlaying ?: run { floatingArtworkUrl = null; return@LaunchedEffect }
        val token = store.token() ?: run { floatingArtworkUrl = null; return@LaunchedEffect }
        val artist = current.optString("artist")
        val track = current.optString("track")
        val album = current.optString("album").takeIf { it.isNotBlank() && it != "null" }
        val artworkKey = "$artist|||$track"
        floatingArtworkUrl = store.cachedArtworkUrls(username.orEmpty())[artworkKey]
        if (floatingArtworkUrl == null) {
            val resolved = withContext(Dispatchers.IO) {
                runCatching { ResonanceApi().artwork(token, artist, track, album) }.getOrNull()
            }
            floatingArtworkUrl = resolved
            val accountName = username
            if (resolved != null && !accountName.isNullOrBlank()) {
                store.saveArtworkUrls(accountName, mapOf(artworkKey to resolved))
            }
        }
    }
    LaunchedEffect(username, profileRefreshKey) {
        val account = username
        val token = store.token()
        if (account.isNullOrBlank() || token.isNullOrBlank()) {
            profileData = null
            profileLoading = false
            return@LaunchedEffect
        }
        profileLoading = true
        val result = withContext(Dispatchers.IO) {
            runCatching { ResonanceApi().profile(token, account) }
        }
        result.onSuccess {
            profileData = it
            store.updateIdentity(it.displayName, it.avatar)
        }
        profileLoading = false
    }
    // Launcher aliases are intentionally not toggled during a live theme change:
    // Android launchers may terminate the activity while component states change.

    LaunchedEffect(context, isAppInForeground) {
        if (!isAppInForeground) return@LaunchedEffect
        var lastVisibleKey: String? = null
        while (true) {
            val raw = context.getSharedPreferences(
                app.resonance.scrobble.MediaSessionListener.NOW_PLAYING_PREFS,
                android.content.Context.MODE_PRIVATE
            ).getString("snapshot", null)
            val parsed = raw?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val age = parsed?.optLong("updated_at", 0L)?.let { System.currentTimeMillis() - it } ?: Long.MAX_VALUE
            val visible = parsed?.takeIf { age in 0..8_000L }
            val visibleKey = visible?.let {
                listOf(
                    it.optString("track"),
                    it.optString("artist"),
                    it.optString("album"),
                    it.optString("artwork"),
                    it.optBoolean("is_playing").toString()
                ).joinToString("|")
            }
            if (visibleKey != lastVisibleKey) {
                floatingNowPlaying = visible
                lastVisibleKey = visibleKey
            }
            delay(2_000L)
        }
    }

    CompositionLocalProvider(LocalResonanceHazeState provides hazeState) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxSize()) {
        when (selected) {
            0 -> HomePage(Modifier.fillMaxSize(), store, username, detectionAccessGranted(), onEnableDetection, hazeState, isAppInForeground)
            1 -> StatsScreen(
                store = store,
                username = username,
                serverHost = "resonance.env.pm",
                floatingBarBottomPadding = 160.dp,
                hazeState = hazeState,
                onRequestLogin = { selected = 3; showLogin = true }
            )
            2 -> HistoryPage(Modifier.fillMaxSize(), store, username, hazeState)
            else -> ProfileScreen(
                store = store,
                username = username,
                displayName = profileData?.displayName ?: store.displayName(),
                avatar = profileData?.avatar ?: store.avatar(),
                profile = profileData,
                profileLoading = profileLoading,
                pendingCount = store.pendingCount(),
                detectionEnabled = detectionAccessGranted(),
                accentKey = accentKey,
                onAccentChange = onAccentChange,
                themeModeKey = themeModeKey,
                onThemeModeChange = onThemeModeChange,
                floatingNavigationBarEnabled = floatingNavigationBarEnabled,
                onFloatingNavigationBarChange = {
                    floatingNavigationBarEnabled = it
                    store.setFloatingNavigationBarEnabled(it)
                },
                floatingNavigationBarBlurEnabled = floatingNavigationBarBlurEnabled,
                onFloatingNavigationBarBlurChange = {
                    floatingNavigationBarBlurEnabled = it
                    store.setFloatingNavigationBarBlurEnabled(it)
                },
                floatingBarBottomPadding = 160.dp,
                hazeState = hazeState,
                serverUrl = "https://resonance.env.pm",
                onEnableDetection = onEnableDetection,
                onOpenWebsite = onOpenWebsite,
                onRequestLogin = { showLogin = true },
                onRefreshProfile = { profileRefreshKey++ },
                onLogout = { onLogout { username = null; profileData = null } }
            )
        }
        }

        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(
                    horizontal = if (floatingNavigationBarEnabled) 16.dp else 0.dp,
                    vertical = if (floatingNavigationBarEnabled) 12.dp else 0.dp
                )
                .then(
                    if (floatingNavigationBarEnabled) {
                        Modifier.clip(RoundedCornerShape(28.dp)).then(
                            if (floatingNavigationBarBlurEnabled) Modifier.hazeEffect(
                                state = hazeState,
                                style = HazeStyle(
                                    backgroundColor = Color(0xA60D0D0D),
                                    blurRadius = 22.dp,
                                    tint = HazeTint(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                    noiseFactor = 0f
                                )
                            ) else Modifier.background(Color(0xF20D0D0D))
                        )
                    } else Modifier.background(Color(0xF20D0D0D))
                )
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .then(
                        if (floatingNavigationBarEnabled) {
                            Modifier
                                .background(
                                    if (floatingNavigationBarBlurEnabled) Color(0x880D0D0D) else Color(0xF20D0D0D),
                                    RoundedCornerShape(28.dp)
                                )
                                .border(
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
                                    RoundedCornerShape(28.dp)
                                )
                                .clip(RoundedCornerShape(28.dp))
                                .padding(8.dp)
                        } else Modifier
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            if (floatingNowPlaying != null) {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val artwork = floatingNowPlaying?.optString("artwork")?.takeIf { it.isNotBlank() && it != "null" }
                    val remoteArtwork = floatingArtworkUrl
                    Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                        if (artwork != null || remoteArtwork != null) {
                            AsyncImage(model = artwork?.let { if (it.startsWith("/")) java.io.File(it) else it } ?: remoteArtwork,
                                contentDescription = "Now playing album art", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(floatingNowPlaying?.optString("track") ?: "Nothing playing", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(floatingNowPlaying?.optString("artist") ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
                    }
                    Icon(if (floatingNowPlaying?.optBoolean("is_playing", false) == true) Icons.Default.GraphicEq else Icons.Default.Pause,
                        null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, label ->
                    val active = selected == index
                    Column(
                        Modifier.weight(1f).clip(CircleShape)
                            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { selected = index }
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icons[index], contentDescription = label,
                                tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
            }
        }
    }
    }

    if (showLogin) {
        AlertDialog(
            onDismissRequest = { if (!loginBusy) showLogin = false },
            title = { Text("Connect to Resonance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sign in with your existing Resonance account.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = loginName, onValueChange = { loginName = it },
                        label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(value = loginPassword, onValueChange = { loginPassword = it },
                        label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    loginError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !loginBusy && loginName.isNotBlank() && loginPassword.isNotBlank(), onClick = {
                    loginBusy = true
                    loginError = null
                    onLogin(loginName.trim(), loginPassword) { result ->
                        loginBusy = false
                        result.onSuccess {
                            username = it
                            showLogin = false
                            loginPassword = ""
                        }.onFailure { loginError = it.message ?: "Unable to sign in" }
                    }
                }) { Text(if (loginBusy) "Connecting…" else "Sign in") }
            },
            dismissButton = { TextButton(enabled = !loginBusy, onClick = { showLogin = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PageHeader(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center) {
            AsyncImage(
                model = "file:///android_asset/resonance-logo.svg",
                contentDescription = "Resonance logo",
                modifier = Modifier.size(30.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

private suspend fun resolveArtworkBatch(
    store: SecureStore,
    username: String,
    token: String,
    targets: List<Triple<String, String?, String?>>
): Map<String, String> {
    val cached = store.cachedArtworkUrls(username)
    val unique = targets.distinctBy { "${it.first}|||${it.second.orEmpty()}|||${it.third.orEmpty()}" }
    val loaded = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(4)
        coroutineScope {
            unique.map { (artist, track, album) ->
                async {
                    semaphore.withPermit {
                        val key = when {
                            track != null -> "$artist|||${track}"
                            album != null -> "$artist|||album:${album}"
                            else -> "$artist|||artist"
                        }
                        if (cached[key] != null) return@withPermit key to cached.getValue(key)
                        val url = runCatching { ResonanceApi().artwork(token, artist, track, album) }.getOrNull()
                        if (url.isNullOrBlank()) null else key to url
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }
    store.saveArtworkUrls(username, loaded)
    return cached + loaded
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomePage(modifier: Modifier, store: SecureStore, username: String?, detectionEnabled: Boolean, onEnableDetection: () -> Unit, hazeState: HazeState, isAppInForeground: Boolean) {
    var recent by remember { mutableStateOf<org.json.JSONArray?>(null) }
    var today by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var recommendations by remember { mutableStateOf<org.json.JSONArray?>(null) }
    var recommendationMeta by remember { mutableStateOf("Audra · personalized for you") }
    var loadingRecommendations by remember { mutableStateOf(false) }
    var recommendationError by remember { mutableStateOf<String?>(null) }
    var artworkUrls by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var nowPlaying by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var nowPlayingArtwork by remember { mutableStateOf<String?>(null) }

    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(username, refreshKey) {
        val token = store.token()
        if (username == null || token == null) {
            recent = null
            today = null
            recommendations = null
            loadingRecommendations = false
            return@LaunchedEffect
        }
        store.cachedHistory(username)?.let { cached ->
            val firstFive = org.json.JSONArray()
            for (index in 0 until minOf(5, cached.length())) cached.optJSONObject(index)?.let(firstFive::put)
            recent = firstFive
        }
        store.cachedWrapped(username, "day")?.let { today = it }
        val cachedRecommendations = store.cachedRecommendations(username)
        if (cachedRecommendations != null) {
            recommendations = cachedRecommendations.optJSONArray("items") ?: org.json.JSONArray()
            recommendationMeta = listOf(cachedRecommendations.optString("engine"), cachedRecommendations.optString("phase"), cachedRecommendations.optString("source"))
                .filter { value -> value.isNotBlank() }.joinToString(" · ").ifBlank { "Saved recommendations" }
        }
        loadingRecommendations = true
        val results = withContext(Dispatchers.IO) {
            coroutineScope {
                val api = ResonanceApi()
                val recentRequest = async { runCatching { api.recentListens(token, username, 100) } }
                val wrappedRequest = async { runCatching { api.wrapped(token, username, "day") } }
                val recommendationsRequest = async { runCatching { api.recommendations(token, username, 8, refreshKey > 0) } }
                Triple(recentRequest.await(), wrappedRequest.await(), recommendationsRequest.await())
            }
        }
        results.first.onSuccess {
            val items = it.optJSONArray("items") ?: org.json.JSONArray()
            store.saveHistory(username, items)
            val firstFive = org.json.JSONArray()
            for (index in 0 until minOf(5, items.length())) items.optJSONObject(index)?.let(firstFive::put)
            recent = firstFive
        }
        results.second.onSuccess {
            today = it
            store.saveWrapped(username, "day", it)
        }
        results.third.onSuccess {
            store.saveRecommendations(username, it)
            recommendations = it.optJSONArray("items") ?: org.json.JSONArray()
            recommendationMeta = listOf(it.optString("engine"), it.optString("phase"), it.optString("source"))
                .filter { value -> value.isNotBlank() }.joinToString(" · ").ifBlank { "Personalized for your listening" }
            recommendationError = null
        }.onFailure {
            if (recommendations == null) recommendationError = it.message ?: "Unable to load recommendations"
        }
        loadingRecommendations = false
    }

    LaunchedEffect(username, recommendations, recent) {
        val token = store.token()
        if (token.isNullOrBlank() || username == null) {
            artworkUrls = emptyMap()
            return@LaunchedEffect
        }
        val targets = buildList {
            val recs = recommendations
            if (recs != null) for (i in 0 until recs.length()) {
                val item = recs.optJSONObject(i) ?: continue
                val artist = item.optString("artist")
                val track = item.optString("track")
                if (artist.isNotBlank() && track.isNotBlank()) add(Triple(artist, track, item.optString("album").takeIf { it.isNotBlank() }))
            }
            val listens = recent
            if (listens != null) for (i in 0 until listens.length()) {
                val item = listens.optJSONObject(i) ?: continue
                val artist = item.optString("artist")
                val track = item.optString("track")
                if (artist.isNotBlank() && track.isNotBlank()) add(Triple(artist, track, item.optString("album").takeIf { it.isNotBlank() }))
            }
        }.distinctBy { it.first + "|||" + it.second }
        artworkUrls = artworkUrls + store.cachedArtworkUrls(username)
        val loaded = resolveArtworkBatch(store, username, token, targets)
        artworkUrls = artworkUrls + loaded
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(context, isAppInForeground) {
        if (!isAppInForeground) return@LaunchedEffect
        var lastVisibleKey: String? = null
        while (true) {
            val raw = context.getSharedPreferences(
                app.resonance.scrobble.MediaSessionListener.NOW_PLAYING_PREFS,
                android.content.Context.MODE_PRIVATE
            ).getString("snapshot", null)
            val parsed = raw?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
            val age = parsed?.optLong("updated_at", 0L)?.let { System.currentTimeMillis() - it } ?: Long.MAX_VALUE
            val visible = parsed?.takeIf { age in 0..8_000L }
            val visibleKey = visible?.let {
                listOf(
                    it.optString("track"),
                    it.optString("artist"),
                    it.optString("album"),
                    it.optString("artwork"),
                    it.optBoolean("is_playing").toString()
                ).joinToString("|")
            }
            if (visibleKey != lastVisibleKey) {
                nowPlaying = visible
                lastVisibleKey = visibleKey
            }
            delay(2_000L)
        }
    }

    LaunchedEffect(username, nowPlaying?.optString("artist"), nowPlaying?.optString("track")) {
        val token = store.token()
        val current = nowPlaying ?: run { nowPlayingArtwork = null; return@LaunchedEffect }
        if (token.isNullOrBlank()) { nowPlayingArtwork = null; return@LaunchedEffect }
        val artist = current.optString("artist")
        val track = current.optString("track")
        val album = current.optString("album").takeIf { it.isNotBlank() && it != "null" }
        val artworkKey = "$artist|||$track"
        nowPlayingArtwork = store.cachedArtworkUrls(username.orEmpty())[artworkKey]
        if (nowPlayingArtwork == null) {
            val resolved = withContext(Dispatchers.IO) {
                runCatching { ResonanceApi().artwork(token, artist, track, album) }.getOrNull()
            }
            nowPlayingArtwork = resolved
            if (resolved != null && !username.isNullOrBlank()) {
                store.saveArtworkUrls(username, mapOf(artworkKey to resolved))
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = loadingRecommendations,
        onRefresh = { if (username != null) refreshKey++ },
        modifier = modifier.fillMaxSize()
    ) {
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).hazeSource(hazeState),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 2.dp, bottom = 28.dp + 160.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item { DestinationTitle("Home", "Your music, remembered.") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("LAST SCROBBLES", hazeState)
                    Spacer(Modifier.weight(1f))
                    Text("Your recent listening", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                if (recent == null) EmptyState("Your latest scrobbles will appear here.")
                else if (recent!!.length() == 0) EmptyState("No scrobbles yet. Start listening with detection enabled.")
                else RecentScrobbleOrbit(recent!!, artworkUrls)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SectionTitle("MADE FOR YOU")
                    Text("Your next favourites", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(recommendationMeta, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
                TextButton(enabled = username != null && !loadingRecommendations, onClick = { refreshKey++ }) {
                    Icon(Icons.Default.Refresh, null)
                    Spacer(Modifier.width(5.dp))
                    Text(if (loadingRecommendations) "Refreshing" else "Refresh")
                }
            }
        }
        if (username == null) {
            item { EmptyState("Connect your account to get personal track recommendations.") }
        } else if (recommendations == null) {
            item { EmptyState(recommendationError ?: "Finding your next favourites…") }
        } else if (recommendations!!.length() == 0) {
            item { EmptyState("Your recommendations will appear after Resonance has enough listening data.") }
        } else {
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                ) {
                    items(
                        count = minOf(recommendations!!.length(), 10),
                        key = { index ->
                            val item = recommendations?.optJSONObject(index)
                            "${item?.optString("artist")}|${item?.optString("track")}|$index"
                        }
                    ) { index ->
                        val pick = recommendations?.optJSONObject(index)
                        if (pick != null) {
                            val score = pick.optDouble("score", 0.0).coerceIn(0.0, 1.0)
                            val artistName = pick.optString("artist", "Unknown artist")
                            val trackName = pick.optString("track", "Unknown track")
                            val artwork = artworkUrls["$artistName|||$trackName"]
                            Column(
                                Modifier.width(164.dp).background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(18.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(1f)
                                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(13.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (artwork != null) {
                                        AsyncImage(model = artwork, contentDescription = "Artwork for $trackName",
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp)),
                                            contentScale = ContentScale.Crop)
                                    } else {
                                        Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                                    }
                                }
                                Text(trackName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                                Text(artistName, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Match", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                    Spacer(Modifier.weight(1f))
                                    Text(String.format(java.util.Locale.US, "%.0f%%", score * 100),
                                        color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(Modifier.fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))) {
                                    Box(Modifier.fillMaxWidth(score.toFloat()).height(3.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)))
                                }
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("TODAY") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard((today?.optLong("total_plays", 0L) ?: 0L).toString(), "Scrobbles", Modifier.weight(1f))
                MetricCard((today?.optLong("total_artists", 0L) ?: 0L).toString(), "Artists", Modifier.weight(1f))
                MetricCard("${today?.optLong("minutes", 0L) ?: 0L} min", "Listening", Modifier.weight(1f))
            }
        }
    }
    }
}
@Composable
private fun RecentScrobbleOrbit(recent: org.json.JSONArray, artworkUrls: Map<String, String>) {
    val count = minOf(recent.length(), 5)
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        val first = recent.optJSONObject(0)
        if (first != null) {
            val track = first.optString("track", "Unknown track")
            val artist = first.optString("artist", "Unknown artist")
            val art = artworkUrls[artist + "|||" + track]
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(22.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("LATEST LISTEN", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (art != null) AsyncImage(model = art, contentDescription = null,
                        modifier = Modifier.size(104.dp).background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                    else Box(Modifier.size(104.dp).background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(42.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(track, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                        Text(artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, maxLines = 1)
                        Text(first.optString("listened_at").replace("T", " · ").take(16), color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
        if (count > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (index in 1 until minOf(count, 3)) RecentMiniTile(recent.optJSONObject(index), artworkUrls, Modifier.weight(1f))
        }
        if (count > 3) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (index in 3 until count) RecentMiniTile(recent.optJSONObject(index), artworkUrls, Modifier.weight(1f))
        }
    }
}

@Composable
private fun RecentMiniTile(item: org.json.JSONObject?, artworkUrls: Map<String, String>, modifier: Modifier) {
    if (item == null) return
    val track = item.optString("track", "Unknown track")
    val artist = item.optString("artist", "Unknown artist")
    val art = artworkUrls[artist + "|||" + track]
    Row(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(13.dp)).padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (art != null) AsyncImage(model = art, contentDescription = null,
            modifier = Modifier.size(38.dp).background(MaterialTheme.colorScheme.background, RoundedCornerShape(7.dp)), contentScale = ContentScale.Crop)
        else Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text(track, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, maxLines = 1)
        }
    }
}

@Composable
private fun StatsPage(modifier: Modifier, store: SecureStore, username: String?) {
    var period by remember { mutableStateOf("month") }
    var recap by remember { mutableStateOf<org.json.JSONObject?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(username, period) {
        val token = store.token()
        if (username == null || token == null) {
            recap = null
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
            error = it.message ?: "Unable to load your stats"
        }
        loading = false
    }

    val periods = listOf("day", "week", "month", "year", "all")
    val labels = listOf("DAY", "WEEK", "MONTH", "YEAR", "ALL")
    val topArtists = recap?.optJSONArray("top_artists")
    val topAlbums = recap?.optJSONArray("top_albums")
    val topTracks = recap?.optJSONArray("top_tracks")
    val context = androidx.compose.ui.platform.LocalContext.current
    var statsArtwork by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(username, period, recap) {
        val token = store.token()
        if (username == null || token.isNullOrBlank() || recap == null) {
            statsArtwork = emptyMap()
            return@LaunchedEffect
        }
        val targets = buildList {
            fun addItems(array: org.json.JSONArray?, kind: String) {
                if (array == null) return
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val artist = item.optString("artist")
                    val album = item.optString("album").takeIf { it.isNotBlank() && it != "null" }
                    val track = item.optString("track").takeIf { it.isNotBlank() && it != "null" }
                    when (kind) {
                        "artist" -> if (artist.isNotBlank()) add(Triple(artist, null, null))
                        "album" -> if (artist.isNotBlank() && album != null) add(Triple(artist, null, album))
                        else -> if (artist.isNotBlank() && track != null) add(Triple(artist, track, album))
                    }
                }
            }
            addItems(topArtists, "artist")
            addItems(topAlbums, "album")
            addItems(topTracks, "track")
        }
        statsArtwork = resolveArtworkBatch(store, username, token, targets)
    }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PageHeader("Stats", "A portrait of your listening.")
                }
                if (recap != null) {
                    TextButton(onClick = {
                        val data = recap ?: return@TextButton
                        val summary = buildString {
                            append("My Resonance listening stats · ").append(period.uppercase()).append("\n\n")
                            append("Plays: ").append(data.optLong("total_plays", 0L)).append("\n")
                            append("Listening: ").append(data.optLong("minutes", 0L)).append(" minutes\n")
                            append("Artists: ").append(data.optLong("total_artists", 0L)).append("\n")
                            append("Tracks: ").append(data.optLong("total_tracks", 0L)).append("\n")
                            append("Current streak: ").append(data.optLong("streak_days", 0L)).append(" days")
                        }
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, summary)
                        context.startActivity(Intent.createChooser(send, "Share listening stats"))
                    }) {
                        Icon(Icons.Default.Share, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            }
        }
        item { FilterRow(labels, labels[periods.indexOf(period)]) { selected ->
            period = periods[labels.indexOf(selected)]
        } }
        if (username == null) {
            item { EmptyState("Connect your Resonance account to see your listening statistics.") }
        } else if (loading && recap == null) {
            item { EmptyState("Loading your listening stats…") }
        } else if (error != null && recap == null) {
            item { EmptyState(error ?: "Unable to load stats") }
        } else if (recap != null) {
            item {
                SectionTitle("LISTENING OVERVIEW")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(recap?.optLong("total_plays", 0L).toString(), "Plays", Modifier.weight(1f))
                    MetricCard(recap?.optLong("minutes", 0L)?.let { "$it min" } ?: "0 min", "Listening", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(recap?.optLong("total_tracks", 0L).toString(), "Tracks", Modifier.weight(1f))
                    MetricCard(recap?.optLong("total_artists", 0L).toString(), "Artists", Modifier.weight(1f))
                }
            }
            item { ActivityHeatmap(recap?.optJSONObject("activity")) }
            item { ListeningClock(recap?.optJSONArray("listening_clock")) }
            item { RankedSection("TOP ARTISTS", topArtists, "artist", statsArtwork) }
            item { RankedSection("TOP ALBUMS", topAlbums, "album", statsArtwork) }
            item { RankedSection("TOP TRACKS", topTracks, "track", statsArtwork) }
            item {
                SectionTitle("LISTENING INSIGHTS")
                Spacer(Modifier.height(8.dp))
                val days = recap?.optLong("days_active", 0L) ?: 0L
                val streak = recap?.optLong("streak_days", 0L) ?: 0L
                val longest = recap?.optLong("longest_streak", 0L) ?: 0L
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$days active days", fontWeight = FontWeight.SemiBold)
                    Text("$streak-day current streak · $longest-day longest streak", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    Text("New artists discovered: ${recap?.optInt("new_artists", 0) ?: 0}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        }
        if (error != null && recap != null) item { Text(error ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
    }
}


@Composable
private fun ActivityHeatmap(activity: org.json.JSONObject?) {
    val weeks = activity?.optJSONArray("weeks")
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("LISTENING ACTIVITY", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
        if (weeks == null || weeks.length() == 0) {
            Text("Activity data is not available for this period.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        } else {
            val maxCount = (0 until weeks.length()).maxOfOrNull { index ->
                val week = weeks.optJSONArray(index)
                (0 until (week?.length() ?: 0)).maxOfOrNull { day -> week?.optInt(day, 0) ?: 0 } ?: 0
            }?.coerceAtLeast(1) ?: 1
            val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                dayLabels.forEachIndexed { dayIndex, dayLabel ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(dayLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, modifier = Modifier.width(14.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (weekIndex in 0 until weeks.length()) {
                                val count = weeks.optJSONArray(weekIndex)?.optInt(dayIndex, 0) ?: 0
                                val shade = when {
                                    count <= 0 -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    count.toFloat() / maxCount >= 0.75f -> MaterialTheme.colorScheme.primary
                                    count.toFloat() / maxCount >= 0.4f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.68f)
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                                }
                                Box(Modifier.size(9.dp).background(shade, RoundedCornerShape(2.dp)))
                            }
                        }
                    }
                }
            }
            Text("Less  ▪ ▪ ▪  More", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ListeningClock(clock: org.json.JSONArray?) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionTitle("LISTENING CLOCK")
                Text("When you listen", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.Default.Schedule, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (clock == null || clock.length() == 0) {
            Text("Listening clock data isn't available for this period.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        } else {
            val maxCount = (0 until minOf(24, clock.length())).maxOfOrNull { hour ->
                val days = clock.optJSONArray(hour)
                (0..6).maxOfOrNull { day -> days?.optInt(day, 0) ?: 0 } ?: 0
            }?.coerceAtLeast(1) ?: 1
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (hour in 0 until minOf(24, clock.length())) {
                    val days = clock.optJSONArray(hour)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (day in 0..6) {
                            val count = days?.optInt(day, 0) ?: 0
                            val shade = when {
                                count <= 0 -> MaterialTheme.colorScheme.surfaceContainerHigh
                                count.toFloat() / maxCount >= 0.75f -> MaterialTheme.colorScheme.primary
                                count.toFloat() / maxCount >= 0.4f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.68f)
                                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
                            }
                            Box(Modifier.weight(1f).fillMaxWidth().aspectRatio(1f)
                                .background(shade, RoundedCornerShape(2.dp)))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("00", "06", "12", "18", "23").forEach {
                    Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
                }
            }
            Text("Monday to Sunday · brighter cells are busier hours", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        }
    }
}

@Composable
private fun RankedSection(title: String, items: org.json.JSONArray?, key: String, artworkUrls: Map<String, String>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        if (items == null || items.length() == 0) {
            EmptyState("No listening data for this period yet.")
        } else {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp)) {
                for (index in 0 until minOf(items.length(), 5)) {
                    val item = items.optJSONObject(index) ?: continue
                    val name = when (key) {
                        "artist" -> item.optString("artist")
                        "album" -> item.optString("album")
                        else -> item.optString("track")
                    }
                    val artist = item.optString("artist")
                    val plays = item.optLong("plays", 0L)
                    val artKey = when (key) {
                        "artist" -> "$name|||artist"
                        "album" -> "$artist|||album:$name"
                        else -> "$artist|||$name"
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text((index + 1).toString().padStart(2, '0'), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(30.dp))
                        val artwork = artworkUrls[artKey]
                        if (artwork != null) {
                            AsyncImage(model = artwork, contentDescription = "$name artwork",
                                modifier = Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop)
                            Spacer(Modifier.width(10.dp))
                        } else {
                            Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(name.ifBlank { "Unknown" }, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (key != "artist" && artist.isNotBlank()) Text(artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
                        }
                        Text("$plays", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                    }
                    if (index < minOf(items.length(), 5) - 1) Divider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun HistoryPage(modifier: Modifier, store: SecureStore, username: String?, hazeState: HazeState) {
    var listens by remember { mutableStateOf<org.json.JSONArray?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var historyArtwork by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(username, refreshKey) {
        if (username == null) { listens = null; return@LaunchedEffect }
        store.cachedHistory(username)?.let { listens = it }
        val token = store.token() ?: return@LaunchedEffect
        loading = true; error = null
        val result = withContext(Dispatchers.IO) { runCatching { ResonanceApi().recentListens(token, username, 100) } }
        result.onSuccess { val latest = it.optJSONArray("items") ?: org.json.JSONArray(); store.saveHistory(username, latest); listens = latest }
            .onFailure { error = it.message ?: "Unable to refresh listening history" }
        loading = false
    }
    LaunchedEffect(username, listens) {
        val token = store.token()
        if (username == null || token.isNullOrBlank() || listens == null) {
            historyArtwork = emptyMap()
            return@LaunchedEffect
        }
        val targets = buildList {
            val data = listens ?: return@buildList
            for (i in 0 until minOf(data.length(), 50)) {
                val item = data.optJSONObject(i) ?: continue
                val artist = item.optString("artist")
                val track = item.optString("track")
                val album = item.optString("album").takeIf { it.isNotBlank() && it != "null" }
                if (artist.isNotBlank() && track.isNotBlank()) add(Triple(artist, track, album))
            }
        }
        historyArtwork = resolveArtworkBatch(store, username, token, targets)
    }
    PullToRefreshBox(
        isRefreshing = loading,
        onRefresh = { if (username != null) refreshKey++ },
        modifier = modifier.fillMaxSize()
    ) {
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).hazeSource(hazeState), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 2.dp, bottom = 28.dp + 160.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { DestinationTitle("History", "Your latest listening activity.") }
        if (username == null) item { EmptyState("Connect your Resonance account to see your listening history.") }
        else if (listens == null && loading) item { EmptyState("Loading your listening history…") }
        else if (error != null && listens == null) item { EmptyState(error ?: "Unable to load history") }
        else if (listens != null && listens!!.length() == 0) item { EmptyState("No listens recorded yet. Start playing music with detection enabled.") }
        else { items(
            count = listens?.length() ?: 0,
            key = { index ->
                val item = listens?.optJSONObject(index)
                "${item?.optString("listened_at")}|${item?.optString("artist")}|${item?.optString("track")}|$index"
            }
        ) { index -> val item = listens?.optJSONObject(index); if (item != null) {
            val artist = item.optString("artist", "Unknown artist"); val track = item.optString("track", "Unknown track"); val album = item.optString("album"); val date = item.optString("listened_at").substringBefore("T")
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                val art = historyArtwork["$artist|||${track}"]
                Box(Modifier.size(46.dp).background(Color(0xFF292929), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                    if (art != null) AsyncImage(model = art, contentDescription = "$track artwork",
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(track, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1); Text(artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
                    if (album.isNotBlank() && album != "null") Text(album, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp) }
                Text(date, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp) }
        } } }
        if (error != null && listens != null) item { Text("Couldn't refresh. Showing saved history.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
    }
    }
}
@Composable
private fun ProfilePage(
    modifier: Modifier,
    username: String?,
    store: SecureStore,
    onEnableDetection: () -> Unit,
    onOpenWebsite: () -> Unit,
    onLogin: (String, String, (Result<String>) -> Unit) -> Unit,
    onLogout: () -> Unit
) {
    var showLogin by remember { mutableStateOf(false) }
    var loginName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var shareNowPlaying by remember(username) { mutableStateOf(store.shareNowPlaying()) }
    var scrobbleThreshold by remember(username) { mutableIntStateOf(store.scrobbleThresholdPercent()) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var profileData by remember(username) { mutableStateOf<org.json.JSONObject?>(null) }
    LaunchedEffect(username) {
        profileData = null
        val token = store.token()
        if (username != null && !token.isNullOrBlank()) {
            profileData = withContext(Dispatchers.IO) {
                runCatching { ResonanceApi().userProfile(token, username) }.getOrNull()
            }
        }
    }
    val appContext = androidx.compose.ui.platform.LocalContext.current
    // Discover apps that advertise media playback/file handling, not every launcher app.
    // This keeps unrelated apps (weather, file managers, etc.) out of the source picker.
    val launchableApps = remember(appContext) {
        val pm = appContext.packageManager
        val mediaPackages = linkedSetOf<String>()

        val mediaIntents = listOf(
            Intent(Intent.ACTION_VIEW).setType("audio/*"),
            Intent(Intent.ACTION_GET_CONTENT).setType("audio/*"),
            Intent(Intent.ACTION_VIEW).setType("video/*"),
            Intent(Intent.ACTION_GET_CONTENT).setType("video/*"),
            Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.APP_MUSIC")
        )
        mediaIntents.forEach { intent ->
            pm.queryIntentActivities(intent, 0).forEach { info ->
                info.activityInfo?.packageName?.let { mediaPackages.add(it) }
            }
        }

        // Many streaming apps expose playback through a media browser/session service
        // rather than an audio-file picker activity.
        listOf(
            "android.media.browse.MediaBrowserService",
            "androidx.media3.session.MediaLibraryService",
            "androidx.media3.session.MediaSessionService"
        ).forEach { action ->
            pm.queryIntentServices(Intent(action), 0).forEach { info ->
                info.serviceInfo?.packageName?.let { mediaPackages.add(it) }
            }
        }

        mediaPackages
            .filter { it != appContext.packageName }
            .mapNotNull { packageName ->
                try {
                    packageName to pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
                } catch (_: Exception) {
                    null
                }
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }
    var showMediaApps by remember { mutableStateOf(false) }
    var draftMediaApps by remember { mutableStateOf<Set<String>>(emptySet()) }
    val savedMediaApps = store.selectedMediaPackages()

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { PageHeader("Profile", "Your Resonance account.") }
        item {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(18.dp)).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(76.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    val avatar = profileData?.optString("avatar")?.takeIf { it.isNotBlank() && it != "null" }
                    val avatarModel = remember(avatar) {
                        if (avatar?.startsWith("data:image/") == true) {
                            runCatching {
                                val payload = avatar.substringAfter("base64,", "")
                                Base64.decode(payload, Base64.DEFAULT)
                            }.getOrNull()
                        } else avatar
                    }
                    if (avatarModel != null) {
                        AsyncImage(model = avatarModel, contentDescription = "Profile picture",
                            modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                    } else {
                        Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
                    }
                }
                Text(profileData?.optString("display_name")?.takeIf { !it.isNullOrBlank() && it != "null" } ?: (username ?: "Not connected"), fontWeight = FontWeight.SemiBold)
                Text(if (username == null) "Connect your Resonance account" else "Connected to Resonance",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                if (username != null) {
                    val totalScrobbles = profileData?.optLong("scrobble_count", -1L) ?: -1L
                    val createdAt = profileData?.optLong("created_at", 0L) ?: 0L
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (totalScrobbles >= 0) String.format(java.util.Locale.US, "%,d", totalScrobbles) else "—",
                                color = MaterialTheme.colorScheme.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("Scrobbles", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(store.pendingCount().toString(), color = if (store.pendingCount() > 0) Color(0xFFFFC36B) else MaterialTheme.colorScheme.primary,
                                fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("Pending", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (createdAt > 0L) java.text.SimpleDateFormat("yyyy", java.util.Locale.getDefault()).format(java.util.Date(createdAt * 1000L)) else "—",
                                color = MaterialTheme.colorScheme.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("Member since", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        }
                    }
                }
                if (username == null) {
                    Button(onClick = { showLogin = true }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onSurface)) {
                        Text("Connect account")
                    }
                } else {
                    OutlinedButton(onClick = { showLogoutConfirm = true }) { Text("Sign out") }
                }
            }
        }
        item { SettingRow("Music detection", "Grant notification access", Icons.Default.GraphicEq, onEnableDetection) }
        item {
            val sourceSummary = when {
                savedMediaApps == null -> "All supported apps"
                savedMediaApps.isEmpty() -> "No apps selected"
                else -> "${savedMediaApps.size} apps selected"
            }
            SettingRow("Scrobble from apps", sourceSummary, Icons.Default.MusicNote) {
                draftMediaApps = savedMediaApps ?: launchableApps.map { it.first }.toSet()
                showMediaApps = true
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(14.dp)).padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Scrobble after", fontWeight = FontWeight.SemiBold)
                        Text("Percentage of the track played before it is submitted.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    Text("$scrobbleThreshold%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = scrobbleThreshold.toFloat(),
                    onValueChange = { scrobbleThreshold = it.toInt() },
                    valueRange = 10f..100f,
                    steps = 17,
                    onValueChangeFinished = { store.setScrobbleThresholdPercent(scrobbleThreshold) }
                )
                Text("Tracks with unknown duration use the default time threshold.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
            }
        }
        if (username != null) {
            item {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(15.dp)).padding(15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Share Now Playing", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text("Publish your current track to Resonance. Your account privacy settings control who can see it. Off by default.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                    Switch(checked = shareNowPlaying, onCheckedChange = {
                        shareNowPlaying = it
                        store.setShareNowPlaying(it)
                    })
                }
            }
        }
        if (username != null) {
            val privacy = listOf(
                "Profile" to profileData?.optString("privacy_profile").orEmpty(),
                "Listening history" to profileData?.optString("privacy_history").orEmpty(),
                "Now playing" to profileData?.optString("privacy_nowplaying").orEmpty()
            ).filter { it.second.isNotBlank() && it.second != "null" }
            if (privacy.isNotEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(14.dp)).padding(15.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionTitle("PRIVACY")
                        privacy.forEach { (label, value) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(label, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                Text(value.replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                        Text("Visibility is controlled by your Resonance account settings on the website.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            }
        }
        item { SettingRow("Import listening history", "Open Resonance website importer", Icons.Default.OpenInBrowser, onOpenWebsite) }
        item { SettingRow("About", "Resonance for Android · 0.1.0", Icons.Default.Info) { } }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Sign out?") },
            text = { Text("Your session will be removed from this device. Pending listens remain associated with this account.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    onLogout()
                }) { Text("Sign out", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showLogoutConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showMediaApps) {
        AlertDialog(
            onDismissRequest = { showMediaApps = false },
            title = { Text("Scrobble from apps") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Only apps that advertise audio/video playback or a media session are listed. Apps not selected here will be ignored.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Select all", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Checkbox(checked = launchableApps.isNotEmpty() && draftMediaApps.containsAll(launchableApps.map { it.first }),
                            onCheckedChange = { checked ->
                                draftMediaApps = if (checked) launchableApps.map { it.first }.toSet() else emptySet()
                            })
                    }
                    Divider(color = MaterialTheme.colorScheme.outlineVariant)
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(launchableApps, key = { it.first }) { (packageName, appLabel) ->
                            Row(Modifier.fillMaxWidth().clickable {
                                draftMediaApps = if (packageName in draftMediaApps) draftMediaApps - packageName
                                    else draftMediaApps + packageName
                            }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(appLabel, modifier = Modifier.weight(1f), maxLines = 1)
                                Checkbox(checked = packageName in draftMediaApps, onCheckedChange = { checked ->
                                    draftMediaApps = if (checked) draftMediaApps + packageName else draftMediaApps - packageName
                                })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (launchableApps.isNotEmpty() && draftMediaApps.containsAll(launchableApps.map { it.first }))
                        store.resetMediaPackages()
                    else store.setSelectedMediaPackages(draftMediaApps)
                    showMediaApps = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showMediaApps = false }) { Text("Cancel") }
            }
        )
    }

    if (showLogin) {
        AlertDialog(
            onDismissRequest = { if (!busy) showLogin = false },
            title = { Text("Connect to Resonance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sign in with your existing Resonance account.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    OutlinedTextField(value = loginName, onValueChange = { loginName = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && loginName.isNotBlank() && password.isNotBlank(), onClick = {
                    busy = true
                    error = null
                    onLogin(loginName.trim(), password) { result ->
                        busy = false
                        result.onSuccess { showLogin = false; password = "" }
                            .onFailure { error = it.message ?: "Unable to sign in" }
                    }
                }) { Text(if (busy) "Connecting…" else "Sign in") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { showLogin = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SectionTitle(text: String, hazeState: HazeState? = LocalResonanceHazeState.current) {
    Text(
        text,
        color = MaterialTheme.colorScheme.primary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.2.sp,
        modifier = hazeState?.let { Modifier.hazeSource(it) } ?: Modifier
    )
}
@Composable
private fun EmptyState(text: String) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp)).padding(20.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}
@Composable
private fun MetricCard(value: String, label: String, modifier: Modifier) {
    Column(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}
@Composable
private fun FilterRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(24.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { option ->
            val active = option == selected
            Text(option, modifier = Modifier.weight(1f).background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(20.dp))
                .clickable { onSelect(option) }.padding(vertical = 10.dp),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}
@Composable
private fun SettingRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(15.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp) }
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}