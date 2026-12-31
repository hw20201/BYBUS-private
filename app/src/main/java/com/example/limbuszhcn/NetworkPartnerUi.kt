package com.example.limbuszhcn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.limbuszhcn.ui.theme.LauncherColors as C
import com.example.limbuszhcn.ui.theme.PressKind
import com.example.limbuszhcn.ui.theme.craftPress

internal val LocalPartnerPage = compositionLocalOf<() -> Unit> { {} }

@Composable internal fun PartnerSignature(width: Dp, height: Dp, modifier: Modifier = Modifier) {
    Column(modifier.heightIn(min = 48.dp).testTag("launcher-signature")
        .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.Center) {
        Text("归途巴士", Modifier.widthIn(min = width), color = C.Ink,
            fontSize = if (height >= 38.dp) 27.sp else 23.sp,
            lineHeight = if (height >= 38.dp) 33.sp else 29.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text("非官方汉化工具", color = C.Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable internal fun PartnerHelp(tip: PartnerTip, open: () -> Unit = LocalPartnerPage.current) {
    val shape = RoundedCornerShape(17.dp)
    Row(Modifier.fillMaxWidth().testTag("partner-tip-" + tip.name)
        .craftPress(PressKind.Row, shape = shape).clip(shape).background(C.AccentSoft.copy(alpha = .6f))
        .clickable(role = Role.Button, onClickLabel = NetworkPartner.NAME, onClick = open)
        .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LauncherGlyph(Glyph.Info, C.Accent, Modifier.size(22.dp))
        Text(tip.text, Modifier.weight(1f), color = C.Ink, style = MaterialTheme.typography.bodyMedium)
        LauncherGlyph(Glyph.Chevron, C.Muted, Modifier.size(16.dp))
    }
}

@Composable internal fun PartnerPage() {
    Column(Modifier.fillMaxWidth().testTag("partner-page"),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.guideTarget("网络连接帮助"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("先检查连接，再重试", color = C.Ink, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold)
            Text("下载缓慢、域名解析失败或连接超时时，可以按下面的顺序排查。",
                color = C.Muted, style = MaterialTheme.typography.bodyLarge)
        }
        DetailCard(Modifier.guideTarget("连接检查")) {
            NetworkPartner.steps.forEachIndexed { index, step ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(30.dp).background(C.AccentSoft, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center) {
                        Text((index + 1).toString(), color = C.OnAccentSoft,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(step.title, color = C.Ink, style = MaterialTheme.typography.titleMedium)
                        Text(step.detail, color = C.Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Text("检查后返回原页面重试。如仍失败，请先导出诊断再反馈。",
            Modifier.guideTarget("反馈前准备"), color = C.Muted, style = MaterialTheme.typography.bodyMedium)
    }
}
