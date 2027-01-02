package com.example.limbuszhcn

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.example.limbuszhcn.ui.theme.LauncherColors as C

@Composable internal fun UseManual(onLink:(String)->Unit) {
    var query by rememberSaveable {mutableStateOf("")}
    var group by rememberSaveable{mutableStateOf<String?>(null)}
    var lesson by rememberSaveable{mutableStateOf<String?>(null)}
    val lessons=remember(query){GuideBook.search(query,BuildConfig.CRUISE_AVAILABLE,BuildConfig.MODS_AVAILABLE)}
    val focus=LocalFocusManager.current
    DetailCard {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
            Text("归途巴士", Modifier.weight(1f), style=MaterialTheme.typography.titleLarge)
            Text(androidx.compose.ui.res.stringResource(R.string.app_version_name),color=C.Muted,
                style=MaterialTheme.typography.bodyMedium)
        }
        Text("准备好游戏与汉化包后，回到首页点「启动游戏」。",style=MaterialTheme.typography.bodyLarge)
        TextButton({onLink(PortalHttp.SITE)},Modifier.fillMaxWidth().heightIn(min=48.dp)){
            LauncherGlyph(Glyph.Globe,C.Accent,Modifier.size(19.dp));Spacer(Modifier.width(9.dp))
            Text("上游 BYBUS 社区",style=MaterialTheme.typography.titleMedium)
        }
    }
    PartnerHelp(PartnerTip.Manual)
    Text("功能说明",style=MaterialTheme.typography.titleLarge,modifier=Modifier.semantics{heading()})
    OutlinedTextField(query,{query=it.take(80)},Modifier.fillMaxWidth(),singleLine=true,
        shape=RoundedCornerShape(17.dp),placeholder={Text("搜索功能，例如守备、反馈")},
        leadingIcon={LauncherGlyph(Glyph.Search,C.Muted,Modifier.size(19.dp))},
        trailingIcon=if(query.isBlank())null else {{IconButton({query=""},Modifier.semantics{contentDescription="清空搜索"}){
            LauncherGlyph(Glyph.Close,C.Muted,Modifier.size(18.dp))
        }}})
    @Composable fun ManualEntry(item: GuideEntry) {
        val open = lesson == item.key
        SheetAction(Glyph.BookOpen, item.title, navigation = !open) {
            focus.clearFocus()
            lesson = if (open) null else item.key
        }
        if (open) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item.steps.forEachIndexed { index, step ->
                    Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    if(query.isNotBlank()) {
        if(lessons.isEmpty())Text("没有匹配的说明，请换个关键词。",color=C.Muted)
        else WorkspaceSheet { Column {
            for(item in lessons)key(item.key){ManualEntry(item)}
        } }
    } else {
        lessons.groupBy{it.group}.forEach{(name,items)->
            val expanded=group==name
            WorkspaceSheet {
                Column {
                    val glyph=when(name) {
                        "首页与游戏"->Glyph.Gamepad
                        "汉化与扩展"->Glyph.Translation
                        "账号与维护"->Glyph.Account
                        "巡航与编队"->Glyph.Team
                        "镜像迷宫"->Glyph.Cruise
                        else->Glyph.Play
                    }
                    SheetAction(glyph,name,navigation=!expanded){group=if(expanded)null else name}
                    if(expanded) {
                        HorizontalDivider(color=C.Line.copy(.55f))
                        items.forEach { item -> key(item.key) { ManualEntry(item) } }
                    }
                }
            }
        }
    }
}
