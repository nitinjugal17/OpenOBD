package com.example.openobd.ui.car3d

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.openobd.domain.car3d.AppModuleCategory
import com.example.openobd.domain.car3d.Car3dDetailTarget
import com.example.openobd.domain.car3d.Car3dGuideAction
import com.example.openobd.domain.car3d.Car3dGuideStep
import com.example.openobd.domain.car3d.Car3dHubGuideEngine
import com.example.openobd.domain.car3d.Car3dPartId
import com.example.openobd.domain.car3d.GuideStepState
import com.example.openobd.domain.car3d.InternalLibCard
import com.example.openobd.domain.car3d.InternalLibStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ElevatedPanel
import com.example.ui.theme.GunmetalDim
import com.example.ui.theme.GunmetalMuted
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OfficialCyan
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TelemetryEmerald

/**
 * Always-available compact contextual Guide Strip showing the single clearest next step
 * and a 1-tap button to execute it. Can be hidden/expanded cleanly via the close toggle.
 */
@Composable
fun Car3dGuideBanner(
    step: Car3dGuideStep,
    totalSteps: Int,
    onExecuteAction: (Car3dGuideAction) -> Unit,
    onOpenGuideHub: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = when (step.state) {
        GuideStepState.DONE -> TelemetryEmerald
        GuideStepState.NEXT -> OfficialCyan
        GuideStepState.OPTIONAL -> AmberWarning
    }
    Surface(
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth().testTag("car3d_guide_banner"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Filled.Explore, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Column(modifier = Modifier.weight(1f).clickable { onOpenGuideHub() }) {
                Text(
                    text = "GUIDE · STEP ${step.number}/$totalSteps: ${step.title}",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = step.instruction,
                    fontSize = 8.5.sp,
                    color = Color(0xFFCAD5E5),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = { onExecuteAction(step.action) },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(7.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(26.dp).testTag("car3d_guide_cta"),
            ) {
                Text(step.ctaLabel, fontSize = 9.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Hide guide strip", tint = GunmetalMuted, modifier = Modifier.size(14.dp))
            }
        }
    }
}

/**
 * Unified All-In-One Hub tab inside 3D Car X-Ray bringing together:
 * - Step-by-step live interactive guide checklist (Steps 1–6)
 * - Collective status matrix of ALL 9 internal offline libraries & diagnostic engines
 * - Categorized launcher for all 19 app modules so the 3D Car acts as the single easy home hub
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Car3dHubPanel(
    steps: List<Car3dGuideStep>,
    libs: List<InternalLibCard>,
    onExecuteGuideAction: (Car3dGuideAction) -> Unit,
    onSyncAllLibs: () -> Unit,
    onFocusPart: (Car3dPartId) -> Unit,
    onOpenTarget: (Car3dDetailTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeCount = libs.count { it.status == InternalLibStatus.ACTIVE }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Master Sync Hero
        Surface(
            color = ElevatedPanel,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, OfficialCyan.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("car3d_hub_panel"),
        ) {
            Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ALL-IN-ONE VEHICLE HUB",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Black,
                            color = PureWhite,
                        )
                        Text(
                            text = "$activeCount/${libs.size} internal libs matched · Every module & guide in one place",
                            fontSize = 9.5.sp,
                            color = GunmetalMuted,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onOpenTarget(Car3dDetailTarget.ONE_CLICK) },
                        colors = ButtonDefaults.buttonColors(containerColor = OfficialCyan, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("hub_run_one_click"),
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("1-Click Check", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onSyncAllLibs,
                        border = BorderStroke(1.dp, TelemetryEmerald.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("hub_sync_libs"),
                    ) {
                        Icon(Icons.Filled.Sync, null, tint = TelemetryEmerald, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync All Libs", color = TelemetryEmerald, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Interactive Step-by-Step Guide Checklist
        Text("STEP-BY-STEP GUIDE", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
        steps.forEach { st ->
            val col = when (st.state) {
                GuideStepState.DONE -> TelemetryEmerald
                GuideStepState.NEXT -> OfficialCyan
                GuideStepState.OPTIONAL -> GunmetalMuted
            }
            Surface(
                color = if (st.state == GuideStepState.NEXT) ElevatedPanel else CarbonSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (st.state == GuideStepState.NEXT) OfficialCyan else HairlineDivider),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (st.state == GuideStepState.DONE) Icons.Filled.CheckCircle else if (st.state == GuideStepState.NEXT) Icons.Filled.PlayArrow else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = col,
                        modifier = Modifier.size(16.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${st.number}. ${st.title}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(st.instruction, fontSize = 9.sp, color = GunmetalMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Surface(
                        color = col.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, col.copy(alpha = 0.5f)),
                        onClick = { onExecuteGuideAction(st.action) },
                    ) {
                        Text(st.ctaLabel, color = col, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                    }
                }
            }
        }

        // Collective Internal Libraries Matrix
        Text("CONNECTED INTERNAL LIBRARIES (${libs.size})", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan)
        libs.forEach { lib ->
            val col = when (lib.status) {
                InternalLibStatus.ACTIVE -> TelemetryEmerald
                InternalLibStatus.READY -> OfficialCyan
                InternalLibStatus.UNMATCHED -> AmberWarning
                InternalLibStatus.OFFLINE -> GunmetalDim
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, col.copy(alpha = if (lib.status == InternalLibStatus.ACTIVE) 0.65f else 0.35f)),
                modifier = Modifier.fillMaxWidth().clickable { onOpenTarget(lib.target) }.testTag("hub_lib_${lib.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(lib.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Surface(color = col.copy(alpha = 0.18f), shape = RoundedCornerShape(4.dp)) {
                                Text(lib.badge, color = col, fontSize = 8.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                            }
                        }
                        Text(lib.detail, fontSize = 9.sp, color = Color(0xFFB7C4D6), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (lib.focusPart != null) {
                        Surface(
                            color = ElevatedPanel,
                            shape = RoundedCornerShape(6.dp),
                            onClick = { onFocusPart(lib.focusPart) },
                        ) {
                            Text("3D", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = OfficialCyan, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = GunmetalMuted, modifier = Modifier.size(14.dp))
                }
            }
        }

        // Categorized One-Place App Module Grid (all 19 modules!)
        AppModuleCategory.entries.forEach { cat ->
            Text(cat.label.uppercase(java.util.Locale.US), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = AmberWarning)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Car3dHubGuideEngine.ALL_APP_MODULES.filter { it.category == cat }.forEach { mod ->
                    Surface(
                        color = ElevatedPanel,
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, HairlineDivider),
                        onClick = { onOpenTarget(mod.target) },
                        modifier = Modifier.testTag("hub_mod_${mod.id}"),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(mod.title, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PureWhite, maxLines = 1)
                                if (mod.badge.isNotBlank()) {
                                    Text(mod.badge, fontSize = 7.5.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = OfficialCyan)
                                }
                            }
                            Text(mod.subtitle, fontSize = 8.sp, color = GunmetalMuted, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
