package com.sheshield.sos.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sheshield.sos.ui.theme.SosRed
import com.sheshield.sos.ui.theme.SosRedDark

/**
 * SYLLABUS: Custom composable ("custom view") with an infinite animation and
 * Canvas drawing. Fires on tap OR long-press (both start a cancellable countdown).
 */
@Composable
fun SosButton(
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    active: Boolean = false,
    label: String = "SOS",
    subLabel: String = "Tap for help",
    onPress: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (active) 1.25f else 1.12f,
        animationSpec = infiniteRepeatable(tween(if (active) 500 else 1200), RepeatMode.Reverse),
        label = "pulseScale",
    )

    Box(modifier = modifier.size(size * 1.3f), contentAlignment = Alignment.Center) {
        // Outer pulsing rings drawn on a Canvas
        // graphicsLayer reads `pulse` in the draw phase only: the animation runs every
        // frame without recomposing the button (smoother, less CPU).
        Canvas(modifier = Modifier.size(size).graphicsLayer { scaleX = pulse; scaleY = pulse }) {
            drawCircle(color = SosRed.copy(alpha = 0.15f), radius = this.size.minDimension / 2f * 1.1f)
            drawCircle(color = SosRed.copy(alpha = 0.25f), radius = this.size.minDimension / 2f)
        }
        Box(
            modifier = Modifier
                .size(size * 0.8f)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(SosRed, SosRedDark)))
                .semantics { contentDescription = "Emergency SOS button" }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onPress() },
                        onLongPress = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onPress() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Black)
                Text(subLabel, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SosButtonPreview() = Box(Modifier.fillMaxSize()) { SosButton(onPress = {}) }
