package app.stronger.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.os.PowerManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/**
 * Whether the blur shader can run here. Samsung's One UI 7 and earlier (Android 15 and below) draw
 * it as a grey overlay. An emulator draws it on the CPU, which is slow enough to drop typed letters
 * (the phone tests run on one), and the screenshot tests' renderer has no runtime shaders at all.
 * The gradient still draws when this is false.
 */
private val blurSupported: Boolean =
    !(Build.MANUFACTURER.equals("samsung", ignoreCase = true) && Build.VERSION.SDK_INT <= Build.VERSION_CODES.VANILLA_ICE_CREAM) &&
        Build.HARDWARE != "ranchu" && Build.HARDWARE != "goldfish" &&
        Build.FINGERPRINT != "robolectric"

/** Whether to run the blur shader now: it costs GPU time, so not in battery saver. */
@Composable
fun rememberBlurEnabled(): Boolean {
    if (!blurSupported) return false
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context, power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                saving = power?.isPowerSaveMode == true
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return !saving
}

// A jittered Gaussian blur whose radius grows from nothing to blurRadius over the last `height`
// pixels above the bottom edge.
private val BOTTOM_BLUR_AGSL = """
    uniform shader content;
    uniform float blurRadius;
    uniform float height;
    uniform float contentHeight;

    half4 main(float2 fragCoord) {
        float progress = 1.0 - clamp((contentHeight - fragCoord.y) / height, 0.0, 1.0);

        // Eases in, so the blur has no visible start line.
        progress = pow(progress, 1.5);
        float radius = progress * blurRadius;

        if (radius <= 0.0) {
            return content.eval(fragCoord);
        }

        half4 accum = half4(0.0);
        float weightSum = 0.0;

        // Per-pixel dither, so the sparse sample grid doesn't band.
        float dither = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453);
        float2 jitter = float2(dither - 0.5, fract(dither * 1.618) - 0.5);

        const int SAMPLES = 4;
        float offsetScale = radius / float(SAMPLES);

        for (int x = -SAMPLES; x <= SAMPLES; x++) {
            for (int y = -SAMPLES; y <= SAMPLES; y++) {
                float2 offset = (float2(float(x), float(y)) + jitter) * offsetScale;
                float distSq = dot(offset, offset);
                float radiusSq = radius * radius;
                if (distSq <= radiusSq) {
                    float weight = exp(-3.0 * distSq / radiusSq);
                    accum += content.eval(fragCoord + offset) * weight;
                    weightSum += weight;
                }
            }
        }

        return accum / weightSum;
    }
""".trimIndent()

/**
 * The bottom [height] of this element blurs more and more towards the edge and fades into the
 * background colour, so what scrolls under the floating toolbar melts away instead of being cut off.
 * The shader runs only when [blur] (see [rememberBlurEnabled]); the gradient always draws.
 */
fun Modifier.bottomBlur(height: Dp, blur: Boolean, blurRadius: Float = 40f): Modifier = composed {
    if (height <= 0.dp) return@composed this
    val overlay = MaterialTheme.colorScheme.background.copy(alpha = 0.65f)
    val blurred = if (blur && blurSupported) {
        val shader = remember { RuntimeShader(BOTTOM_BLUR_AGSL) }
        graphicsLayer {
            shader.setFloatUniform("blurRadius", blurRadius)
            shader.setFloatUniform("height", height.toPx())
            shader.setFloatUniform("contentHeight", size.height)
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    } else {
        this
    }
    blurred.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, overlay), startY = size.height - height.toPx()))
    }
}
