package app.resonance.ui.screens

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.unit.dp
import app.resonance.BuildConfig
import app.resonance.data.GithubUpdateManager
import app.resonance.data.ResonanceApi
import app.resonance.data.SecureStore
import app.resonance.scrobble.DiscordRichPresence
import app.resonance.ui.components.Avatar
import app.resonance.ui.components.BrandMark
import app.resonance.ui.components.DestinationTitle
import app.resonance.ui.components.DetailRow
import app.resonance.ui.components.ResonanceCard
import app.resonance.ui.components.SectionHeader
import app.resonance.ui.components.StatCell
import app.resonance.ui.components.StatusPill
import app.resonance.ui.components.formatCount
import app.resonance.ui.components.memberSince
import app.resonance.ui.theme.AccentOption
import app.resonance.ui.theme.Amber
import app.resonance.ui.theme.LocalResonanceDarkTheme
import app.resonance.ui.theme.ThemeMode
import java.net.URLEncoder
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    store: SecureStore,
    username: String?,
    displayName: String?,
    avatar: String?,
    profile: ResonanceApi.Profile?,
    profileLoading: Boolean,
    pendingCount: Int,
    detectionEnabled: Boolean,
    accentKey: String,
    onAccentChange: (String) -> Unit,
    themeModeKey: String,
    onThemeModeChange: (String) -> Unit,
    floatingNavigationBarEnabled: Boolean,
    onFloatingNavigationBarChange: (Boolean) -> Unit,
    floatingNavigationBarBlurEnabled: Boolean,
    onFloatingNavigationBarBlurChange: (Boolean) -> Unit,
    floatingBarBottomPadding: Dp,
    hazeState: HazeState,
    serverUrl: String,
    onEnableDetection: () -> Unit,
    onOpenWebsite: () -> Unit,
    onRequestLogin: () -> Unit,
    onRefreshProfile: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var shareNowPlaying by remember(username) { mutableStateOf(store.shareNowPlaying()) }
    var shareDiscordPresence by remember { mutableStateOf(store.shareDiscordRichPresence()) }
    var scrobbleThresholdPercent by remember(username) {
        mutableStateOf(store.scrobbleThresholdPercent())
    }
    var savedMediaApps by remember(username) { mutableStateOf(store.selectedMediaPackages()) }
    var showMediaApps by remember { mutableStateOf(false) }
    var draftMediaApps by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showAccentSheet by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(profileLoading) {
        if (!profileLoading) refreshing = false
    }

    val launchableApps = remember(context) { discoverMediaApps(context.packageManager, context.packageName) }
    val sourceSummary = when {
        savedMediaApps == null -> "All supported apps"
        savedMediaApps!!.isEmpty() -> "No apps selected"
        else -> "${savedMediaApps!!.size} apps selected"
    }
    val openUrl = { url: String ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        Unit
    }
    val profileUrl = username?.let {
        "${serverUrl.trimEnd('/')}/user/" +
            URLEncoder.encode(it, Charsets.UTF_8.name()).replace("+", "%20")
    }
    val serverHost = "resonance.env.pm"

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            onRefreshProfile()
        },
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DestinationTitle(
                    title = "Profile",
                    subtitle = if (username == null) "Connect your listening life." else "Your Resonance account."
                )
            }
            item { SectionHeader("Integrations") }
            item {
                SettingsCard {
                    SwitchRow(
                        icon = Icons.Rounded.Share,
                        title = "Discord Rich Presence",
                        subtitle = "Show your current track on Discord. Requires the Discord Android app installed and signed in. Off by default.",
                        checked = shareDiscordPresence,
                        onCheckedChange = { enabled ->
                            shareDiscordPresence = enabled
                            store.setShareDiscordRichPresence(enabled)
                            if (!enabled) {
                                DiscordRichPresence.clear()
                            } else {
                                (context as? Activity)?.let { DiscordRichPresence.initialize(it) }
                                val snapshot = context.getSharedPreferences(
                                    "resonance_now_playing",
                                    android.content.Context.MODE_PRIVATE
                                ).getString("snapshot", null)
                                val current = snapshot?.let {
                                    runCatching { org.json.JSONObject(it) }.getOrNull()
                                }
                                if (current != null) {
                                    val duration = if (current.isNull("duration_ms")) null
                                        else current.optLong("duration_ms").takeIf { it > 0L }
                                    val artworkUrl = current.optString("discord_artwork").takeIf {
                                        it.isNotBlank() && it != "null"
                                    }
                                    DiscordRichPresence.update(
                                        current.optString("track"),
                                        current.optString("artist"),
                                        "",
                                        artworkUrl,
                                        current.optBoolean("is_playing", false),
                                        current.optLong("position_ms", 0L),
                                        duration
                                    )
                                    DiscordRichPresence.pumpCallbacks()
                                }
                            }
                        }
                    )
                }
            }

            if (profileLoading && profile != null) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }

            if (username == null) {
                item {
                    ConnectHero(
                        onRequestLogin = onRequestLogin,
                        onCreateAccount = onOpenWebsite
                    )
                }
                item { SectionHeader("This device") }
                item {
                    SettingsCard {
                        SettingRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = "Music detection",
                            subtitle = if (detectionEnabled) "Notification access granted"
                            else "Grant notification access after signing in",
                            tint = if (detectionEnabled) MaterialTheme.colorScheme.primary else Amber,
                            onClick = onEnableDetection
                        )
                        IndentedDivider()
                        SettingRow(
                            icon = Icons.Rounded.OpenInBrowser,
                            title = "Import listening history",
                            subtitle = "Bring in Last.fm or ListenBrainz history on the web",
                            onClick = { openUrl("${serverUrl.trimEnd('/')}/import") }
                        )
                        IndentedDivider()
                    }
                }
                item { SectionHeader("Appearance") }
                item {
                    AppearanceCard(
                        themeModeKey = themeModeKey,
                        accentKey = accentKey,
                        onThemeModeChange = onThemeModeChange,
                        onAccentClick = { showAccentSheet = true },
                        floatingNavigationBarEnabled = floatingNavigationBarEnabled,
                        onFloatingNavigationBarChange = onFloatingNavigationBarChange,
                        floatingNavigationBarBlurEnabled = floatingNavigationBarBlurEnabled,
                        onFloatingNavigationBarBlurChange = onFloatingNavigationBarBlurChange
                    )
                }
                item { AppUpdateCard() }
                item { AboutCard(serverHost) }
            } else {
                item {
                    IdentityCard(
                        username = username,
                        displayName = profile?.displayName ?: displayName,
                        avatar = profile?.avatar ?: avatar,
                        profile = profile,
                        pendingCount = pendingCount,
                        onOpenProfile = { profileUrl?.let(openUrl) }
                    )
                }
                item { SectionHeader("Scrobbling") }
                item {
                    SettingsCard {
                        SettingRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = "Music detection",
                            subtitle = if (detectionEnabled) "Notification access granted"
                            else "Needs notification access",
                            tint = if (detectionEnabled) MaterialTheme.colorScheme.primary else Amber,
                            trailing = if (detectionEnabled) "Manage" else "Enable",
                            onClick = onEnableDetection
                        )
                        IndentedDivider()
                        SettingRow(
                            icon = Icons.Rounded.MusicNote,
                            title = "Scrobble from apps",
                            subtitle = sourceSummary,
                            trailing = "Choose",
                            onClick = {
                                draftMediaApps = savedMediaApps
                                    ?: launchableApps.map { it.first }.toSet()
                                showMediaApps = true
                            }
                        )
                        IndentedDivider()
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Scrobble after",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "$scrobbleThresholdPercent%",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                "Percent of track played. Tracks with unknown duration use 4 minutes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                value = scrobbleThresholdPercent.toFloat(),
                                onValueChange = { scrobbleThresholdPercent = it.roundToInt() },
                                valueRange = 10f..100f,
                                steps = 17,
                                onValueChangeFinished = {
                                    store.setScrobbleThresholdPercent(scrobbleThresholdPercent)
                                }
                            )
                        }
                        IndentedDivider()
                        SwitchRow(
                            icon = Icons.Rounded.Share,
                            title = "Share now playing",
                            subtitle = "Publish your current track to your Resonance profile. Off by default.",
                            checked = shareNowPlaying,
                            onCheckedChange = {
                                shareNowPlaying = it
                                store.setShareNowPlaying(it)
                            }
                        )
                        IndentedDivider()
                        SettingRow(
                            icon = Icons.Rounded.CloudUpload,
                            title = "Upload queue",
                            subtitle = when (pendingCount) {
                                0 -> "All listens synced"
                                1 -> "1 listen waiting to upload"
                                else -> "$pendingCount listens waiting to upload"
                            },
                            tint = if (pendingCount == 0) MaterialTheme.colorScheme.primary else Amber
                        )
                    }
                }
                item { SectionHeader("Account") }
                item {
                    SettingsCard {
                        IndentedDivider()
                        SettingRow(
                            icon = Icons.Rounded.Language,
                            title = "View profile on the web",
                            subtitle = "$serverHost/user/$username",
                            onClick = { profileUrl?.let(openUrl) }
                        )
                        IndentedDivider()
                        SettingRow(
                            icon = Icons.Rounded.OpenInBrowser,
                            title = "Import listening history",
                            subtitle = "Import from Last.fm or ListenBrainz on the web",
                            onClick = { openUrl("${serverUrl.trimEnd('/')}/import") }
                        )
                        IndentedDivider()
                        SettingRow(
                            icon = Icons.Rounded.Logout,
                            title = "Sign out",
                            subtitle = "Remove this session from the device",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { showLogoutConfirm = true }
                        )
                    }
                }
                item { SectionHeader("Appearance") }
                item {
                    AppearanceCard(
                        themeModeKey = themeModeKey,
                        accentKey = accentKey,
                        onThemeModeChange = onThemeModeChange,
                        onAccentClick = { showAccentSheet = true },
                        floatingNavigationBarEnabled = floatingNavigationBarEnabled,
                        onFloatingNavigationBarChange = onFloatingNavigationBarChange,
                        floatingNavigationBarBlurEnabled = floatingNavigationBarBlurEnabled,
                        onFloatingNavigationBarBlurChange = onFloatingNavigationBarBlurChange
                    )
                }
                val privacyRows = listOfNotNull(
                    profile?.privacyProfile?.let { "Profile" to it },
                    profile?.privacyHistory?.let { "Listening history" to it },
                    profile?.privacyNowPlaying?.let { "Now playing" to it }
                )
                if (privacyRows.isNotEmpty()) {
                    item { SectionHeader("Privacy") }
                    item {
                        SettingsCard {
                            privacyRows.forEachIndexed { index, (label, value) ->
                                DetailRow(label, visibilityLabel(value))
                                if (index < privacyRows.lastIndex) IndentedDivider()
                            }
                            Text(
                                "Manage visibility from your profile settings on $serverHost.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                item { AppUpdateCard() }
                item { AboutCard(serverHost) }
            }
        }
    }

    if (showMediaApps) {
        MediaAppsSheet(
            apps = launchableApps,
            selected = draftMediaApps,
            onSelectedChange = { draftMediaApps = it },
            onDismiss = { showMediaApps = false },
            onSave = {
                if (launchableApps.isNotEmpty() && draftMediaApps.containsAll(launchableApps.map { it.first })) {
                    store.resetMediaPackages()
                    savedMediaApps = null
                } else {
                    store.setSelectedMediaPackages(draftMediaApps)
                    savedMediaApps = draftMediaApps
                }
                showMediaApps = false
            }
        )
    }

    if (showAccentSheet) {
        AccentSheet(
            selected = AccentOption.fromKey(accentKey),
            onSelect = { onAccentChange(it.key) },
            onDismiss = { showAccentSheet = false }
        )
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            icon = { Icon(Icons.Rounded.Logout, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Sign out?") },
            text = {
                Text(
                    "Your encrypted session will be removed from this device. Listens already detected stay in the upload queue for this account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    onLogout()
                }) {
                    Text("Sign out", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ConnectHero(onRequestLogin: () -> Unit, onCreateAccount: () -> Unit) {
    ResonanceCard(
        color = MaterialTheme.colorScheme.surfaceContainer,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
        contentPadding = PaddingValues(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            BrandMark(size = 38.dp, tint = MaterialTheme.colorScheme.primary)
        }
        Text("Bring your listening home.", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Sign in to keep a permanent, private record of what you play. Resonance will detect listens from your music apps and sync them automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onRequestLogin, modifier = Modifier.fillMaxWidth()) {
            Text("Connect account", modifier = Modifier.padding(vertical = 3.dp))
        }
        TextButton(
            onClick = onCreateAccount,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Create an account")
        }
    }
}

@Composable
private fun IdentityCard(
    username: String,
    displayName: String?,
    avatar: String?,
    profile: ResonanceApi.Profile?,
    pendingCount: Int,
    onOpenProfile: () -> Unit
) {
    val member = memberSince(profile?.createdAt)?.removePrefix("Member since ")
    ResonanceCard(
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(
                image = avatar,
                name = displayName ?: username,
                size = 84.dp
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = displayName ?: username,
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "@$username",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill("Connected", icon = Icons.Rounded.CheckCircle)
                    if (profile?.isAdmin == true) {
                        StatusPill(
                            text = "Admin",
                            tint = Amber,
                            container = Amber.copy(alpha = 0.12f)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            StatCell(
                value = profile?.scrobbleCount?.let(::formatCount) ?: "—",
                label = "Scrobbles",
                modifier = Modifier.weight(1f)
            )
            ProfileDivider()
            StatCell(
                value = if (pendingCount == 0) "0" else pendingCount.toString(),
                label = "Pending",
                modifier = Modifier.weight(1f),
                valueColor = if (pendingCount == 0) MaterialTheme.colorScheme.onBackground
                else Amber
            )
            ProfileDivider()
            StatCell(
                value = member ?: "—",
                label = "Member since",
                modifier = Modifier.weight(1.2f)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Profile, history and now playing visibility are managed on the web.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onOpenProfile) {
                Icon(
                    Icons.Rounded.OpenInBrowser,
                    contentDescription = "View profile on the web",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun AboutCard(serverHost: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("About")
        ResonanceCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 5.dp)) {
            DetailRow("Version", BuildConfig.VERSION_NAME)
            IndentedDivider()
            DetailRow("API", serverHost)
            IndentedDivider()
            DetailRow("Typeface", "Maven Pro · SIL OFL")
            IndentedDivider()
            DetailRow("Licence", "AGPL-3.0")
        }
    }
}

@Composable
private fun AppearanceCard(
    themeModeKey: String,
    accentKey: String,
    onThemeModeChange: (String) -> Unit,
    onAccentClick: () -> Unit,
    floatingNavigationBarEnabled: Boolean,
    onFloatingNavigationBarChange: (Boolean) -> Unit,
    floatingNavigationBarBlurEnabled: Boolean,
    onFloatingNavigationBarBlurChange: (Boolean) -> Unit
) {
    val mode = ThemeMode.fromKey(themeModeKey)
    val accent = AccentOption.fromKey(accentKey)
    ResonanceCard(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.BrightnessAuto, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                Text(
                    mode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ThemeMode.all.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option.key == mode.key,
                    onClick = { onThemeModeChange(option.key) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ThemeMode.all.size
                    ),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        activeContentColor = MaterialTheme.colorScheme.primary,
                        activeBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    label = {
                        Text(
                            option.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onAccentClick)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge(Icons.Rounded.Palette, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("Accent colour", style = MaterialTheme.typography.titleSmall)
                Text(
                    "${accent.label} · buttons, charts and highlights",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SwitchRow(
            icon = Icons.Rounded.Navigation,
            title = "Floating navigation bar",
            subtitle = "Float the navigation bar above the bottom edge.",
            checked = floatingNavigationBarEnabled,
            onCheckedChange = onFloatingNavigationBarChange
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SwitchRow(
            icon = Icons.Rounded.BlurOn,
            title = "Translucent blur",
            subtitle = "Blur and tint content behind the floating bar.",
            checked = floatingNavigationBarBlurEnabled,
            onCheckedChange = onFloatingNavigationBarBlurChange,
            enabled = floatingNavigationBarEnabled
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccentSheet(
    selected: AccentOption,
    onSelect: (AccentOption) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Text("Accent colour", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Sixteen curated accents, used across buttons, charts, highlights and your shared stats card. Applied instantly.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxWidth().height(344.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                userScrollEnabled = true
            ) {
                gridItems(AccentOption.all, key = { it.key }) { option ->
                    AccentSwatch(
                        option = option,
                        selected = option == selected,
                        onClick = { onSelect(option) }
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        }
    }
}

@Composable
private fun AccentSwatch(option: AccentOption, selected: Boolean, onClick: () -> Unit) {
    val dark = LocalResonanceDarkTheme.current
    val dot = if (dark) option.primary else option.lightPrimary
    val selectedBackground = if (dark) option.container else option.lightContainer
    val selectedText = if (dark) option.soft else option.lightSoft
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) selectedBackground
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .border(
                width = 1.dp,
                color = if (selected) dot.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(dot),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = if (dark) option.onPrimary else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = option.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) selectedText else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    ResonanceCard(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.Top
    ) {
        content()
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 6.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailing.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .padding(horizontal = 6.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

@Composable
private fun IconBadge(icon: ImageVector, tint: Color) {
    Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(tint.copy(alpha = 0.11f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun IndentedDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    )
}

@Composable
private fun ProfileDivider() {
    Box(
        Modifier
            .padding(horizontal = 10.dp)
            .width(1.dp)
            .height(30.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaAppsSheet(
    apps: List<Pair<String, String>>,
    selected: Set<String>,
    onSelectedChange: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allSelected = apps.isNotEmpty() && selected.containsAll(apps.map { it.first })
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Scrobble from apps", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Only apps that advertise audio/video playback or a media session are listed. Unselected apps are ignored.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (apps.isEmpty()) {
                Text(
                    "No media apps were found on this device yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onSelectedChange(if (allSelected) emptySet() else apps.map { it.first }.toSet())
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Select all",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Checkbox(checked = allSelected, onCheckedChange = null)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LazyColumn(Modifier.heightIn(max = 390.dp)) {
                    items(apps, key = { it.first }) { (packageName, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectedChange(
                                        if (packageName in selected) selected - packageName
                                        else selected + packageName
                                    )
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Checkbox(
                                checked = packageName in selected,
                                onCheckedChange = { checked ->
                                    onSelectedChange(
                                        if (checked) selected + packageName
                                        else selected - packageName
                                    )
                                }
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(onClick = onSave, enabled = apps.isNotEmpty()) { Text("Save") }
            }
        }
    }
}

private fun visibilityLabel(value: String): String = when (value) {
    "followers" -> "Followers"
    "friends" -> "Friends"
    "private" -> "Private"
    "public" -> "Public"
    else -> value.replaceFirstChar { it.uppercase() }
}

private fun discoverMediaApps(packageManager: PackageManager, ownPackage: String): List<Pair<String, String>> {
    val mediaPackages = linkedSetOf<String>()
    val mediaIntents = listOf(
        Intent(Intent.ACTION_VIEW).setType("audio/*"),
        Intent(Intent.ACTION_GET_CONTENT).setType("audio/*"),
        Intent(Intent.ACTION_VIEW).setType("video/*"),
        Intent(Intent.ACTION_GET_CONTENT).setType("video/*"),
        Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.APP_MUSIC")
    )
    mediaIntents.forEach { intent ->
        packageManager.queryIntentActivities(intent, 0).forEach { info ->
            info.activityInfo?.packageName?.let(mediaPackages::add)
        }
    }
    listOf(
        "android.media.browse.MediaBrowserService",
        "androidx.media3.session.MediaLibraryService",
        "androidx.media3.session.MediaSessionService"
    ).forEach { action ->
        packageManager.queryIntentServices(Intent(action), 0).forEach { info ->
            info.serviceInfo?.packageName?.let(mediaPackages::add)
        }
    }
    return mediaPackages
        .asSequence()
        .filter { it != ownPackage }
        .mapNotNull { packageName ->
            runCatching {
                packageName to packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(packageName, 0)
                ).toString()
            }.getOrNull()
        }
        .distinctBy { it.first }
        .sortedBy { it.second.lowercase() }
        .toList()
}


@Composable
private fun AppUpdateCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var latest by remember { mutableStateOf<GithubUpdateManager.Release?>(null) }
    var downloaded by remember { mutableStateOf<java.io.File?>(null) }
    var status by remember { mutableStateOf("Checking GitHub Releases…") }
    var busy by remember { mutableStateOf(false) }

    suspend fun check() {
        busy = true
        status = "Checking GitHub Releases…"
        try {
            latest = GithubUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME)
            downloaded = null
            status = if (latest == null) "You're on the latest version (${BuildConfig.VERSION_NAME})."
                else "Version ${latest!!.version} is available."
        } catch (error: Exception) {
            status = error.message?.let { "Update check failed: $it" } ?: "Update check failed."
        } finally {
            busy = false
        }
    }

    LaunchedEffect(Unit) { check() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("App updates")
        SettingsCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("GitHub Releases", style = MaterialTheme.typography.titleSmall)
                Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                latest?.notes?.takeIf { it.isNotBlank() }?.let {
                    Text(it, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    enabled = !busy,
                    onClick = {
                        val file = downloaded
                        if (file != null && file.exists()) {
                            runCatching { GithubUpdateManager.installOrRequestPermission(context, file) }
                                .onFailure { status = it.message ?: "Could not open Android installer." }
                                .onSuccess { started ->
                                    status = if (started) "Android installer opened. Confirm the update there."
                                        else "Allow installs from Resonance in Android settings, then tap Install again."
                                }
                        } else if (latest != null) {
                            scope.launch {
                                busy = true
                                status = "Downloading version ${latest!!.version}…"
                                runCatching { GithubUpdateManager.download(context, latest!!) }
                                    .onSuccess {
                                        downloaded = it
                                        status = "Download complete. Ready to install version ${latest!!.version}."
                                    }
                                    .onFailure { status = it.message ?: "Could not download the update." }
                                busy = false
                            }
                        } else {
                            scope.launch { check() }
                        }
                    }
                ) {
                    Text(
                        when {
                            busy -> "Please wait…"
                            downloaded != null -> "Install update"
                            latest != null -> "Download update"
                            else -> "Check again"
                        }
                    )
                }
                if (downloaded != null) {
                    TextButton(onClick = {
                        downloaded?.delete()
                        downloaded = null
                        status = "Downloaded update removed."
                    }) { Text("Discard download") }
                }
            }
        }
    }
}
