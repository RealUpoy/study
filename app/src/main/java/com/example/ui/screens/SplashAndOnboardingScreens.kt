package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.service.FocusProtectionHelper
import com.example.service.FocusProtectionSnapshot
import com.example.ui.components.FocusTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.HairlineRule
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.StatusBadge
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentMint
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit,
) {
    val strings = LocalAppStrings.current

    LaunchedEffect(Unit) {
        delay(750L)
        onFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize().background(ObsidianBg),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = HairlineBorder,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                    drawArc(
                        color = AccentIndigo,
                        startAngle = -90f,
                        sweepAngle = 250f,
                        useCenter = false,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = strings.appName,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = strings.appName,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = strings.tagline,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted,
            )
        }
    }
}

@Composable
fun OnboardingScreen(
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onContinue: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var step by remember { mutableIntStateOf(0) }
    val slides = listOf(
        Triple(strings.onboardingTitle1, strings.onboardingBody1, Icons.Outlined.Lock),
        Triple(strings.onboardingTitle2, strings.onboardingBody2, Icons.Outlined.Shield),
        Triple(strings.onboardingTitle3, strings.onboardingBody3, Icons.Outlined.AccessibilityNew),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 24.dp, vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LanguageTogglePill(current = currentLanguage, onSelect = onLanguageChange)
            TextButton(
                onClick = onContinue,
                modifier = Modifier.testTag("onboarding_skip_button"),
            ) {
                Text(strings.skip, color = TextMuted)
            }
        }

        Spacer(Modifier.weight(1f))

        AnimatedContent(targetState = step, label = "onboarding_slide") { idx ->
            val (title, body, icon) = slides[idx]
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(icon, contentDescription = null, tint = AccentIndigo, modifier = Modifier.size(22.dp))
                    Text(
                        text = "0${idx + 1} / 0${slides.size}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = TextMuted,
                    )
                }
                Spacer(Modifier.height(18.dp))
                HairlineRule()
                Spacer(Modifier.height(22.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Start,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(bottom = 18.dp),
        ) {
            slides.indices.forEach { i ->
                Box(
                    modifier = Modifier
                        .height(3.dp)
                        .width(if (i == step) 32.dp else 12.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (i == step) AccentIndigo else HairlineBorder)
                )
            }
        }

        PrimaryGradientButton(
            text = if (step < slides.lastIndex) strings.next else strings.getStarted,
            testTag = "onboarding_next_button",
            onClick = {
                if (step < slides.lastIndex) step++ else onContinue()
            },
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun PermissionSetupScreen(
    snapshot: FocusProtectionSnapshot,
    onRefresh: () -> Unit,
    onBack: (() -> Unit)?,
    onContinue: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var showAccessibilityConsent by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { onRefresh() },
    )

    LaunchedEffect(Unit) { onRefresh() }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        FocusTopBar(title = strings.permissionsTitle, onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Text(
                text = strings.permissionsSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            HairlineRule()

            PermissionRow(
                icon = Icons.Outlined.NotificationsActive,
                title = strings.permNotificationsTitle,
                description = strings.permNotificationsDesc,
                granted = snapshot.notificationsGranted,
                buttonTestTag = "perm_notifications_btn",
                onConfigure = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        FocusProtectionHelper.openNotificationSettings(context)
                    }
                },
            )
            HairlineRule()

            PermissionRow(
                icon = Icons.Outlined.Layers,
                title = strings.permOverlayTitle,
                description = strings.permOverlayDesc,
                granted = snapshot.overlayGranted,
                buttonTestTag = "perm_overlay_btn",
                onConfigure = { FocusProtectionHelper.openOverlaySettings(context) },
            )
            HairlineRule()

            PermissionRow(
                icon = Icons.Outlined.AccessibilityNew,
                title = strings.permAccessibilityTitle,
                description = strings.permAccessibilityDesc,
                granted = snapshot.accessibilityEnabled,
                buttonTestTag = "perm_accessibility_btn",
                onConfigure = { showAccessibilityConsent = true },
            )
            HairlineRule()

            PermissionRow(
                icon = Icons.Outlined.BatteryChargingFull,
                title = strings.permBatteryTitle,
                description = strings.permBatteryDesc,
                granted = snapshot.batteryUnrestricted,
                buttonTestTag = "perm_battery_btn",
                onConfigure = { FocusProtectionHelper.openBatterySettings(context) },
            )
            HairlineRule()
            Spacer(Modifier.height(16.dp))

            GlassCard(
                containerColor = WarningAmber.copy(alpha = 0.06f),
                borderColor = WarningAmber.copy(alpha = 0.25f),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                    Text(
                        text = strings.permVersionNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Box(modifier = Modifier.padding(20.dp)) {
            PrimaryGradientButton(
                text = strings.continueLabel,
                testTag = "permissions_continue_btn",
                onClick = onContinue,
            )
        }
    }

    if (showAccessibilityConsent) {
        AlertDialog(
            onDismissRequest = { showAccessibilityConsent = false },
            title = { Text(strings.permConsentTitle) },
            text = { Text(strings.permConsentBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showAccessibilityConsent = false
                        FocusProtectionHelper.openAccessibilitySettings(context)
                    },
                    modifier = Modifier.testTag("accessibility_consent_confirm_btn"),
                ) {
                    Text(strings.permConsentConfirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccessibilityConsent = false }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    buttonTestTag: String,
    onConfigure: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Outlined.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) AccentMint else AccentIndigo,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                StatusBadge(
                    text = if (granted) strings.permGranted else strings.permNotGranted,
                    accent = if (granted) AccentMint else WarningAmber,
                )
            }
            OutlinedButton(
                onClick = onConfigure,
                modifier = Modifier.testTag(buttonTestTag),
            ) {
                Text(strings.permOpenSettings)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
    }
}
