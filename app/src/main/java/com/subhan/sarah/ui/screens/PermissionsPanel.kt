package com.subhan.sarah.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.subhan.sarah.core.Perms
import com.subhan.sarah.ui.MainViewModel
import com.subhan.sarah.ui.RootStatus
import com.subhan.sarah.ui.components.BusyIndicator
import com.subhan.sarah.ui.components.SettingSwitch
import com.subhan.sarah.ui.theme.SarahColors

@Composable
private fun StatusChip(granted: Boolean) {
    val color = if (granted) SarahColors.Success else MaterialTheme.colorScheme.error
    Text(
        if (granted) "GRANTED" else "NOT GRANTED",
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            StatusChip(granted)
        }
        if (!granted) {
            OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(buttonLabel) }
        }
    }
}

/**
 * Live permission checklist (used in onboarding step 3 and Settings). Status refreshes every time the
 * user comes back from a system settings page.
 */
@Composable
fun PermissionsPanel(vm: MainViewModel) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) tick++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var micDenials by remember { mutableIntStateOf(0) }
    var notifDenials by remember { mutableIntStateOf(0) }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) micDenials++
        tick++
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) notifDenials++
        tick++
    }

    // Re-read every status whenever `tick` changes.
    val mic = remember(tick) { Perms.mic(ctx) }
    val notif = remember(tick) { Perms.postNotifications(ctx) }
    val listener = remember(tick) { Perms.notificationListener(ctx) }
    val overlay = remember(tick) { Perms.overlay(ctx) }
    val a11y = remember(tick) { Perms.accessibility(ctx) }
    val battery = remember(tick) { Perms.batteryExempt(ctx) }
    val write = remember(tick) { Perms.writeSettings(ctx) }

    val settings by vm.settings.collectAsState()
    val rootStatus by vm.rootStatus.collectAsState()
    val rootOn = settings?.rootMode == true

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PermissionRow(
            Icons.Filled.Mic, "Microphone", "Voice input and the wake word.", mic,
            if (micDenials > 0) "Open app settings" else "Grant microphone"
        ) {
            if (micDenials > 0) Perms.launch(ctx, Perms.appDetailsIntent(ctx))
            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        PermissionRow(
            Icons.Filled.Notifications, "Notifications", "Lets Sarah show her status notification.", notif,
            if (notifDenials > 0 || Build.VERSION.SDK_INT < 33) "Open notification settings" else "Allow notifications"
        ) {
            if (Build.VERSION.SDK_INT >= 33 && notifDenials == 0) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else Perms.launch(ctx, Perms.appNotificationSettingsIntent(ctx))
        }

        PermissionRow(
            Icons.Filled.NotificationsActive, "Notification access",
            "Reads incoming WhatsApp / chat alerts so she can announce them.", listener,
            "Open notification access"
        ) { Perms.launch(ctx, Perms.notificationListenerIntent()) }

        PermissionRow(
            Icons.Filled.Layers, "Display over other apps", "Shows the floating mini Sarah orb.", overlay,
            "Open overlay settings"
        ) { Perms.launch(ctx, Perms.overlayIntent(ctx)) }

        PermissionRow(
            Icons.Filled.TouchApp, "Accessibility service",
            "Screen reading, Home / Back, scrolling, tapping, opening apps, YouTube play.", a11y,
            "Open accessibility settings"
        ) { Perms.launch(ctx, Perms.accessibilityIntent()) }

        PermissionRow(
            Icons.Filled.BatteryChargingFull, "Battery optimisation exemption",
            "Keeps Sarah alive for 24/7 background monitoring.", battery,
            "Allow in background"
        ) { Perms.launch(ctx, Perms.batteryIntent(ctx), Perms.batteryListIntent()) }

        PermissionRow(
            Icons.Filled.BrightnessMedium, "Modify system settings (optional)",
            "Needed to change screen brightness by voice.", write,
            "Open system settings access"
        ) { Perms.launch(ctx, Perms.writeSettingsIntent(ctx)) }

        // ---- Optional root ------------------------------------------------------------------
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingSwitch(
                title = "Root mode (optional)",
                subtitle = "Silent shell input, key events, screen wake/lock and deeper automation. Accessibility automation keeps working when this is off.",
                checked = rootOn,
                onCheckedChange = { vm.setRootMode(it) }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (rootStatus) {
                    RootStatus.Checking -> {
                        BusyIndicator()
                        Spacer(Modifier.width(8.dp))
                        Text("Waiting for root grant...", style = MaterialTheme.typography.bodySmall)
                    }
                    RootStatus.Available -> Text("Root access granted (su works).", color = SarahColors.Success, style = MaterialTheme.typography.bodySmall)
                    RootStatus.Unavailable -> Text("Root not available on this device (no su, or access denied).", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    RootStatus.Unknown -> Text(
                        if (com.subhan.sarah.core.RootHelper.hasSuBinary()) "A su binary was found - toggle Root mode to request access." else "No su binary detected - this device looks unrooted.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (rootStatus != RootStatus.Checking) {
                Button(onClick = { vm.checkRoot() }) { Text("Check root now") }
            }
        }
    }
}
