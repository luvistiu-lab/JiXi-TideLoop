package app.lexiflow.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object TideIcons {
    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()

    private fun ImageVector.Builder.stroke(d: String) = path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.85f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ) {
        // parsed via helper calls below
    }

    val Study: ImageVector by lazy {
        icon("Study") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 14f); lineTo(3f, 12f); arcTo(9f, 9f, 0f, false, true, 21f, 12f); lineTo(21f, 14f)
            }
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(21f, 19f); arcTo(2f, 2f, 0f, false, true, 19f, 21f); lineTo(18f, 21f); arcTo(2f, 2f, 0f, false, true, 16f, 19f); lineTo(16f, 16f); arcTo(2f, 2f, 0f, false, true, 18f, 14f); lineTo(21f, 14f); close()
                moveTo(3f, 19f); arcTo(2f, 2f, 0f, false, false, 5f, 21f); lineTo(6f, 21f); arcTo(2f, 2f, 0f, false, false, 8f, 19f); lineTo(8f, 16f); arcTo(2f, 2f, 0f, false, false, 6f, 14f); lineTo(3f, 14f); close()
            }
        }
    }

    val Capture: ImageVector by lazy {
        icon("Capture") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 7f); lineTo(3f, 5f); arcTo(2f, 2f, 0f, false, true, 5f, 3f); lineTo(7f, 3f)
                moveTo(17f, 3f); lineTo(19f, 3f); arcTo(2f, 2f, 0f, false, true, 21f, 5f); lineTo(21f, 7f)
                moveTo(21f, 17f); lineTo(21f, 19f); arcTo(2f, 2f, 0f, false, true, 19f, 21f); lineTo(17f, 21f)
                moveTo(7f, 21f); lineTo(5f, 21f); arcTo(2f, 2f, 0f, false, true, 3f, 19f); lineTo(3f, 17f)
                moveTo(7f, 12f); lineTo(17f, 12f)
            }
        }
    }

    val Theater: ImageVector by lazy {
        icon("Theater") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(2f, 5f); lineTo(9f, 5f); arcTo(3f, 3f, 0f, false, true, 12f, 8f); lineTo(12f, 20f); arcTo(2.5f, 2.5f, 0f, false, false, 9.5f, 17.5f); lineTo(2f, 17.5f); close()
                moveTo(22f, 5f); lineTo(15f, 5f); arcTo(3f, 3f, 0f, false, false, 12f, 8f); lineTo(12f, 20f); arcTo(2.5f, 2.5f, 0f, false, true, 14.5f, 17.5f); lineTo(22f, 17.5f); close()
            }
        }
    }

    val Assess: ImageVector by lazy {
        icon("Assess") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(20f, 9f); lineTo(17f, 19f); lineTo(7f, 19f); lineTo(4f, 9f); close()
                moveTo(12f, 8f); lineTo(15.5f, 11f); lineTo(14f, 15.5f); lineTo(10f, 15.5f); lineTo(8.5f, 11f); close()
            }
        }
    }

    val Vault: ImageVector by lazy {
        icon("Vault") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 12f); lineTo(7f, 12f); lineTo(10f, 5f); lineTo(14f, 19f); lineTo(17f, 12f); lineTo(21f, 12f)
            }
        }
    }

    val Sync: ImageVector by lazy {
        icon("Sync") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(17.5f, 19f); lineTo(7f, 19f); arcTo(4f, 4f, 0f, false, true, 6.2f, 11.1f); arcTo(5.5f, 5.5f, 0f, false, true, 16.9f, 9.7f); arcTo(4.5f, 4.5f, 0f, false, true, 17.5f, 19f); close()
            }
        }
    }

    val Volume: ImageVector by lazy {
        icon("Volume") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(11f, 5f); lineTo(6f, 9f); lineTo(2.5f, 9f); lineTo(2.5f, 15f); lineTo(6f, 15f); lineTo(11f, 19f); close()
                moveTo(15.5f, 8.5f); arcTo(5f, 5f, 0f, false, true, 15.5f, 15.5f)
                moveTo(18.8f, 5.8f); arcTo(8.5f, 8.5f, 0f, false, true, 18.8f, 18.2f)
            }
        }
    }

    val Star: ImageVector by lazy {
        icon("Star") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(14.8f, 8.7f); lineTo(21f, 9.6f); lineTo(16.5f, 14f); lineTo(17.6f, 20.2f); lineTo(12f, 17.2f); lineTo(6.4f, 20.2f); lineTo(7.5f, 14f); lineTo(3f, 9.6f); lineTo(9.2f, 8.7f); close()
            }
        }
    }

    val Flame: ImageVector by lazy {
        icon("Flame") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); curveTo(14f, 6.5f, 18f, 8.8f, 18f, 14f); arcTo(6f, 6f, 0f, false, true, 6f, 14f); curveTo(6f, 10.5f, 8f, 8.2f, 9.5f, 7f); curveTo(9.5f, 9f, 10.8f, 9.8f, 11.4f, 9.5f); curveTo(11.1f, 7.2f, 11.5f, 5f, 12f, 3f); close()
            }
        }
    }

    val Coins: ImageVector by lazy {
        icon("Coins") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15f, 9f); arcTo(5.5f, 5.5f, 0f, true, true, 4f, 9f); arcTo(5.5f, 5.5f, 0f, true, true, 15f, 9f)
                moveTo(18.5f, 11.5f); arcTo(5.5f, 5.5f, 0f, false, true, 11.5f, 19.5f)
            }
        }
    }

    val Sun: ImageVector by lazy {
        icon("Sun") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(16f, 12f); arcTo(4f, 4f, 0f, true, true, 8f, 12f); arcTo(4f, 4f, 0f, true, true, 16f, 12f)
                moveTo(12f, 2f); lineTo(12f, 4f); moveTo(12f, 20f); lineTo(12f, 22f)
                moveTo(4.9f, 4.9f); lineTo(6.3f, 6.3f); moveTo(17.7f, 17.7f); lineTo(19.1f, 19.1f)
                moveTo(2f, 12f); lineTo(4f, 12f); moveTo(20f, 12f); lineTo(22f, 12f)
                moveTo(4.9f, 19.1f); lineTo(6.3f, 17.7f); moveTo(17.7f, 6.3f); lineTo(19.1f, 4.9f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        icon("Moon") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(20.5f, 14.5f); arcTo(8.5f, 8.5f, 0f, true, true, 9.5f, 3.5f); arcTo(6.8f, 6.8f, 0f, false, false, 20.5f, 14.5f); close()
            }
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(20f, 11f); arcTo(8f, 8f, 0f, false, false, 6.3f, 6.3f); lineTo(4f, 8.5f)
                moveTo(4f, 4f); lineTo(4f, 8.5f); lineTo(8.5f, 8.5f)
                moveTo(4f, 13f); arcTo(8f, 8f, 0f, false, false, 17.7f, 17.7f); lineTo(20f, 15.5f)
                moveTo(20f, 20f); lineTo(20f, 15.5f); lineTo(15.5f, 15.5f)
            }
        }
    }

    val Sparkles: ImageVector by lazy {
        icon("Sparkles") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(13.8f, 8.2f); lineTo(19f, 10f); lineTo(13.8f, 11.8f); lineTo(12f, 17f); lineTo(10.2f, 11.8f); lineTo(5f, 10f); lineTo(10.2f, 8.2f); close()
                moveTo(19f, 16f); lineTo(19.7f, 18.3f); lineTo(22f, 19f); lineTo(19.7f, 19.7f); lineTo(19f, 22f); lineTo(18.3f, 19.7f); lineTo(16f, 19f); lineTo(18.3f, 18.3f); close()
            }
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(17.5f, 10.5f); arcTo(7f, 7f, 0f, true, true, 3.5f, 10.5f); arcTo(7f, 7f, 0f, true, true, 17.5f, 10.5f)
                moveTo(20.5f, 20.5f); lineTo(15.6f, 15.6f)
            }
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.0f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        icon("Trash") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
            }
        }
    }

    val Play: ImageVector by lazy {
        icon("Play") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close()
            }
        }
    }

    val Timer: ImageVector by lazy {
        icon("Timer") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19.5f, 13f); arcTo(7.5f, 7.5f, 0f, true, true, 4.5f, 13f); arcTo(7.5f, 7.5f, 0f, true, true, 19.5f, 13f)
                moveTo(12f, 9f); lineTo(12f, 13f); lineTo(14.5f, 14.5f)
                moveTo(9.5f, 3f); lineTo(14.5f, 3f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        icon("Eye") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(2.5f, 12f); curveTo(5f, 7.5f, 8.2f, 5.5f, 12f, 5.5f); curveTo(15.8f, 5.5f, 19f, 7.5f, 21.5f, 12f); curveTo(19f, 16.5f, 15.8f, 18.5f, 12f, 18.5f); curveTo(8.2f, 18.5f, 5f, 16.5f, 2.5f, 12f); close()
                moveTo(14.8f, 12f); arcTo(2.8f, 2.8f, 0f, true, true, 9.2f, 12f); arcTo(2.8f, 2.8f, 0f, true, true, 14.8f, 12f)
            }
        }
    }

    val Camera: ImageVector by lazy {
        icon("Camera") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 8f); arcTo(2f, 2f, 0f, false, true, 5f, 6f); lineTo(8f, 6f); lineTo(9.5f, 4f); lineTo(14.5f, 4f); lineTo(16f, 6f); lineTo(19f, 6f); arcTo(2f, 2f, 0f, false, true, 21f, 8f); lineTo(21f, 18f); arcTo(2f, 2f, 0f, false, true, 19f, 20f); lineTo(5f, 20f); arcTo(2f, 2f, 0f, false, true, 3f, 18f); close()
                moveTo(15.5f, 12.8f); arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 12.8f); arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 12.8f)
            }
        }
    }

    val Crop: ImageVector by lazy {
        icon("Crop") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 3f); lineTo(7f, 15f); arcTo(2f, 2f, 0f, false, false, 9f, 17f); lineTo(21f, 17f)
                moveTo(3f, 7f); lineTo(15f, 7f); arcTo(2f, 2f, 0f, false, true, 17f, 9f); lineTo(17f, 21f)
            }
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f); lineTo(12f, 15f)
                moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f)
                moveTo(4f, 19f); lineTo(20f, 19f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        icon("Shield") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(19f, 6f); lineTo(19f, 11.5f); curveTo(19f, 16f, 15.8f, 19.3f, 12f, 21f); curveTo(8.2f, 19.3f, 5f, 16f, 5f, 11.5f); lineTo(5f, 6f); close()
            }
        }
    }

    val Link: ImageVector by lazy {
        icon("Link") {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(10f, 14f); lineTo(14f, 10f)
                moveTo(8f, 17f); lineTo(6f, 17f); arcTo(4f, 4f, 0f, false, true, 6f, 9f); lineTo(9f, 9f)
                moveTo(15f, 7f); lineTo(18f, 7f); arcTo(4f, 4f, 0f, false, true, 18f, 15f); lineTo(16f, 15f)
            }
        }
    }
}
