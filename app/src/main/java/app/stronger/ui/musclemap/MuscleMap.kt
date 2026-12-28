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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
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
        Body(MaleFrontPaths.paths, BodyViewBox.MaleFront, use, colors)
        Body(MaleBackPaths.paths, BodyViewBox.MaleBack, use, colors)
    }
}

@Composable
private fun Body(parts: List<BodyPartPathData>, box: BodyViewBox, use: MuscleUse, colors: MuscleMapColors) {
    Canvas(Modifier.fillMaxHeight().aspectRatio(box.width / box.height)) {
        if (size.minDimension <= 0f) return@Canvas
        val scale = min(size.width / box.width, size.height / box.height)
        withTransform({
            translate((size.width - box.width * scale) / 2f - box.originX * scale, (size.height - box.height * scale) / 2f - box.originY * scale)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            for (part in parts) {
                if (part.slug.detail) continue
                val color = colorOf(part.slug, use, colors)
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
