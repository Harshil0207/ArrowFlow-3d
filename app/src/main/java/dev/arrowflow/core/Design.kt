package dev.arrowflow.core

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

val Gutter = 24.dp
val Gap = 12.dp
val Panel = RoundedCornerShape(20.dp)
val Iris = Color(0xff2264cd)
val Coral = Color(0xffee334b)
private val type = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, letterSpacing = (-.8).sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.Bold),
    labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold)
)

fun ComponentActivity.enableLightBars() {
    val light = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK)
    enableEdgeToEdge(statusBarStyle = light, navigationBarStyle = light)
    if (android.os.Build.VERSION.SDK_INT >= 29) window.decorView.isForceDarkAllowed = false
}

@Composable fun FlowTheme(content: @Composable () -> Unit) {
    val palette = lightColorScheme(
        primary = Iris, background = Color(0xfffafbfd), surface = Color.White,
        onSurface = Color(0xff121e38), onBackground = Color(0xff121e38),
        surfaceVariant = Color(0xffedf2f8), onSurfaceVariant = Color(0xff506079)
    )
    MaterialTheme(colorScheme = palette.copy(surfaceContainerHigh=palette.surface,
        surfaceContainerLow=palette.surface,secondaryContainer=palette.surfaceVariant,
        onSecondaryContainer=palette.onSurface), typography = type, content = content)
}

@Composable fun Tile(content: @Composable () -> Unit) {
    Surface(shape = Panel, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) { content() }
}

@Composable fun PlayButton(play: () -> Unit) {
    Surface(shape = Panel, color = Color(0xff3825af)) {
        Button(play, Modifier.fillMaxWidth().padding(bottom = 5.dp).heightIn(min = 68.dp),
            shape = Panel, colors = ButtonDefaults.buttonColors(containerColor = Iris, contentColor = Color.White)) {
            Canvas(Modifier.size(20.dp)) {
                drawPath(Path().apply {
                    moveTo(0f, 0f); lineTo(size.width, size.height / 2); lineTo(0f, size.height); close()
                }, Color.White)
            }
            Spacer(Modifier.width(Gap))
            Text("Play", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable fun Tool(icon: String, label: String, action: () -> Unit) {
    Surface(onClick = action, shape = androidx.compose.foundation.shape.CircleShape,
        color=Color.Transparent,contentColor=MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(52.dp).semanticsLabel(label)) {
        Box(contentAlignment = Alignment.Center) { Text(icon,Modifier.clearAndSetSemantics {},fontSize=if(label=="Settings") 25.sp else 34.sp) }
    }
}

private fun Modifier.semanticsLabel(label: String) = semantics { contentDescription = label }
