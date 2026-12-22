package com.aura.ai.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aura.ai.ui.components.AuraTopBar
import com.aura.ai.ui.components.GlassCard
import com.aura.ai.ui.components.SectionTitle
import com.aura.ai.ui.components.StatusPill
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.viewmodel.OnboardingViewModel

@Composable
fun PermissionsScreen(
    onBack: () -> Unit,
    vm: OnboardingViewModel = viewModel(factory = OnboardingViewModel.factory()),
) {
    val permissions by vm.permissions.collectAsState()
    val a11y by vm.a11y.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    androidx.compose.material3.Scaffold(
        topBar = {
            AuraTopBar(
                title = "Permissions",
                onBack = onBack,
                actions = {
                    val granted = permissions.count { it.granted }
                    StatusPill("$granted/${permissions.size}", if (granted == permissions.size) AuraColors.Success else AuraColors.Warning)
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
            Spacer(Modifier.height(12.dp))
            Text(
                "Har capability ke liye explicit permission. Koi bhi grant " +
                    "wapas bhi ki ja sakti hai — AURA kabhi Android protections bypass nahi karta.",
                style = MaterialTheme.typography.bodySmall,
                color = AuraColors.TextSecondary,
            )
            Spacer(Modifier.height(14.dp))

            permissions.forEach { perm ->
                val granted = perm.granted || (perm.id == "a11y" && a11y)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (granted) AuraColors.Success.copy(alpha = 0.07f) else AuraColors.Surface)
                        .border(
                            1.dp,
                            if (granted) AuraColors.Success.copy(alpha = 0.35f) else AuraColors.GlassBorder,
                            RoundedCornerShape(14.dp),
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (granted) AuraColors.Success.copy(alpha = 0.15f)
                                else AuraColors.Warning.copy(alpha = 0.15f),
                            ),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                            null,
                            tint = if (granted) AuraColors.Success else AuraColors.Warning,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(perm.title, style = MaterialTheme.typography.titleMedium, color = AuraColors.TextPrimary, fontSize = 15.sp)
                        Text(perm.reason, style = MaterialTheme.typography.bodySmall, color = AuraColors.TextSecondary)
                    }
                    if (!granted) {
                        Text(
                            "Open",
                            color = AuraColors.Cyan,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AuraColors.Cyan.copy(alpha = 0.14f))
                                .border(1.dp, AuraColors.Cyan.copy(alpha = 0.5f), RoundedCornerShape(50))
                                .clickable {
                                    val activity = context as? Activity
                                    if (activity != null) vm.request(activity, perm.id)
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            GlassCard(accent = AuraColors.Cyan) {
                SectionTitle("SYSTEM SCREENS")
                Text(
                    "• Accessibility → AURA Screen Intelligence (screen read/click/scroll)\n" +
                        "• Display over other apps (floating orb + highlight)\n" +
                        "• Modify system settings (brightness action)\n" +
                        "• Battery optimization → allow AURA (6GB RAM friendly service)",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuraColors.TextSecondary,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
