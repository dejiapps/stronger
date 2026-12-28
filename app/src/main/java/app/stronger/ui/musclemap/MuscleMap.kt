package app.stronger.ui.musclemap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.stronger.data.Muscle
import app.stronger.data.MuscleUse
import kotlin.math.min

/** The colours of a [MuscleMap]: the plain body, and its main and helping muscles. */
data class MuscleMapColors(val body: Color, val hair: Color, val primary: Color, val secondary: Color)

@Composable
fun muscleMapColors(): MuscleMapColors {
    val c = MaterialTheme.colorScheme
    val body = c.onSurface.copy(alpha = 0.12f).compositeOver(c.surface)
    return MuscleMapColors(
        body = body,
        hair = c.onSurface.copy(alpha = 0.3f).compositeOver(c.surface),
        primary = c.primary,
        secondary = c.primary.copy(alpha = 0.38f).compositeOver(body),
    )
}

/** A front and a back body, side by side, with [use]'s muscles coloured in. Give it a height. */
@Composable
fun MuscleMap(use: MuscleUse, modifier: Modifier = Modifier, colors: MuscleMapColors = muscleMapColors()) {
    val words = listOfNotNull(
        use.primary.takeIf { it.isNotEmpty() }?.let { "Main muscles: " + it.joinToString { m -> m.label } },
        use.secondary.takeIf { it.isNotEmpty() }?.let { "Also works: " + it.joinToString { m -> m.label } },
    ).joinToString(". ")
    Row(modifier.clearAndSetSemantics { contentDescription = words }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Body(MaleFrontPaths.paths, BodyViewBox.MaleFront) { colorOf(it, use, colors) }
        Body(MaleBackPaths.paths, BodyViewBox.MaleBack) { colorOf(it, use, colors) }
    }
}

/**
 * A front and a back body with each muscle shaded by [heat] (0 to 1, as [app.stronger.data.muscleHeat]
 * gives it, most worked first): the more it was worked, the stronger the colour. Give it a height.
 */
@Composable
fun MuscleHeatMap(heat: Map<Muscle, Float>, modifier: Modifier = Modifier, colors: MuscleMapColors = muscleMapColors()) {
    val words = "Most worked first: " + heat.keys.joinToString { it.label }
    Row(modifier.clearAndSetSemantics { contentDescription = words }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Body(MaleFrontPaths.paths, BodyViewBox.MaleFront) { heatColorOf(it, heat, colors) }
        Body(MaleBackPaths.paths, BodyViewBox.MaleBack) { heatColorOf(it, heat, colors) }
    }
}

/** The colour of a muscle worked this much, from 0 to 1. The least worked still stands out from the body. */
fun MuscleMapColors.heat(amount: Float): Color = lerp(body, primary, 0.25f + 0.75f * amount.coerceIn(0f, 1f))

private fun heatColorOf(slug: BodySlug, heat: Map<Muscle, Float>, colors: MuscleMapColors): Color {
    if (slug == BodySlug.Hair) return colors.hair
    val amount = slug.muscles.mapNotNull { heat[it] }.maxOrNull() ?: return colors.body
    return colors.heat(amount)
}

@Composable
private fun Body(parts: List<BodyPartPathData>, box: BodyViewBox, colorOf: (BodySlug) -> Color) {
    Canvas(Modifier.fillMaxHeight().aspectRatio(box.width / box.height)) {
        if (size.minDimension <= 0f) return@Canvas
        val scale = min(size.width / box.width, size.height / box.height)
        withTransform({
            translate((size.width - box.width * scale) / 2f - box.originX * scale, (size.height - box.height * scale) / 2f - box.originY * scale)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            for (part in parts) {
                if (part.slug.detail) continue
                val color = colorOf(part.slug)
                for (svg in part.allPaths) drawPath(PathCache.path(svg), color)
            }
        }
    }
}

private fun colorOf(slug: BodySlug, use: MuscleUse, colors: MuscleMapColors): Color = when {
    slug == BodySlug.Hair -> colors.hair
    slug.muscles.any { it in use.primary } -> colors.primary
    slug.muscles.any { it in use.secondary } -> colors.secondary
    else -> colors.body
}
