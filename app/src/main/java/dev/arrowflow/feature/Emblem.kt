package dev.arrowflow.feature

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*

/** Decorative extruded ribbons in a 320 by 300 artboard. */
@Composable fun Emblem(modifier: Modifier) {
    Canvas(modifier) {
        val factor = minOf(size.width / 320, size.height / 300)
        translate(center.x - 160 * factor, center.y - 150 * factor) {
            scale(factor, Offset.Zero) {
                drawCircle(Brush.radialGradient(listOf(Color(0x305c48ed), Color.Transparent),
                    Offset(160f, 160f), 158f), 158f, Offset(160f, 160f))
                fun ribbon(points: List<Offset>, bright: Color, base: Color, edge: Color) {
                    val tip = points.last()
                    val axis = (tip - points[points.lastIndex - 1]).let { it / it.getDistance() }
                    val side = Offset(-axis.y, axis.x)
                    val neck = tip - axis * 41f
                    val line = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (p in points.drop(1).dropLast(1)) lineTo(p.x, p.y)
                        lineTo(neck.x, neck.y)
                    }
                    val head = Path().apply {
                        moveTo(tip.x, tip.y)
                        for (p in listOf(neck + side * 34f, neck - side * 34f)) lineTo(p.x, p.y)
                        close()
                    }
                    for (z in 16 downTo 0) translate(0f, z.toFloat()) {
                        val paint = if (z == 0) Brush.linearGradient(listOf(bright, base), points.first(), tip)
                            else SolidColor(edge)
                        drawPath(line, paint, style = Stroke(34f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(head, paint)
                        drawPath(head, paint, style = Stroke(7f, join = StrokeJoin.Round))
                    }
                }
                ribbon(listOf(Offset(62f,153f), Offset(62f,95f), Offset(160f,38f), Offset(277f,106f)),
                    Color(0xff49e7d2), Color(0xff03bcae), Color(0xff00888c))
                ribbon(listOf(Offset(256f,152f), Offset(256f,200f), Offset(160f,256f), Offset(43f,188f)),
                    Color(0xffffae55), Color(0xffff586e), Color(0xffd83458))
                ribbon(listOf(Offset(108f,122f), Offset(159f,93f), Offset(208f,122f), Offset(109f,180f),
                    Offset(160f,209f), Offset(225f,171f)), Color(0xff9984ff), Color(0xff5034fa), Color(0xff3521bb))
                for ((x,y) in listOf(33 to 49, 288 to 225, 255 to 37)) {
                    translate(x.toFloat(), y.toFloat()) {
                        drawLine(Color(0xff9588fa), Offset(-7f,0f), Offset(7f,0f), 4f, StrokeCap.Round)
                        drawLine(Color(0xff9588fa), Offset(0f,-7f), Offset(0f,7f), 4f, StrokeCap.Round)
                    }
                }
            }
        }
    }
}