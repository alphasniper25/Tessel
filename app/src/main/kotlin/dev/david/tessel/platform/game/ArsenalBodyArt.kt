package dev.david.tessel.platform.game

import android.graphics.Path
import dev.david.tessel.core.equipment.ArsenalBodyGeometry

internal typealias ArsenalBodyShape = ArsenalBodyGeometry

/** Exact paths from TESSEL-Visual-Lab-Corrected.html, using the same zero-centered reference radius. */
internal fun ArsenalBodyShape.outline(path: Path, x: Float, y: Float, radius: Float) {
    path.rewind()
    val scale = radius / ArsenalBodyGeometry.REFERENCE_RADIUS
    when (this) {
        ArsenalBodyShape.CIRCLE -> path.addCircle(x, y, radius, Path.Direction.CW)
        ArsenalBodyShape.ROUNDED_DELTA -> {
            path.moveTo(x + 38f * scale, y - 5f * scale)
            path.quadTo(x + 45f * scale, y, x + 38f * scale, y + 5f * scale)
            path.lineTo(x - 23f * scale, y + 34f * scale)
            path.quadTo(x - 32f * scale, y + 38f * scale, x - 32f * scale, y + 28f * scale)
            path.lineTo(x - 32f * scale, y - 28f * scale)
            path.quadTo(x - 32f * scale, y - 38f * scale, x - 23f * scale, y - 34f * scale)
            path.close()
        }
        ArsenalBodyShape.CAPSULE -> {
            path.moveTo(x + 17f * scale, y - 32f * scale)
            path.arcTo(x - 15f * scale, y - 32f * scale, x + 49f * scale, y + 32f * scale, -90f, 180f, false)
            path.lineTo(x - 17f * scale, y + 32f * scale)
            path.arcTo(x - 49f * scale, y - 32f * scale, x + 15f * scale, y + 32f * scale, 90f, 180f, false)
            path.close()
        }
        else -> {
            path.moveTo(x + radius * vertices[0], y + radius * vertices[1])
            for (index in 2 until vertices.size step 2) {
                path.lineTo(x + radius * vertices[index], y + radius * vertices[index + 1])
            }
            path.close()
        }
    }
}
