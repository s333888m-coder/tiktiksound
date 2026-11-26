package com.futuristicsound.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.futuristicsound.app.model.*
import com.futuristicsound.app.service.EventCatcherOverlay
import com.futuristicsound.app.service.FuturisticAccessibilityService
import com.futuristicsound.app.service.FuturisticNotificationService
import com.futuristicsound.app.service.SystemMonitorService
import com.futuristicsound.app.ui.SystemStatusHelper
import com.futuristicsound.app.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            SystemMonitorService.start(this)
        } catch (_: Exception) {}

        setContent {
            FuturisticTheme {
                FuturisticSoundStudioApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FuturisticSoundStudioApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val app = FuturisticApp.instance
    val repo = app.repository
    val engine = app.soundEngine

    var selectedTab by remember { mutableIntStateOf(0) }
    var pickingForEventId by remember { mutableStateOf<String?>(null) }
    var pickingForRuleId by remember { mutableStateOf<String?>(null) }

    // Live-refreshed permissions state whenever user returns from HyperOS Settings!
    var accessEnabled by remember { mutableStateOf(SystemStatusHelper.isAccessibilityEnabled(context)) }
    var notifEnabled by remember { mutableStateOf(SystemStatusHelper.isNotificationAccessEnabled(context)) }
    var overlayEnabled by remember { mutableStateOf(SystemStatusHelper.isOverlayPermissionGranted(context)) }
    var batteryIgnored by remember { mutableStateOf(SystemStatusHelper.isIgnoringBatteryOptimizations(context)) }

    val serviceAccessRunning by FuturisticAccessibilityService.isRunning.collectAsState()
    val serviceNotifRunning by FuturisticNotificationService.isConnected.collectAsState()
    val lastPlayed by repo.lastPlayedLabel.collectAsState()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessEnabled = SystemStatusHelper.isAccessibilityEnabled(context)
                notifEnabled = SystemStatusHelper.isNotificationAccessEnabled(context)
                overlayEnabled = SystemStatusHelper.isOverlayPermissionGranted(context)
                batteryIgnored = SystemStatusHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val evId = pickingForEventId
            val rlId = pickingForRuleId
            if (evId != null) {
                val imported = repo.importCustomAudio(uri, "event_$evId")
                val eventType = SoundEventType.entries.firstOrNull { it.id == evId }
                if (imported != null && eventType != null) {
                    val cur = repo.getConfig(eventType)
                    repo.updateConfig(cur.copy(customFilePath = imported.first, customFileName = imported.second))
                    engine.playEvent(eventType, forcePreview = true)
                    Toast.makeText(context, "Custom sound set: ${imported.second}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Could not load audio file", Toast.LENGTH_SHORT).show()
                }
            } else if (rlId != null) {
                val imported = repo.importCustomAudio(uri, "rule_$rlId")
                val rule = repo.customRules.value.firstOrNull { it.id == rlId }
                if (imported != null && rule != null) {
                    val updated = rule.copy(
                        targetEventId = null,
                        customFilePath = imported.first,
                        customFileName = imported.second
                    )
                    repo.updateCustomRule(updated)
                    engine.playCustomRule(updated, forcePreview = true)
                    Toast.makeText(context, "Rule audio set: ${imported.second}", Toast.LENGTH_SHORT).show()
                }
            }
        }
        pickingForEventId = null
        pickingForRuleId = null
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        try {
            SystemMonitorService.start(context)
        } catch (_: Exception) {}
        Toast.makeText(context, "Permissions updated!", Toast.LENGTH_SHORT).show()
    }

    fun toggleFloatingCatcher(enable: Boolean) {
        repo.setDebugCatcherEnabled(enable)
        if (enable) {
            if (serviceAccessRunning) {
                EventCatcherOverlay.show(context, preferAccessibilityLayer = true)
            } else if (SystemStatusHelper.isOverlayPermissionGranted(context)) {
                EventCatcherOverlay.show(context, preferAccessibilityLayer = false)
                Toast.makeText(context, "Popup ON! Also enable Accessibility for live HyperOS events.", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Enable Accessibility OR Overlay permission to float popup!", Toast.LENGTH_LONG).show()
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        } else {
            EventCatcherOverlay.hide()
        }
    }

    Scaffold(
        containerColor = CyberBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CyberSurface),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(CyberCyan, CyberPurple))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.GraphicEq, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "FUTURISTIC SOUND v2",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = CyberCyan,
                                letterSpacing = 1.sp
                            )
                            Text(
                                lastPlayed,
                                fontSize = 10.sp,
                                color = CyberTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = CyberSurface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dashboard, null) },
                    label = { Text("Home", fontSize = 10.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Tune, null) },
                    label = { Text("Sounds", fontSize = 10.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.BugReport, null) },
                    label = { Text("Catcher", fontSize = 10.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.TouchApp, null) },
                    label = { Text("Test Lab", fontSize = 10.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("HyperOS", fontSize = 10.sp) }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (selectedTab) {
                0 -> DashboardTab(
                    accessActive = accessEnabled || serviceAccessRunning,
                    notifActive = notifEnabled || serviceNotifRunning,
                    onToggleCatcher = ::toggleFloatingCatcher,
                    onOpenCatcherTab = { selectedTab = 2 },
                    onOpenSoundsTab = { selectedTab = 1 },
                    onRequestRuntimePerms = {
                        val perms = mutableListOf(Manifest.permission.READ_PHONE_STATE)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            perms.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                        permLauncher.launch(perms.toTypedArray())
                    }
                )
                1 -> SoundMixerTab(
                    onPickCustomAudio = { eventId ->
                        pickingForEventId = eventId
                        pickingForRuleId = null
                        audioPicker.launch(arrayOf("audio/*"))
                    }
                )
                2 -> EventCatcherTab(
                    accessActive = accessEnabled || serviceAccessRunning,
                    onToggleCatcher = ::toggleFloatingCatcher,
                    onPickCustomAudioForRule = { ruleId ->
                        pickingForRuleId = ruleId
                        pickingForEventId = null
                        audioPicker.launch(arrayOf("audio/*"))
                    }
                )
                3 -> LiveTestLabTab()
                4 -> HyperOsSetupTab(
                    accessActive = accessEnabled || serviceAccessRunning,
                    notifActive = notifEnabled || serviceNotifRunning,
                    overlayGranted = overlayEnabled,
                    batteryIgnored = batteryIgnored
                )
            }
        }
    }
}

@Composable
fun DashboardTab(
    accessActive: Boolean,
    notifActive: Boolean,
    onToggleCatcher: (Boolean) -> Unit,
    onOpenCatcherTab: () -> Unit,
    onOpenSoundsTab: () -> Unit,
    onRequestRuntimePerms: () -> Unit
) {
    val context = LocalContext.current
    val repo = FuturisticApp.instance.repository
    val engine = FuturisticApp.instance.soundEngine

    val masterEnabled by repo.masterEnabled.collectAsState()
    val masterVolume by repo.masterVolume.collectAsState()
    val useMediaChannel by repo.useMediaChannel.collectAsState()
    val debugCatcher by repo.debugCatcherEnabled.collectAsState()
    val edgeHelper by repo.edgeGestureHelper.collectAsState()
    val rules by repo.customRules.collectAsState()
    val capturedCount by repo.capturedEvents.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Master Neon Engine Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCard),
                border = BorderStroke(1.5.dp, if (masterEnabled) CyberCyan else Color.DarkGray),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                if (masterEnabled) "HYPEROS ENGINE ONLINE" else "ENGINE PAUSED",
                                color = if (masterEnabled) CyberCyan else CyberPink,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            )
                            Text("Redmi Note 13 5G • Android 15 Audio Core", color = CyberTextMuted, fontSize = 11.sp)
                        }
                        Switch(checked = masterEnabled, onCheckedChange = { repo.setMasterEnabled(it) })
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VolumeUp, null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Master Volume: ${(masterVolume * 100).toInt()}%", fontSize = 12.sp, color = Color.White)
                    }
                    Slider(
                        value = masterVolume,
                        onValueChange = { repo.setMasterVolume(it) },
                        colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Use Media Volume Channel (Loud & Clear)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("Fixes low/silent sound on HyperOS touch mute", fontSize = 10.sp, color = CyberTextMuted)
                        }
                        Switch(checked = useMediaChannel, onCheckedChange = { repo.setUseMediaChannel(it) })
                    }
                }
            }
        }

        // Service Status Cards
        item {
            Text("LIVE ENGINE PERMISSIONS", color = CyberTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatusCard(
                    modifier = Modifier.weight(1f),
                    title = "Gestures & UI",
                    active = accessActive,
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                )
                StatusCard(
                    modifier = Modifier.weight(1f),
                    title = "Gmail / SMS / Chat",
                    active = notifActive,
                    onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onRequestRuntimePerms,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, CyberPurple)
            ) {
                Icon(Icons.Default.Security, null, tint = CyberPurple, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Grant Call, Bluetooth & Notification Permissions", color = Color.White, fontSize = 12.sp)
            }
        }

        // Featured Live Event Catcher Card (No Developer Mode Needed!)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardAlt),
                border = BorderStroke(1.dp, CyberPurple),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("⚡ LIVE EVENT CATCHER POPUP", fontWeight = FontWeight.ExtraBold, color = CyberCyan, fontSize = 14.sp)
                            Text("Floating inspector (No Developer Mode needed!) — Catch Swipe Back or any missed gesture and bind sound in 1 tap.", fontSize = 11.sp, color = CyberTextMuted)
                        }
                        Switch(checked = debugCatcher, onCheckedChange = { onToggleCatcher(it) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenCatcherTab,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan)
                        ) {
                            Text("Open Catcher (${capturedCount.size})", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenSoundsTab,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, CyberCyan)
                        ) {
                            Text("25 Sound Mixer", color = CyberCyan, fontSize = 11.sp)
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("HyperOS Edge Swipe-Back Assist", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                            Text("Custom Catcher Rules Active: ${rules.size}", fontSize = 11.sp, color = CyberGreen)
                        }
                        Switch(checked = edgeHelper, onCheckedChange = { repo.setEdgeGestureHelper(it) })
                    }
                }
            }
        }

        // Instant Quick Sound Test Pad
        item {
            Text("QUICK SCI-FI SOUND PAD (TAP TO TEST)", color = CyberTextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val quickEvents = listOf(
                SoundEventType.SWIPE_BACK,
                SoundEventType.SWIPE_RECENTS,
                SoundEventType.NOTIF_PANEL,
                SoundEventType.CONTROL_CENTER,
                SoundEventType.KEYBOARD_TAP,
                SoundEventType.DIALER_TAP,
                SoundEventType.NOTIF_GMAIL,
                SoundEventType.INCOMING_CALL,
                SoundEventType.CHARGER_PLUG
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(quickEvents) { ev ->
                    ElevatedCard(
                        onClick = { engine.playEvent(ev, forcePreview = true) },
                        colors = CardDefaults.elevatedCardColors(containerColor = CyberCard),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.PlayCircle, null, tint = CyberCyan)
                            Spacer(Modifier.height(4.dp))
                            Text(ev.title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(ev.triggerWhere, fontSize = 9.sp, color = CyberTextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatusCard(modifier: Modifier, title: String, active: Boolean, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = CyberCard),
        border = BorderStroke(1.dp, if (active) CyberGreen else CyberPink),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(
                if (active) "● ACTIVE" else "● TAP TO ENABLE",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (active) CyberGreen else CyberPink
            )
        }
    }
}

@Composable
fun SoundMixerTab(onPickCustomAudio: (String) -> Unit) {
    val repo = FuturisticApp.instance.repository
    val engine = FuturisticApp.instance.soundEngine
    val configs by repo.configs.collectAsState()

    var selectedCat by remember { mutableStateOf<EventCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var presetDialogForEvent by remember { mutableStateOf<SoundEventType?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search sound (Back, Control Center, Gmail, Dialer...)", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = CyberCyan) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(14.dp)
        )

        // Category Filter Chips
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedCat == null,
                    onClick = { selectedCat = null },
                    label = { Text("All (25)", fontSize = 11.sp) }
                )
            }
            items(EventCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCat == cat,
                    onClick = { selectedCat = cat },
                    label = { Text(cat.title, fontSize = 11.sp) }
                )
            }
        }

        val events = remember(selectedCat, searchQuery) {
            SoundEventType.entries.filter { ev ->
                (selectedCat == null || ev.category == selectedCat) &&
                    (searchQuery.isBlank() ||
                        ev.title.contains(searchQuery, ignoreCase = true) ||
                        ev.triggerWhere.contains(searchQuery, ignoreCase = true) ||
                        ev.subtitle.contains(searchQuery, ignoreCase = true))
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
        ) {
            items(events, key = { it.id }) { ev ->
                val cfg = configs[ev.id] ?: repo.getConfig(ev)
                val presetName = SoundPreset.entries.firstOrNull { it.id == cfg.presetId }?.label ?: "Synth"

                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberCard),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (cfg.enabled) CyberCyan.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.06f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // Header + Trigger Badge + Test + Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                                Spacer(Modifier.height(2.dp))
                                Surface(
                                    color = CyberCyan.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        "Trigger: ${ev.triggerWhere}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CyberCyan,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(ev.subtitle, fontSize = 11.sp, color = CyberTextMuted)
                            }
                            IconButton(onClick = { engine.playEvent(ev, forcePreview = true) }) {
                                Icon(Icons.Default.PlayCircle, "Test Sound", tint = CyberCyan, modifier = Modifier.size(30.dp))
                            }
                            Switch(
                                checked = cfg.enabled,
                                onCheckedChange = { repo.updateConfig(cfg.copy(enabled = it)) }
                            )
                        }

                        // Volume Slider
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Vol", fontSize = 11.sp, color = CyberTextMuted, modifier = Modifier.width(34.dp))
                            Slider(
                                value = cfg.volume,
                                onValueChange = { repo.updateConfig(cfg.copy(volume = it)) },
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(thumbColor = CyberCyan, activeTrackColor = CyberCyan)
                            )
                            Text("${(cfg.volume * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                        }

                        // Pitch Slider
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Pitch", fontSize = 11.sp, color = CyberTextMuted, modifier = Modifier.width(34.dp))
                            Slider(
                                value = cfg.pitch,
                                valueRange = 0.6f..1.6f,
                                onValueChange = { repo.updateConfig(cfg.copy(pitch = it)) },
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(thumbColor = CyberPurple, activeTrackColor = CyberPurple)
                            )
                            Text("${String.format(Locale.US, "%.1f", cfg.pitch)}x", fontSize = 11.sp, color = CyberPurple)
                        }

                        // Choose Synth Preset OR Pick Custom MP3/WAV
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { presetDialogForEvent = ev },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("Preset: $presetName", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = { onPickCustomAudio(ev.id) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = CyberPurple),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(14.dp), tint = Color.White)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    cfg.customFileName ?: "Custom Audio",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Color.White
                                )
                            }
                        }

                        if (!cfg.customFilePath.isNullOrBlank()) {
                            TextButton(
                                onClick = { repo.updateConfig(cfg.copy(customFilePath = null, customFileName = null)) },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("✕ Remove Custom File (Use Built-in Synth)", fontSize = 11.sp, color = CyberPink)
                            }
                        }
                    }
                }
            }
        }
    }

    presetDialogForEvent?.let { targetEvent ->
        val curCfg = repo.getConfig(targetEvent)
        AlertDialog(
            onDismissRequest = { presetDialogForEvent = null },
            containerColor = CyberSurface,
            title = { Text("Select Sound for ${targetEvent.title}", color = CyberCyan, fontSize = 16.sp) },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(SoundPreset.entries) { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    repo.updateConfig(curCfg.copy(presetId = preset.id, customFilePath = null, customFileName = null))
                                    engine.playPreset(preset.id, curCfg.volume, curCfg.pitch)
                                    presetDialogForEvent = null
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(preset.label, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                Text(preset.tagline, fontSize = 11.sp, color = CyberTextMuted)
                            }
                            IconButton(onClick = { engine.playPreset(preset.id, 0.95f) }) {
                                Icon(Icons.Default.PlayArrow, null, tint = CyberCyan)
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { presetDialogForEvent = null }) { Text("Close") }
            }
        )
    }
}

@Composable
fun EventCatcherTab(
    accessActive: Boolean,
    onToggleCatcher: (Boolean) -> Unit,
    onPickCustomAudioForRule: (String) -> Unit
) {
    val context = LocalContext.current
    val repo = FuturisticApp.instance.repository
    val engine = FuturisticApp.instance.soundEngine
    val debugOn by repo.debugCatcherEnabled.collectAsState()
    val events by repo.capturedEvents.collectAsState()
    val rules by repo.customRules.collectAsState()

    var filterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Unmatched, 2=SystemUI
    var eventToBind by remember { mutableStateOf<CapturedSystemEvent?>(null) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val filteredEvents = remember(events, filterMode) {
        when (filterMode) {
            1 -> events.filter { it.matchedAction == null }
            2 -> events.filter { it.packageName.contains("systemui", true) || it.packageName.contains("miui.home", true) }
            else -> events
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardAlt),
                border = BorderStroke(1.5.dp, CyberCyan),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("⚡ FLOATING LIVE EVENT CATCHER", fontWeight = FontWeight.ExtraBold, color = CyberCyan, fontSize = 15.sp)
                            Text(
                                "Works WITHOUT Developer Mode! Turn ON, then go swipe back or open Control Center — it catches the exact HyperOS event so you can assign ANY sound.",
                                fontSize = 11.sp,
                                color = CyberTextMuted
                            )
                        }
                        Switch(checked = debugOn, onCheckedChange = { onToggleCatcher(it) })
                    }

                    if (!accessActive) {
                        Button(
                            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberPink),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Enable Accessibility Service to Catch Live Events", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Custom Bound Rules Section
        if (rules.isNotEmpty()) {
            item {
                Text("YOUR CUSTOM CAUGHT RULES (${rules.size})", color = CyberGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            items(rules, key = { it.id }) { rule ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberCard),
                    border = BorderStroke(1.dp, CyberGreen.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(rule.label, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                                Text(
                                    "Pkg: ${rule.packageName} • Cls: ${rule.classNameContains.ifBlank { "*" }}",
                                    fontSize = 10.sp,
                                    color = CyberTextMuted
                                )
                                if (!rule.customFileName.isNullOrBlank()) {
                                    Text("Custom File: ${rule.customFileName}", fontSize = 10.sp, color = CyberPurple)
                                }
                            }
                            IconButton(onClick = { engine.playCustomRule(rule, forcePreview = true) }) {
                                Icon(Icons.Default.PlayCircle, null, tint = CyberCyan)
                            }
                            IconButton(onClick = { repo.deleteCustomRule(rule.id) }) {
                                Icon(Icons.Default.Delete, null, tint = CyberPink)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onPickCustomAudioForRule(rule.id) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text("Set Custom MP3", fontSize = 10.sp)
                            }
                            Spacer(Modifier.weight(1f))
                            Text("Active", fontSize = 10.sp, color = CyberTextMuted)
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { repo.updateCustomRule(rule.copy(enabled = it)) }
                            )
                        }
                    }
                }
            }
        }

        // Captured Event Stream Header + Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("LIVE CAUGHT EVENT LOG (${filteredEvents.size})", color = CyberCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = { repo.clearCapturedEvents() }) { Text("Clear Log", color = CyberPink, fontSize = 11.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filterMode == 0, onClick = { filterMode = 0 }, label = { Text("All", fontSize = 11.sp) })
                FilterChip(selected = filterMode == 1, onClick = { filterMode = 1 }, label = { Text("Unmatched", fontSize = 11.sp) })
                FilterChip(selected = filterMode == 2, onClick = { filterMode = 2 }, label = { Text("SystemUI / Gestures", fontSize = 11.sp) })
            }
        }

        if (filteredEvents.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = CyberCard), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("No events logged yet", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "1. Make sure Accessibility Service is ON (HyperOS tab).\n" +
                            "2. Perform any swipe back, open Control Center, or tap inside Settings.\n" +
                            "3. Every captured Android 15 event will appear right here with a '+ Bind Sound' button!",
                            fontSize = 11.sp,
                            color = CyberTextMuted
                        )
                    }
                }
            }
        } else {
            items(filteredEvents, key = { it.id }) { ev ->
                val isMatched = ev.matchedAction != null
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberCard),
                    border = BorderStroke(1.dp, if (isMatched) CyberGreen.copy(alpha = 0.35f) else CyberAmber.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${timeFmt.format(Date(ev.timestamp))} • ${ev.eventTypeName}",
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isMatched) CyberGreen else CyberAmber,
                                fontSize = 11.sp
                            )
                            Text(
                                if (isMatched) "✓ Played: ${ev.matchedAction}" else "⚡ UNMATCHED — Tap + Bind",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text("Pkg: ${ev.packageName}", fontSize = 10.sp, color = CyberCyan)
                            Text("Cls: ${ev.className.substringAfterLast('.')}", fontSize = 10.sp, color = CyberTextMuted)
                            if (ev.windowTitle.isNotBlank()) {
                                Text("Window: ${ev.windowTitle}", fontSize = 10.sp, color = CyberPurple)
                            }
                            if (ev.contentDesc.isNotBlank() || ev.text.isNotBlank()) {
                                Text("Info: ${(ev.contentDesc.ifBlank { ev.text }).take(45)}", fontSize = 10.sp, color = CyberTextMuted)
                            }
                        }
                        Button(
                            onClick = { eventToBind = ev },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("+ Bind", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }

    // Bind Caught Event Dialog
    eventToBind?.let { ev ->
        val shortCls = ev.className.substringAfterLast('.')
        AlertDialog(
            onDismissRequest = { eventToBind = null },
            containerColor = CyberSurface,
            title = {
                Column {
                    Text("Assign Sound to Caught Event", color = CyberCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("${ev.packageName} / $shortCls", color = CyberTextMuted, fontSize = 11.sp)
                }
            },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    item {
                        Text("MAP TO EXISTING ACTION:", color = CyberPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                    }
                    items(SoundEventType.entries) { action ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    repo.addCustomRule(
                                        CustomEventRule(
                                            id = UUID.randomUUID().toString(),
                                            label = "${action.title} ($shortCls)",
                                            packageName = ev.packageName,
                                            classNameContains = shortCls,
                                            windowTitleContains = ev.windowTitle.take(24),
                                            eventTypeMask = ev.eventType,
                                            textOrDescContains = ev.contentDesc.take(24),
                                            targetEventId = action.id,
                                            presetId = action.defaultPreset.id
                                        )
                                    )
                                    engine.playEvent(action, forcePreview = true)
                                    Toast.makeText(context, "Bound to ${action.title}!", Toast.LENGTH_SHORT).show()
                                    eventToBind = null
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(action.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(action.triggerWhere, color = CyberTextMuted, fontSize = 10.sp)
                            }
                            Icon(Icons.Default.Add, null, tint = CyberCyan)
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { eventToBind = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun LiveTestLabTab() {
    val engine = FuturisticApp.instance.soundEngine
    var dialedText by remember { mutableStateOf("") }
    var typedText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Text("IN-APP LIVE TEST SANDBOX", fontWeight = FontWeight.ExtraBold, color = CyberCyan, fontSize = 15.sp)
            Text(
                "Test every Futuristic Sound immediately right here on your Redmi Note 13 5G!",
                fontSize = 11.sp,
                color = CyberTextMuted
            )
        }

        // Mini Sci-Fi Dialer Pad
        item {
            Card(colors = CardDefaults.cardColors(containerColor = CyberCard), shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("DIALER PAD TEST", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                    Text(
                        dialedText.ifBlank { "Tap digits below..." },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("*", "0", "#"))
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                            row.forEach { key ->
                                Button(
                                    onClick = {
                                        dialedText = (dialedText + key).takeLast(14)
                                        engine.playEvent(SoundEventType.DIALER_TAP, forcePreview = true)
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = CyberCardAlt),
                                    modifier = Modifier.size(58.dp),
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(key, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { engine.playEvent(SoundEventType.CALL_CONNECTED, forcePreview = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberGreen)
                        ) { Text("Call Connect", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        Button(
                            onClick = {
                                dialedText = ""
                                engine.playEvent(SoundEventType.CALL_ENDED, forcePreview = true)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberPink)
                        ) { Text("Call End", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // Live Keyboard Typing Box
        item {
            Card(colors = CardDefaults.cardColors(containerColor = CyberCard), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("KEYBOARD TYPING TEST", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyberPurple)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = typedText,
                        onValueChange = {
                            typedText = it
                            engine.playEvent(SoundEventType.KEYBOARD_TAP, forcePreview = true)
                        },
                        placeholder = { Text("Type here to hear futuristic laser keys...") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Simulate System, Calls & Notification Events
        item {
            Card(colors = CardDefaults.cardColors(containerColor = CyberCard), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SIMULATE HYPEROS GESTURES, CALLS & HARDWARE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                    val simPairs = listOf(
                        SoundEventType.SWIPE_BACK to SoundEventType.SWIPE_RECENTS,
                        SoundEventType.NOTIF_PANEL to SoundEventType.CONTROL_CENTER,
                        SoundEventType.NOTIF_GMAIL to SoundEventType.NOTIF_MESSAGES,
                        SoundEventType.NOTIF_CHAT to SoundEventType.INCOMING_CALL,
                        SoundEventType.SCREEN_UNLOCK to SoundEventType.SCREEN_LOCK,
                        SoundEventType.CHARGER_PLUG to SoundEventType.CHARGER_UNPLUG,
                        SoundEventType.VOLUME_KEY to SoundEventType.BLUETOOTH_CONNECT
                    )
                    simPairs.forEach { (left, right) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { engine.playEvent(left, forcePreview = true) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text(left.title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { engine.playEvent(right, forcePreview = true) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text(right.title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HyperOsSetupTab(
    accessActive: Boolean,
    notifActive: Boolean,
    overlayGranted: Boolean,
    batteryIgnored: Boolean
) {
    val context = LocalContext.current
    val repo = FuturisticApp.instance.repository
    val respectSilent by repo.respectSilentMode.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Text("REDMI NOTE 13 5G (HYPEROS 3.0.3.0 / ANDROID 15)", fontWeight = FontWeight.ExtraBold, color = CyberCyan, fontSize = 14.sp)
            Text(
                "Complete these 5 one-time settings so HyperOS never blocks gestures or the Live Event Catcher (Zero Developer Mode needed!):",
                color = CyberTextMuted,
                fontSize = 11.sp
            )
        }

        item {
            SetupStepCard(
                step = "1. Allow Restricted Settings (Android 15)",
                desc = "If Accessibility is greyed out: Open App Info → tap top-right 3 dots (⋮) → Allow restricted settings.",
                done = accessActive,
                btnLabel = "Open App Info"
            ) { SystemStatusHelper.openAppInfo(context) }
        }

        item {
            SetupStepCard(
                step = "2. Enable Accessibility Service",
                desc = "Downloaded Apps → Futuristic Sound Engine → Turn ON. Powers Swipe Back, Control Center, Notification Panel, Keyboard, Dialer & Event Catcher.",
                done = accessActive,
                btnLabel = if (accessActive) "Active (Manage)" else "Enable Accessibility"
            ) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }

        item {
            SetupStepCard(
                step = "3. Enable Notification Access",
                desc = "Required for distinct Gmail, Messages, WhatsApp, and App notification sounds.",
                done = notifActive,
                btnLabel = if (notifActive) "Active (Manage)" else "Enable Notifications"
            ) { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }

        item {
            SetupStepCard(
                step = "4. Floating Popup Fallback (Optional)",
                desc = "Allows Live Event Catcher Popup to float smoothly even over locked HyperOS screens.",
                done = overlayGranted,
                btnLabel = if (overlayGranted) "Granted" else "Allow Overlay"
            ) {
                val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                context.startActivity(i)
            }
        }

        item {
            SetupStepCard(
                step = "5. HyperOS Autostart & Battery No Restrictions",
                desc = "Prevents HyperOS from killing Futuristic Sound in background.",
                done = batteryIgnored,
                btnLabel = "Open HyperOS Autostart"
            ) { SystemStatusHelper.openHyperOsAutostart(context) }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = CyberCard), shape = RoundedCornerShape(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Mute in Phone Silent Mode", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                        Text("Auto-silences futuristic effects when ringer is silent", fontSize = 11.sp, color = CyberTextMuted)
                    }
                    Switch(checked = respectSilent, onCheckedChange = { repo.setRespectSilentMode(it) })
                }
            }
        }
    }
}

@Composable
fun SetupStepCard(step: String, desc: String, done: Boolean, btnLabel: String, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberCard),
        border = BorderStroke(1.dp, if (done) CyberGreen.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (done) Icons.Default.CheckCircle else Icons.Default.Warning,
                    null,
                    tint = if (done) CyberGreen else CyberAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(step, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(desc, fontSize = 11.sp, color = CyberTextMuted)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(containerColor = if (done) CyberCardAlt else CyberCyan)
            ) {
                Text(
                    btnLabel,
                    color = if (done) CyberGreen else Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
    }
}
