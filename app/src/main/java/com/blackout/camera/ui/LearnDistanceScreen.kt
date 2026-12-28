package com.blackout.camera.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blackout.camera.data.Aim

private val SHEET = listOf(
    "METERS (what the app shows)" to listOf("1 m = 3.28 ft", "100 m = 109 yards"),
    "KILOMETER, also called a click" to listOf("1 km = 1,000 m", "1 km = 0.62 miles"),
    "MILE" to listOf("1 mile = 1,609 m", "1 mile = 1.61 km"),
    "DO THE MATH" to listOf("meters x 3.28 = feet", "about 25 m = about 82 ft"),
)

/** Settings > Learn distance: a cheat sheet and a meters converter. */
@Composable
fun LearnDistanceScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var meters by remember { mutableStateOf("25") }
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding()) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.Text) }
            Text("Learn distance", color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Card).padding(16.dp)) {
                SHEET.forEach { (title, lines) ->
                    Text(title, color = Color(0xFF8FA0FF), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    lines.forEach { Text(it, color = C.Text, fontSize = 15.sp, modifier = Modifier.padding(start = 20.dp, top = 4.dp)) }
                    HorizontalDivider(color = C.Sub, modifier = Modifier.padding(vertical = 12.dp))
                }
                Row(
                    Modifier.width(160.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black).border(1.dp, C.Sub, RoundedCornerShape(10.dp)).padding(12.dp),
                ) {
                    BasicTextField(
                        value = meters, onValueChange = { v -> if (v.length <= 7 && v.all { it.isDigit() || it == '.' }) meters = v },
                        textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                    Text("m", color = Color.White, fontSize = 16.sp)
                }
                Text(meters.toFloatOrNull()?.let { Aim.convert(it) } ?: "Type a number of meters",
                    color = C.Text, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}
