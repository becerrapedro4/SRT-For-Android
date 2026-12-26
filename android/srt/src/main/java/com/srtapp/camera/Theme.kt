package com.srtapp.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val SrtColors = darkColorScheme(
    primary = Color(0xFFFF8A3D),
    onPrimary = Color(0xFF1F0D02),
    primaryContainer = Color(0xFF7A3200),
    onPrimaryContainer = Color(0xFFFFE2CE),
    secondary = Color(0xFFFFC59A),
    background = Color(0xFF0C0705),
    onBackground = Color(0xFFFDF1E9),
    surface = Color(0xFF16100C),
    onSurface = Color(0xFFFDF1E9),
    surfaceVariant = Color(0xFF241812),
    onSurfaceVariant = Color(0xFFD3B7A4)
)

/** Paleta compartida por toda la interfaz glass, con acento naranja. */
object SrtGlass {
    val Accent = Color(0xFFFF8A3D)
    val AccentBright = Color(0xFFFFC59A)
    val AccentDeep = Color(0xFF7A3200)
    val Scrim = Color(0xFF0C0705)
    val Text = Color(0xFFFDF1E9)
    val Muted = Color(0xFFD3B7A4)
}

/**
 * Superficie de vidrio: sombra cálida, relleno translúcido en degradado y borde
 * de luz. Sobre el visor de la cámara se usa con [tint] negro para no lavar la imagen.
 */
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = Color.White,
    fillAlpha: Float = 0.13f,
    strokeAlpha: Float = 0.28f,
    elevation: Int = 16
): Modifier = this
    .shadow(
        elevation = elevation.dp,
        shape = shape,
        clip = false,
        ambientColor = SrtGlass.Accent.copy(alpha = 0.35f),
        spotColor = Color.Black.copy(alpha = 0.6f)
    )
    .clip(shape)
    .background(
        Brush.linearGradient(
            listOf(
                tint.copy(alpha = fillAlpha),
                tint.copy(alpha = fillAlpha * 0.3f)
            )
        )
    )
    .border(
        width = 1.dp,
        brush = Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = strokeAlpha),
                Color.White.copy(alpha = strokeAlpha * 0.2f)
            )
        ),
        shape = shape
    )

/** Fondo de la app: degradado naranja profundo sobre negro. */
@Composable
fun SrtBackdrop(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    Color(0xFF241207),
                    SrtGlass.Scrim,
                    Color(0xFF080403)
                )
            )
        )
    ) {
        content()
    }
}

@Composable
fun SrtAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SrtColors, content = content)
}
