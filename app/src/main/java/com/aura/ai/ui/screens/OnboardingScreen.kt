package com.aura.ai.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.ui.components.AuraButton
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.EnergyOrb
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.PermissionStatus
import com.aura.ai.ui.viewmodel.OnboardingViewModel

@Composable
fun OnboardingScreen(
    onDone: () -> Unit,
    vm: OnboardingViewModel = viewModel(factory = OnboardingViewModel.factory()),
) {
    val permissions by vm.permissions.collectAsState()
    val a11y by vm.a11y.collectAsState()
    val settings by vm.settings.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh statuses whenever the user comes back from Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Already onboarded → jump straight in.
    if (settings.onboarded) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onDone() }
        return
    }

    val grantedCount = permissions.count { it.granted } + if (a11y) 0 else 0
    val total = permissions.size
    val progress = if (total == 0) 0f else permissions.count { it.granted } / total.toFloat()

    androidx.compose.material3.Scaffold(
        topBar = { AuraTopBar("Welcome to AURA") },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(AuraColors.Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EnergyOrb(size = 130.dp, amplitude = 0.25f, active = true)
            Spacer(Modifier.height(12.dp))
            Text(
                "AURA AI",
                style = MaterialTheme.typography.headlineLarge,
                color = AuraColors.TextPrimary,
                letterSpacing = 4.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Aapka universal Android AI agent — Observe → Plan → Act → Verify.",
                style = MaterialTheme.typography.bodyMedium,
                color = AuraColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))

            GlassInfoCard(
                title = "Kya-kya kar sakta hai",
                body = "• Natural Hindi/English/Hinglish commands\n" +
                    "• Screen padhna, options highlight karna, click/scroll/type\n" +
                    "• App launch, YouTube search, downloads, settings, volume\n" +
                    "• AI chat + prompt studio + auto-save (TXT/PDF/MD/JSON/HTML/CSV)\n" +
                    "• Voice control + floating orb + emergency STOP (Ruko/Stop)",
            )
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Permissions",
                    style = MaterialTheme.typography.titleMedium,
                    color = AuraColors.TextPrimary,
                )
                Text(
                    "$grantedCount/$total granted",
                    style = MaterialTheme.typography.labelMedium,
                    color = AuraColors.Cyan,
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = AuraColors.Cyan,
                trackColor = AuraColors.SurfaceHigh,
            )
            Spacer(Modifier.height(12.dp))

            permissions.forEach { perm ->
                PermissionRow(
                    status = perm,
                    onRequest = {
                        val activity = context as? Activity
                        if (activity != null) vm.request(activity, perm.id)
                    },
                )
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(18.dp))
            AuraButton(
                text = if (a11y && grantedCount >= total - 1) "Shuru karein →" else "Aage badhein (baad me bhi de sakte hain)",
                onClick = {
                    vm.finishOnboarding()
                    onDone()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "AURA aapki screen ya data hidden me capture nahi karta. " +
                    "Sensitive actions (call/message/delete) hamesha confirmation maangte hain.",
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun GlassInfoCard(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AuraColors.GlassFill)
            .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) {
        Text(title, color = AuraColors.Cyan, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(body, color = AuraColors.TextSecondary, style = MaterialTheme.typography.bodySmall, lineHeight = 20.sp)
    }
}

@Composable
private fun PermissionRow(status: PermissionStatus, onRequest: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (status.granted) AuraColors.Success.copy(alpha = 0.08f) else AuraColors.Surface)
            .border(
                1.dp,
                if (status.granted) AuraColors.Success.copy(alpha = 0.4f) else AuraColors.GlassBorder,
                RoundedCornerShape(14.dp),
            )
            .clickableRow(enabled = !status.granted, onClick = onRequest)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (status.granted) AuraColors.Success.copy(alpha = 0.15f)
                    else AuraColors.Warning.copy(alpha = 0.15f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (status.granted) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = if (status.granted) AuraColors.Success else AuraColors.Warning,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                status.title,
                style = MaterialTheme.typography.titleMedium,
                color = AuraColors.TextPrimary,
                fontSize = 15.sp,
            )
            Text(
                status.reason,
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextSecondary,
            )
        }
        if (!status.granted) {
            Text(
                "Grant",
                color = AuraColors.Cyan,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun Modifier.clickableRow(enabled: Boolean, onClick: () -> Unit): Modifier =
    if (enabled) this.clickable(onClick = onClick) else this
