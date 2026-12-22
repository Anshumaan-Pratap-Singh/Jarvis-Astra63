package dev.jarvis.astra63.look

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.R
import org.junit.Test

class FontTest : ScreenTest() {
    @Test fun figtree() = shoot("figtree") {
        Box(Modifier.fillMaxSize().background(Color(0xFFF7C4BE)), Alignment.Center) {
            Text("Good evening.", color = Color(0xFF560D1C), fontSize = 40.sp, fontFamily = FontFamily(Font(R.font.figtree)))
        }
    }
}
