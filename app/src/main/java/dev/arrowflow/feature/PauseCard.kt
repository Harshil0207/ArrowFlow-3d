package dev.arrowflow.feature

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable internal fun PauseCard(
    level:String, title:String, difficulty:String, objective:String?, best:String?,
    resume:()->Unit, restart:()->Unit, leave:()->Unit, mode:Boolean=false
) {
    val colors=MaterialTheme.colorScheme
    Dialog(onDismissRequest=resume, properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.padding(20.dp).widthIn(max=360.dp).fillMaxWidth(),
            color=Color.White, shape=RoundedCornerShape(28.dp), shadowElevation=10.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp,24.dp,22.dp,10.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Canvas(Modifier.size(176.dp,56.dp)) {
                    val unit=size.height/56
                    for (side in listOf(-1,1)) for (i in 0..3) for (j in -1..1) {
                        drawCircle(colors.primary.copy(alpha=.35f-i*.075f),1.6f*unit,
                            center+Offset(side*(42+i*13)*unit,j*12*unit))
                    }
                    drawCircle(colors.primary.copy(alpha=.09f))
                    drawCircle(colors.primary,22*unit)
                    for (x in listOf(-4f,4f)) {
                        drawLine(Color.White,center+Offset(x,-7f)*unit,center+Offset(x,7f)*unit,
                            4.5f*unit,StrokeCap.Round)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Paused",Modifier.semantics { heading() },fontWeight=FontWeight.Bold,fontSize=26.sp)
                Spacer(Modifier.height(4.dp))
                Text("$level · $title · $difficulty",color=colors.onSurfaceVariant,
                    textAlign=TextAlign.Center,style=MaterialTheme.typography.bodyMedium)
                listOfNotNull(objective,best).forEach {
                    Text(it,Modifier.padding(top=6.dp),color=colors.onSurfaceVariant,
                        textAlign=TextAlign.Center,style=MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(20.dp))
                Button(resume,Modifier.fillMaxWidth().heightIn(min=54.dp),shape=RoundedCornerShape(16.dp)) {
                    Canvas(Modifier.size(16.dp)) {
                        drawPath(Path().apply {
                            moveTo(2.dp.toPx(),0f)
                            lineTo(size.width,center.y)
                            lineTo(2.dp.toPx(),size.height)
                            close()
                        },Color.White)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("Resume",fontWeight=FontWeight.Bold,fontSize=17.sp)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment=Alignment.CenterVertically) {
                    TextButton(leave,Modifier.weight(1f)) {
                        Text(if(mode)"Modes" else if(objective==null) "Levels" else "Challenges",color=colors.onSurfaceVariant)
                    }
                    VerticalDivider(Modifier.height(18.dp),color=colors.surfaceVariant)
                    TextButton(restart,Modifier.weight(1f)) { Text("Restart",color=colors.onSurfaceVariant) }
                }
            }
        }
    }
}
