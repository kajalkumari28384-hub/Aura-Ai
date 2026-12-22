package com.aura.ai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusWeak
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.gesture.GestureCameraController
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.GestureViewModel

@Composable
fun GestureScreen(
    onBack: () -> Unit,
    vm: GestureViewModel = viewModel(factory = GestureViewModel.factory()),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraGranted by vm.cameraGranted.collectAsState()
    val a11y by vm.a11yConnected.collectAsState()
    val cursorX by vm.cursorX.collectAsState()
    val cursorY by vm.cursorY.collectAsState()
    val handPresent by vm.handPresent.collectAsState()
    val status by vm.status.collectAsState()
    val engineInfo by vm.engineInfo.collectAsState()
    val sensitivity by vm.sensitivity.collectAsState()
    val dwell by vm.dwellMs.collectAsState()
    val engineChoice by vm.engineChoice.collectAsState()
    val tapCount by vm.tapCount.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        vm.refreshPermissions()
    }

    // Camera pipeline lives exactly as long as this screen.
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = androidx.camera.view.PreviewView.ImplementationMode.COMPATIBLE
            scaleType = androidx.camera.view.PreviewView.ScaleType.FILL_CENTER
        }
    }
    val controller = remember {
        GestureCameraController(
            context = context,
            previewView = previewView,
            lifecycleOwner = lifecycleOwner,
            engineProvider = { vm.engineFor() },
            mirror = true,
            onEvents = { events -> vm.onEvents(events) },
        )
    }

    LaunchedEffect(cameraGranted) {
        if (cameraGranted) controller.start() else controller.stop()
    }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "Gesture Control",
                onBack = onBack,
                actions = {
                    StatusPill(
                        if (cameraGranted) "● CAM" else "○ CAM",
                        if (cameraGranted) AuraColors.Success else AuraColors.Warning,
                    )
                    Spacer(Modifier.width(6.dp))
                    StatusPill(
                        if (a11y) "● TAP" else "○ TAP",
                        if (a11y) AuraColors.Success else AuraColors.Warning,
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(AuraColors.Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(10.dp))

            if (!cameraGranted) {
                GlassCard(accent = AuraColors.Warning) {
                    SectionTitle("Camera permission chahiye")
                    Text(
                        "Hand tracking ke liye camera. Normal touch kabhi disable nahi hota — " +
                            "ye overlay sirf cursor draw karta hai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AuraColors.TextSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    AuraButton(
                        text = "Camera permission do",
                        onClick = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            // Preview + cursor overlay (cursor layer is NOT touchable)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(20.dp)),
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize(),
                )
                // Dark scrim so the cursor is visible
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x33000000)),
                )
                // Air cursor + crosshair
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = cursorX * size.width
                    val cy = cursorY * size.height
                    val color = if (handPresent) AuraColors.Cyan else AuraColors.TextMuted.copy(alpha = 0.5f)
                    drawCircle(
                        color = color.copy(alpha = 0.25f),
                        radius = 34.dp.toPx(),
                        center = Offset(cx, cy),
                    )
                    drawCircle(color = color, radius = 14.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, cy))
                    // crosshair lines
                    drawLine(color.copy(alpha = 0.5f), Offset(cx - 46.dp.toPx(), cy), Offset(cx - 20.dp.toPx(), cy), 2.dp.toPx())
                    drawLine(color.copy(alpha = 0.5f), Offset(cx + 20.dp.toPx(), cy), Offset(cx + 46.dp.toPx(), cy), 2.dp.toPx())
                    drawLine(color.copy(alpha = 0.5f), Offset(cx, cy - 46.dp.toPx()), Offset(cx, cy - 20.dp.toPx()), 2.dp.toPx())
                    drawLine(color.copy(alpha = 0.5f), Offset(cx, cy + 20.dp.toPx()), Offset(cx, cy + 46.dp.toPx()), 2.dp.toPx())
                }
                // Status overlay (does not consume touches outside)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        status,
                        color = AuraColors.TextPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xAA0C1222))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        engineInfo,
                        color = AuraColors.Cyan,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xAA0C1222))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Engine choice
            SectionTitle("ENGINE")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EngineChip("Auto", engineChoice == "auto") { vm.setEngineChoice("auto") }
                EngineChip("Motion", engineChoice == "motion") { vm.setEngineChoice("motion") }
                EngineChip("MediaPipe", engineChoice == "mediapipe") { vm.setEngineChoice("mediapipe") }
            }

            Spacer(Modifier.height(12.dp))

            GlassCard(accent = AuraColors.Cyan) {
                SectionTitle("CALIBRATION & SENSITIVITY")
                Text(
                    "Sensitivity: ${"%.2f".format(sensitivity)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = AuraColors.TextPrimary,
                )
                Slider(
                    value = sensitivity,
                    onValueChange = { vm.setSensitivity(it) },
                    colors = SliderDefaults.colors(
                        thumbColor = AuraColors.Cyan,
                        activeTrackColor = AuraColors.Cyan,
                        inactiveTrackColor = AuraColors.SurfaceHigh,
                    ),
                )
                Text(
                    "Dwell-to-tap: ${dwell}ms",
                    style = MaterialTheme.typography.labelLarge,
                    color = AuraColors.TextPrimary,
                )
                Slider(
                    value = dwell.toFloat(),
                    onValueChange = { vm.setDwell(it.toInt()) },
                    valueRange = 300f..2500f,
                    colors = SliderDefaults.colors(
                        thumbColor = AuraColors.Purple,
                        activeTrackColor = AuraColors.Purple,
                        inactiveTrackColor = AuraColors.SurfaceHigh,
                    ),
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AuraButton(text = "Calibrate (still)", onClick = { vm.calibrate() }, accent = AuraColors.Purple)
                    AuraButton(text = "Reset cursor", onClick = { vm.resetCursor() })
                }
            }

            Spacer(Modifier.height(12.dp))

            GlassCard(accent = AuraColors.Purple) {
                SectionTitle("HOW IT WORKS")
                Text(
                    "• Camera preview ke upar sirf cursor draw hota hai — normal touch " +
                        "kabhi block nahi hota.\n" +
                        "• Hand ya motion centroid → air cursor (EMA smoothed).\n" +
                        "• Cursor ko ${dwell}ms rokne par ya pinch-close par real tap " +
                        "dispatch hota hai (Accessibility gesture).\n" +
                        "• Swipe gestures → real scroll.\n" +
                        "• MediaPipe model build me bundle nahi hua to built-in motion " +
                        "engine apne aap chalta hai (honest fallback).",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextSecondary,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusPill("taps dispatched: $tapCount", AuraColors.Success)
                    StatusPill(
                        if (a11y) "tap engine: ON" else "tap engine: OFF",
                        if (a11y) AuraColors.Success else AuraColors.Warning,
                    )
                }
                if (!a11y) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tap bhejne ke liye Accessibility service chahiye.",
                        color = AuraColors.Warning,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EngineChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) AuraColors.Background else AuraColors.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) AuraColors.Cyan else AuraColors.Surface)
            .border(1.dp, if (selected) AuraColors.Cyan else AuraColors.GlassBorder, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}
