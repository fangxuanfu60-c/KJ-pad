package com.kejipad.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun ServicePicker(labels:List<String>, selected:Int, select:(Int)->Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(color=cs.surfaceContainerLow, shape=RoundedCornerShape(14.dp),border=BorderStroke(1.dp,cs.outlineVariant)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            labels.forEachIndexed { i,label ->
                val active = selected==i
                Surface(color=if(active) cs.surface else cs.surfaceContainerLow, shape=RoundedCornerShape(10.dp),
                    shadowElevation=if(active) 1.dp else 0.dp, modifier=Modifier.weight(1f)) {
                    Box(Modifier.selectable(active,role=Role.Tab) { if(!active) select(i) }.heightIn(min=44.dp)
                        .padding(vertical=8.dp),contentAlignment=Alignment.Center) {
                        Text(label,style=MaterialTheme.typography.labelLarge,fontWeight=if(active) FontWeight.Bold else FontWeight.Medium,
                            color=if(active) cs.primary else cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ServiceHeader(title:String, detail:String, testing:Boolean = false, test:(()->Unit)? = null,
    result:Pair<Boolean,String>? = null) {
    val cs=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(title, style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
            Text(detail,color=cs.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium,overflow=TextOverflow.Ellipsis,maxLines=2)
        }
        if(test!=null) FilledTonalButton(onClick=test,enabled=!testing,shape=RoundedCornerShape(12.dp)) {
            if(testing) CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp)
            else Icon(Icons.Default.Refresh,null,Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if(testing) "检测中" else "测试连接")
        }
    }
    if (!testing && result != null) {
        Text(if(result.first) "连接测试通过" else "连接失败，请检查地址、模型名称和密钥",
            color=if(result.first) cs.primary else cs.error, style=MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun ServiceKey(value:String,change:(String)->Unit,label:String="API 密钥") {
    var exposed by remember(value.isBlank()) { mutableStateOf(false) }
    OutlinedTextField(value, change, label={Text(label)}, singleLine=true,
        visualTransformation=if(exposed) VisualTransformation.None else PasswordVisualTransformation(),
        modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(12.dp),
        trailingIcon={TextButton(onClick={exposed=!exposed}) {Text(if(exposed) "隐藏" else "显示")}})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ServiceActions(save:()->Unit,create:()->Unit,update:(()->Unit)? = null) {
    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp,Alignment.End)) {
        TextButton(onClick=create) { Text("另存方案") }
        if(update!=null) TextButton(onClick=update) { Text("更新当前方案") }
        Button(onClick=save,shape=RoundedCornerShape(12.dp)) {Text("保存并使用")}
    }
}

@Composable
internal fun SchemeActions(edit:()->Unit, delete:()->Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick={menu=true}) { Icon(Icons.Default.MoreVert,"方案操作") }
        DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
            DropdownMenuItem(text={Text("编辑方案")},onClick={menu=false; edit()})
            DropdownMenuItem(text={Text("删除方案",color=MaterialTheme.colorScheme.error)},onClick={menu=false; delete()})
        }
    }
}

@Composable
internal fun SettingsGroup(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), color = cs.surface, shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = .7f))) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
internal fun SettingsSwitch(title: String, description: String, checked: Boolean, change: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked, change)
    }
}
