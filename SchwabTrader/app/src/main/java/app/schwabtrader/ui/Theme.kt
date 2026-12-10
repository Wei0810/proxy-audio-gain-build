package app.schwabtrader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object C {
    val bg = Color(0xFF0B0B0F)
    val card = Color(0xFF16161B)
    val card2 = Color(0xFF1E1E25)
    val border = Color(0xFF2B2B34)
    val text = Color(0xFFEDEDF0)
    val sub = Color(0xFF8C8C98)
    val green = Color(0xFF2EBD85)
    val red = Color(0xFFF6465D)
    val buyBg = Color(0xFF123B2C)
    val sellBg = Color(0xFF45161F)
}

/** first = up colour, second = down colour */
val LocalUpDown = compositionLocalOf { Pair(C.green, C.red) }

fun pnlColor(v: Double, ud: Pair<Color, Color>): Color = when {
    v > 0 -> ud.first
    v < 0 -> ud.second
    else -> C.sub
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.green, onPrimary = Color.Black,
            background = C.bg, onBackground = C.text,
            surface = C.card, onSurface = C.text,
            surfaceVariant = C.card2, outline = C.border,
        ),
        content = content,
    )
}

@Composable
fun NumField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = true,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        enabled = enabled,
        textStyle = TextStyle(fontSize = 16.sp, color = C.text),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = C.green, unfocusedBorderColor = C.border,
            focusedContainerColor = C.card, unfocusedContainerColor = C.card,
            disabledContainerColor = C.card, disabledBorderColor = C.border,
            focusedLabelColor = C.sub, unfocusedLabelColor = C.sub,
        ),
        modifier = modifier,
    )
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, fontSize = 14.sp,
            color = if (selected) C.text else C.sub,
            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
        )
    }
}

@Composable
fun CardBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .background(C.card, RoundedCornerShape(14.dp))
            .border(BorderStroke(1.dp, C.border), RoundedCornerShape(14.dp))
            .padding(PaddingValues(12.dp)),
    ) { content() }
}
