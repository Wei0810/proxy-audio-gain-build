package app.schwabtrader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.schwabtrader.Candle
import app.schwabtrader.TF
import app.schwabtrader.fmtPrice
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@Composable
fun CandleChart(candles: List<Candle>, last: Double, tf: TF, modifier: Modifier = Modifier) {
    val ud = LocalUpDown.current
    val measurer = rememberTextMeasurer()
    // number of visible candles and how many candles the view is scrolled back from the newest
    var visible by remember { mutableFloatStateOf(60f) }
    var back by remember { mutableFloatStateOf(0f) }
    val timeFmt = remember(tf) { SimpleDateFormat(if (tf.intraday) "MM/dd HH:mm" else "yy/MM/dd", Locale.US) }
    val labelStyle = TextStyle(color = C.sub, fontSize = 10.sp)

    Canvas(
        modifier.pointerInput(candles.size) {
            detectTransformGestures { _, pan, zoom, _ ->
                visible = (visible / zoom).coerceIn(15f, 200f)
                val perCandle = size.width / visible
                back = (back + pan.x / perCandle).coerceIn(0f, max(0, candles.size - 15).toFloat())
            }
        },
    ) {
        if (candles.isEmpty()) {
            drawText(measurer, "載入中…", Offset(size.width / 2 - 24.dp.toPx(), size.height / 2), labelStyle.copy(fontSize = 12.sp))
            return@Canvas
        }
        val axisW = 54.dp.toPx()
        val bottomH = 20.dp.toPx()
        val plotW = size.width - axisW
        val plotH = size.height - bottomH

        val end = (candles.size - back.toInt()).coerceIn(1, candles.size)
        val start = max(0, end - visible.toInt())
        val slice = candles.subList(start, end)
        val n = slice.size
        val cw = plotW / max(visible, n.toFloat())

        var hi = slice.maxOf { it.h }
        var lo = slice.minOf { it.lo }
        if (end == candles.size && last > 0) { hi = max(hi, last); lo = min(lo, last) }
        if (hi == lo) { hi += 1.0; lo -= 1.0 }
        val pad = (hi - lo) * 0.08
        hi += pad; lo -= pad
        fun y(p: Double) = (plotH * (1 - (p - lo) / (hi - lo))).toFloat()

        // grid + price labels
        for (i in 0..3) {
            val p = hi - (hi - lo) * i / 3.0
            val yy = y(p)
            drawLine(C.border, Offset(0f, yy), Offset(plotW, yy), 1f)
            drawText(measurer, fmtPrice(p), Offset(plotW + 4.dp.toPx(), yy - 6.dp.toPx()), labelStyle)
        }

        // time labels
        for (i in 0..3) {
            val idx = (n - 1) * i / 3
            val c = slice[idx]
            val x = idx * cw
            drawText(measurer, timeFmt.format(Date(c.t)), Offset(min(x, plotW - 70.dp.toPx()), plotH + 3.dp.toPx()), labelStyle)
        }

        // candles
        for ((i, c) in slice.withIndex()) {
            val color: Color = if (c.c >= c.o) ud.first else ud.second
            val cx = i * cw + cw / 2
            drawLine(color, Offset(cx, y(c.h)), Offset(cx, y(c.lo)), 1.2f)
            val top = y(max(c.o, c.c))
            val h = max(1f, y(min(c.o, c.c)) - top)
            drawRoundRect(color, Offset(cx - cw * 0.35f, top), Size(cw * 0.7f, h), CornerRadius(1f, 1f))
        }

        // last price line + tag
        if (last > 0 && end == candles.size) {
            val yy = y(last)
            val col = if (slice.last().c >= slice.last().o) ud.first else ud.second
            drawLine(col, Offset(0f, yy), Offset(plotW, yy), 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
            drawRoundRect(col, Offset(plotW + 2.dp.toPx(), yy - 8.dp.toPx()), Size(axisW - 2.dp.toPx(), 16.dp.toPx()), CornerRadius(3f, 3f))
            drawText(measurer, fmtPrice(last), Offset(plotW + 5.dp.toPx(), yy - 6.dp.toPx()), labelStyle.copy(color = Color.White))
        }
        drawLine(C.border, Offset(plotW, 0f), Offset(plotW, plotH), 1f)
        drawLine(C.border, Offset(0f, plotH), Offset(plotW, plotH), 1f)
    }
}
