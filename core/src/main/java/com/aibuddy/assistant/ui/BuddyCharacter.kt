package com.aibuddy.assistant.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.lerp
import com.aibuddy.assistant.brain.Mood
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What Buddy is doing right now (separate from how it feels). */
enum class Activity { IDLE, LISTENING, THINKING, SPEAKING }

private fun moodColor(mood: Mood): Color = when (mood) {
    Mood.NEUTRAL -> Color(0xFF6FD3FF)
    Mood.HAPPY -> Color(0xFF7FE8B5)
    Mood.EXCITED -> Color(0xFFFFD166)
    Mood.SAD -> Color(0xFF7A94C9)
    Mood.SURPRISED -> Color(0xFFFFB0A0)
    Mood.LOVE -> Color(0xFFFF9EC7)
    Mood.CONFUSED -> Color(0xFFC3A6FF)
    Mood.SLEEPY -> Color(0xFF8C9BB0)
}

private fun activityColor(activity: Activity): Color = when (activity) {
    Activity.IDLE -> Color(0xFF9BE7FF)
    Activity.LISTENING -> Color(0xFF5CFF9D)
    Activity.THINKING -> Color(0xFFB98CFF)
    Activity.SPEAKING -> Color(0xFFFFE066)
}

/**
 * A cute glossy round creature drawn with shading and parallax so it reads as 3D.
 * Everything is procedural, so no model files are needed.
 */
@Composable
fun BuddyCharacter(
    activity: Activity,
    mood: Mood,
    micLevel: Float,
    modifier: Modifier = Modifier,
) {
    val loop = rememberInfiniteTransition(label = "loop")
    val breathe by loop.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "breathe",
    )
    val bobSpeed = when {
        mood == Mood.EXCITED || mood == Mood.HAPPY -> 900
        mood == Mood.SLEEPY || mood == Mood.SAD -> 4200
        else -> 2400
    }
    val bob by loop.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(bobSpeed, easing = LinearEasing)), label = "bob",
    )
    val spin by loop.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin",
    )
    val talk by loop.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(520, easing = LinearEasing)), label = "talk",
    )
    val pulse by loop.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "pulse",
    )

    val bodyColor by animateColorAsState(moodColor(mood), tween(600), label = "body")
    val lightColor by animateColorAsState(activityColor(activity), tween(400), label = "light")
    val level by animateFloatAsState(micLevel, spring(stiffness = Spring.StiffnessMediumLow), label = "level")

    // Blinking
    val blink = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(1800, 5200))
            blink.animateTo(1f, tween(70))
            blink.animateTo(0f, tween(110))
            if (Random.nextFloat() < 0.2f) { // occasional double blink
                blink.animateTo(1f, tween(70)); blink.animateTo(0f, tween(110))
            }
        }
    }

    // Where Buddy looks (-1..1). Also tilts the head, which gives the 3D parallax.
    val gazeX = remember { Animatable(0f) }
    val gazeY = remember { Animatable(0f) }
    LaunchedEffect(activity) {
        while (true) {
            val (tx, ty) = when (activity) {
                Activity.LISTENING, Activity.SPEAKING ->
                    Random.nextFloat() * 0.3f - 0.15f to Random.nextFloat() * 0.2f - 0.05f
                Activity.THINKING -> 0.55f + Random.nextFloat() * 0.2f to -0.7f
                Activity.IDLE -> Random.nextFloat() * 1.6f - 0.8f to Random.nextFloat() * 1.0f - 0.5f
            }
            launch { gazeX.animateTo(tx, spring(dampingRatio = 0.6f, stiffness = 60f)) }
            gazeY.animateTo(ty, spring(dampingRatio = 0.6f, stiffness = 60f))
            delay(if (activity == Activity.IDLE) Random.nextLong(1200, 3800) else 1800)
        }
    }

    // Little hop whenever the mood changes
    val hop = remember { Animatable(0f) }
    LaunchedEffect(mood) {
        hop.snapTo(0f)
        hop.animateTo(1f, tween(180))
        hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 300f))
    }

    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier) {
        val r = min(size.width, size.height) * 0.27f
        val bobAmp = if (mood == Mood.EXCITED) 0.14f else 0.06f
        val lift = sin(bob) * r * bobAmp + hop.value * r * 0.35f
        val cx = size.width / 2f
        val cy = size.height / 2f - lift
        val squash = 1f + sin(breathe) * 0.025f + (if (activity == Activity.SPEAKING) sin(talk) * 0.015f else 0f)
        val gx = gazeX.value
        val gy = gazeY.value
        val tilt = gx * 6f + (if (mood == Mood.CONFUSED) 10f else 0f)

        // Floor shadow (gets smaller when Buddy is higher up)
        val shadowScale = 1f - (lift / r) * 0.5f
        drawOval(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                center = Offset(cx, size.height / 2f + r * 1.32f),
                radius = r * 0.9f * shadowScale,
            ),
            topLeft = Offset(cx - r * 0.9f * shadowScale, size.height / 2f + r * 1.22f),
            size = Size(r * 1.8f * shadowScale, r * 0.22f),
        )

        // Listening rings react to the voice level
        if (activity == Activity.LISTENING) {
            for (i in 0 until 3) {
                val t = (pulse + i / 3f) % 1f
                val ringR = r * (1.15f + t * 0.6f + level * 0.35f)
                drawCircle(
                    lightColor.copy(alpha = (1f - t) * (0.25f + level * 0.5f)),
                    radius = ringR, center = Offset(cx, cy), style = Stroke(width = r * 0.03f),
                )
            }
        }

        // Soft glow behind the body
        drawCircle(
            Brush.radialGradient(
                listOf(bodyColor.copy(alpha = 0.35f), Color.Transparent),
                center = Offset(cx, cy), radius = r * 1.7f,
            ),
            radius = r * 1.7f, center = Offset(cx, cy),
        )

        withTransform({
            rotate(tilt, pivot = Offset(cx, cy + r))
            scale(1f / squash, squash, pivot = Offset(cx, cy + r))
        }) {
            drawAntenna(cx, cy, r, gx, lightColor, activity, spin)
            drawBody(cx, cy, r, gx, gy, bodyColor)
            drawFace(cx, cy, r, gx, gy, mood, activity, blink.value, talk, bodyColor)
        }

        // Effects around the head
        when {
            activity == Activity.THINKING -> drawThinkingDots(cx, cy, r, spin, lightColor)
            mood == Mood.LOVE -> drawFloatingHearts(cx, cy, r, pulse)
            mood == Mood.EXCITED -> drawSparkles(cx, cy, r, pulse)
            mood == Mood.SLEEPY -> drawLetters(textMeasurer, cx, cy, r, pulse, "z", Color(0xFFB8C4D6))
            mood == Mood.CONFUSED -> drawLetters(textMeasurer, cx, cy, r, pulse, "?", Color(0xFFD8C6FF))
            else -> Unit
        }
    }
}

private fun DrawScope.drawBody(cx: Float, cy: Float, r: Float, gx: Float, gy: Float, base: Color) {
    val light = lerp(base, Color.White, 0.55f)
    val dark = lerp(base, Color.Black, 0.55f)
    // Main sphere: the light source sits top-left, and shifts as the head turns.
    drawCircle(
        Brush.radialGradient(
            0f to light, 0.45f to base, 1f to dark,
            center = Offset(cx - r * (0.35f + gx * 0.15f), cy - r * (0.45f + gy * 0.1f)),
            radius = r * 1.55f,
        ),
        radius = r, center = Offset(cx, cy),
    )
    // Rim light on the lower-right edge for depth
    drawCircle(
        Brush.radialGradient(
            0.75f to Color.Transparent, 1f to lerp(base, Color.White, 0.3f).copy(alpha = 0.55f),
            center = Offset(cx - r * 0.12f, cy - r * 0.12f), radius = r * 1.08f,
        ),
        radius = r, center = Offset(cx, cy),
    )
    // Glossy highlight
    drawOval(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0f)),
            center = Offset(cx - r * (0.42f + gx * 0.1f), cy - r * (0.52f + gy * 0.05f)),
            radius = r * 0.3f,
        ),
        topLeft = Offset(cx - r * (0.72f + gx * 0.1f), cy - r * (0.72f + gy * 0.05f)),
        size = Size(r * 0.6f, r * 0.4f),
    )
    // Tiny feet
    for (side in listOf(-1f, 1f)) {
        drawOval(
            Brush.verticalGradient(listOf(base, dark), startY = cy + r * 0.8f, endY = cy + r * 1.1f),
            topLeft = Offset(cx + side * r * 0.45f - r * 0.2f, cy + r * 0.82f),
            size = Size(r * 0.4f, r * 0.24f),
        )
    }
}

private fun DrawScope.drawAntenna(
    cx: Float, cy: Float, r: Float, gx: Float, color: Color, activity: Activity, spin: Float,
) {
    val sway = sin(spin) * r * 0.04f - gx * r * 0.08f
    val start = Offset(cx + r * 0.05f, cy - r * 0.95f)
    val tip = Offset(cx + r * 0.18f + sway, cy - r * 1.38f)
    val path = Path().apply {
        moveTo(start.x, start.y)
        quadraticTo(cx - r * 0.05f + sway, cy - r * 1.2f, tip.x, tip.y)
    }
    drawPath(path, Color(0xFF2A3348), style = Stroke(width = r * 0.045f, cap = StrokeCap.Round))
    val glow = if (activity == Activity.IDLE) 0.35f else 0.6f + 0.3f * sin(spin * 2)
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = glow), Color.Transparent), center = tip, radius = r * 0.3f),
        radius = r * 0.3f, center = tip,
    )
    drawCircle(
        Brush.radialGradient(listOf(Color.White, color), center = tip - Offset(r * 0.03f, r * 0.03f), radius = r * 0.1f),
        radius = r * 0.085f, center = tip,
    )
}

private fun DrawScope.drawFace(
    cx: Float, cy: Float, r: Float, gx: Float, gy: Float,
    mood: Mood, activity: Activity, blink: Float, talk: Float, base: Color,
) {
    // Face features slide toward where Buddy looks: this is what sells the 3D turn.
    val fx = cx + gx * r * 0.2f
    val fy = cy + gy * r * 0.14f + r * 0.02f
    val ink = Color(0xFF1B1F33)
    val eyeDx = r * 0.33f
    val eyeY = fy - r * 0.08f
    val eyeW = r * 0.17f
    val eyeH = r * 0.25f

    // Cheeks
    val blush = when (mood) {
        Mood.HAPPY, Mood.LOVE, Mood.EXCITED -> 0.55f
        Mood.SAD, Mood.SLEEPY -> 0.15f
        else -> 0.32f
    }
    for (side in listOf(-1f, 1f)) {
        drawOval(
            Brush.radialGradient(
                listOf(Color(0xFFFF7FA3).copy(alpha = blush), Color.Transparent),
                center = Offset(fx + side * r * 0.5f, fy + r * 0.16f), radius = r * 0.14f,
            ),
            topLeft = Offset(fx + side * r * 0.5f - r * 0.15f, fy + r * 0.08f),
            size = Size(r * 0.3f, r * 0.17f),
        )
    }

    // Eyes
    for (side in listOf(-1f, 1f)) {
        val ex = fx + side * eyeDx * (1f - side * gx * 0.12f) // nearer eye spreads, farther eye squeezes
        val c = Offset(ex, eyeY)
        when {
            mood == Mood.HAPPY || mood == Mood.EXCITED -> drawHappyEye(c, eyeW, ink, r)
            mood == Mood.LOVE -> drawHeart(c, eyeW * 1.35f, Color(0xFFE8325F))
            mood == Mood.SLEEPY -> drawClosedEye(c, eyeW, ink, r)
            else -> {
                var w = eyeW
                var h = eyeH
                if (mood == Mood.SURPRISED) { w *= 1.25f; h *= 1.2f }
                if (mood == Mood.CONFUSED && side > 0) { w *= 0.75f; h *= 0.75f }
                if (mood == Mood.SAD) h *= 0.85f
                h *= (1f - blink * 0.92f)
                drawOval(ink, topLeft = Offset(c.x - w / 2, c.y - h / 2), size = Size(w, h))
                if (blink < 0.5f) {
                    val px = gx * w * 0.12f
                    val py = gy * h * 0.1f
                    drawCircle(Color.White, radius = w * 0.24f, center = Offset(c.x - w * 0.15f + px, c.y - h * 0.2f + py))
                    drawCircle(Color.White.copy(alpha = 0.8f), radius = w * 0.1f, center = Offset(c.x + w * 0.16f + px, c.y + h * 0.18f + py))
                }
            }
        }
        // Eyebrows for sad and confused
        if (mood == Mood.SAD) {
            drawLine(
                ink, Offset(c.x - side * eyeW * 0.9f, c.y - eyeH * 0.85f),
                Offset(c.x + side * eyeW * 0.6f, c.y - eyeH * 1.05f),
                strokeWidth = r * 0.035f, cap = StrokeCap.Round,
            )
        }
        if (mood == Mood.CONFUSED && side > 0) {
            drawLine(
                ink, Offset(c.x - eyeW * 0.6f, c.y - eyeH * 0.95f), Offset(c.x + eyeW * 0.7f, c.y - eyeH * 1.2f),
                strokeWidth = r * 0.035f, cap = StrokeCap.Round,
            )
        }
    }

    // Tear when sad
    if (mood == Mood.SAD) {
        val t = Offset(fx - eyeDx - eyeW * 0.2f, eyeY + eyeH * 0.9f)
        val tear = Path().apply {
            moveTo(t.x, t.y)
            quadraticTo(t.x + r * 0.07f, t.y + r * 0.11f, t.x, t.y + r * 0.13f)
            quadraticTo(t.x - r * 0.07f, t.y + r * 0.11f, t.x, t.y)
        }
        drawPath(tear, Color(0xFFBFE6FF))
    }

    // Mouth
    val my = fy + r * 0.27f
    if (activity == Activity.SPEAKING) {
        val open = 0.35f + 0.65f * ((sin(talk) + 1f) / 2f) * (0.6f + 0.4f * ((sin(talk * 2.7f) + 1f) / 2f))
        val w = r * 0.26f
        val h = r * 0.2f * open
        drawOval(ink, topLeft = Offset(fx - w / 2, my - h * 0.4f), size = Size(w, h))
        drawOval(
            Color(0xFFFF6F91), topLeft = Offset(fx - w * 0.28f, my + h * 0.15f),
            size = Size(w * 0.56f, h * 0.42f),
        )
        return
    }
    when (mood) {
        Mood.HAPPY, Mood.EXCITED, Mood.LOVE -> {
            val w = r * 0.36f
            val path = Path().apply {
                moveTo(fx - w / 2, my - r * 0.03f)
                quadraticTo(fx, my - r * 0.01f, fx + w / 2, my - r * 0.03f)
                quadraticTo(fx, my + r * 0.28f, fx - w / 2, my - r * 0.03f)
                close()
            }
            drawPath(path, ink)
            drawOval(Color(0xFFFF6F91), topLeft = Offset(fx - w * 0.2f, my + r * 0.07f), size = Size(w * 0.4f, r * 0.09f))
        }
        Mood.SAD -> drawArcMouth(fx, my + r * 0.06f, r * 0.24f, -r * 0.08f, ink, r)
        Mood.SURPRISED -> drawOval(ink, topLeft = Offset(fx - r * 0.07f, my - r * 0.04f), size = Size(r * 0.14f, r * 0.17f))
        Mood.SLEEPY -> drawOval(ink, topLeft = Offset(fx - r * 0.04f, my), size = Size(r * 0.08f, r * 0.07f))
        Mood.CONFUSED -> {
            val w = r * 0.26f
            val path = Path().apply {
                moveTo(fx - w / 2, my)
                cubicTo(fx - w / 4, my - r * 0.06f, fx, my + r * 0.06f, fx + w / 4, my)
                quadraticTo(fx + w * 0.4f, my - r * 0.04f, fx + w / 2, my)
            }
            drawPath(path, ink, style = Stroke(width = r * 0.04f, cap = StrokeCap.Round))
        }
        Mood.NEUTRAL -> {
            if (activity == Activity.LISTENING) {
                drawOval(ink, topLeft = Offset(fx - r * 0.05f, my - r * 0.01f), size = Size(r * 0.1f, r * 0.08f))
            } else {
                drawArcMouth(fx, my, r * 0.22f, r * 0.08f, ink, r)
            }
        }
    }
}

private fun DrawScope.drawArcMouth(x: Float, y: Float, w: Float, curve: Float, ink: Color, r: Float) {
    val path = Path().apply {
        moveTo(x - w / 2, y)
        quadraticTo(x, y + curve * 2, x + w / 2, y)
    }
    drawPath(path, ink, style = Stroke(width = r * 0.045f, cap = StrokeCap.Round))
}

private fun DrawScope.drawHappyEye(c: Offset, w: Float, ink: Color, r: Float) {
    val path = Path().apply {
        moveTo(c.x - w * 0.65f, c.y + w * 0.25f)
        quadraticTo(c.x, c.y - w * 0.95f, c.x + w * 0.65f, c.y + w * 0.25f)
    }
    drawPath(path, ink, style = Stroke(width = r * 0.055f, cap = StrokeCap.Round))
}

private fun DrawScope.drawClosedEye(c: Offset, w: Float, ink: Color, r: Float) {
    val path = Path().apply {
        moveTo(c.x - w * 0.6f, c.y)
        quadraticTo(c.x, c.y + w * 0.6f, c.x + w * 0.6f, c.y)
    }
    drawPath(path, ink, style = Stroke(width = r * 0.045f, cap = StrokeCap.Round))
}

private fun DrawScope.drawHeart(c: Offset, s: Float, color: Color) {
    val path = Path().apply {
        moveTo(c.x, c.y + s * 0.55f)
        cubicTo(c.x - s * 1.1f, c.y - s * 0.1f, c.x - s * 0.5f, c.y - s * 0.9f, c.x, c.y - s * 0.35f)
        cubicTo(c.x + s * 0.5f, c.y - s * 0.9f, c.x + s * 1.1f, c.y - s * 0.1f, c.x, c.y + s * 0.55f)
        close()
    }
    drawPath(path, color)
    drawCircle(Color.White.copy(alpha = 0.7f), radius = s * 0.13f, center = Offset(c.x - s * 0.38f, c.y - s * 0.3f))
}

private fun DrawScope.drawThinkingDots(cx: Float, cy: Float, r: Float, spin: Float, color: Color) {
    for (i in 0 until 3) {
        val a = spin + i * (2 * PI / 3).toFloat()
        val p = Offset(cx + cos(a) * r * 1.3f, cy - r * 0.2f + sin(a) * r * 0.35f)
        val front = sin(a) > 0 // dots passing in front look bigger
        drawCircle(color.copy(alpha = if (front) 0.95f else 0.5f), radius = r * (if (front) 0.07f else 0.05f), center = p)
    }
}

private fun DrawScope.drawFloatingHearts(cx: Float, cy: Float, r: Float, t: Float) {
    for (i in 0 until 3) {
        val k = (t + i / 3f) % 1f
        val x = cx + (i - 1) * r * 0.75f + sin(k * 6f + i) * r * 0.08f
        val y = cy - r * 0.9f - k * r * 0.9f
        drawHeart(Offset(x, y), r * 0.09f * (1f - k * 0.3f), Color(0xFFFF5C8A).copy(alpha = 1f - k))
    }
}

private fun DrawScope.drawSparkles(cx: Float, cy: Float, r: Float, t: Float) {
    val spots = listOf(Offset(-1.2f, -0.8f), Offset(1.25f, -0.6f), Offset(-1.05f, 0.4f), Offset(1.1f, 0.5f))
    spots.forEachIndexed { i, s ->
        val k = (sin((t + i * 0.25f) * 2 * PI).toFloat() + 1f) / 2f
        val c = Offset(cx + s.x * r, cy + s.y * r)
        val len = r * 0.1f * (0.4f + k)
        val col = Color(0xFFFFF3B0).copy(alpha = 0.3f + 0.7f * k)
        drawLine(col, c - Offset(len, 0f), c + Offset(len, 0f), strokeWidth = r * 0.025f, cap = StrokeCap.Round)
        drawLine(col, c - Offset(0f, len), c + Offset(0f, len), strokeWidth = r * 0.025f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawLetters(
    measurer: TextMeasurer, cx: Float, cy: Float, r: Float, t: Float, letter: String, color: Color,
) {
    for (i in 0 until 2) {
        val k = (t + i * 0.5f) % 1f
        val style = TextStyle(
            color = color.copy(alpha = 1f - k),
            fontSize = (r * (0.22f + k * 0.12f) / fontScale / density).sp,
            fontWeight = FontWeight.Bold,
        )
        val layout = measurer.measure(letter, style)
        // Same spot as before: x is the left edge, y is the text baseline.
        drawText(
            layout,
            topLeft = Offset(cx + r * (0.85f + k * 0.35f), cy - r * (0.85f + k * 0.5f) - layout.firstBaseline),
        )
    }
}
