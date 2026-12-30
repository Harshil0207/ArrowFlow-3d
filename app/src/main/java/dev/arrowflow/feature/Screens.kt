package dev.arrowflow.feature

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import dev.arrowflow.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import dev.arrowflow.R

@Composable fun Settings(quality: dev.arrowflow.domain.GraphicsQuality,
                         graphics: (dev.arrowflow.domain.GraphicsQuality)->Unit,
                         save:(dev.arrowflow.domain.Effects)->Unit, close: () -> Unit) {
    var privacy by remember { mutableStateOf(false) }
    if (privacy) {
        AlertDialog(onDismissRequest={ privacy=false },
            title={ Text("Privacy policy") },
            text={ Text(stringResource(R.string.privacy_notice),Modifier.verticalScroll(rememberScrollState())) },
            confirmButton={ TextButton({ privacy=false }) { Text("Close") } })
    }
    Tile {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(Gutter)) {
            Text("Settings", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Text("Graphics",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
            dev.arrowflow.domain.GraphicsQuality.entries.forEach { item ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(item == quality,
                    role = Role.RadioButton, onClick = { graphics(item) }), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(item == quality, onClick = null)
                    Spacer(Modifier.width(Gap))
                    Text(item.name)
                }
            }
            HorizontalDivider()
            val options=LocalEffects.current
            var draft by remember { mutableStateOf(options) }
            fun change(next:dev.arrowflow.domain.Effects) {
                draft=next
                save(next)
            }
            EffectSwitch("Sound effects",draft.sound) { change(draft.copy(sound=it)) }
            EffectSwitch("Haptic feedback",draft.haptics) { change(draft.copy(haptics=it)) }
            EffectSwitch("Reduce motion",draft.reduced) { change(draft.copy(reduced=it)) }
            LocalVideos.current?.let { if(it.privacyRequired) TextButton(it::privacy) { Text("Ad privacy choices") } }
            TextButton({ privacy=true }) { Text("Privacy policy") }
            Button(close, Modifier.fillMaxWidth().heightIn(min=48.dp)) { Text("Done") }
        }
    }
}

@Composable private fun EffectSwitch(label:String,on:Boolean,update:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).toggleable(on,role=Role.Switch,onValueChange=update),
        verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        Switch(on,null)
    }
}

@Composable fun StorageError(message: String, close: () -> Unit) {
    AlertDialog(onDismissRequest = close, text = { Text(message) },
        confirmButton = { TextButton(close) { Text("OK") } })
}
