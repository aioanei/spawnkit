package dev.spawnkit.app.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

internal enum class ToolIcon { Undo, Redo, Copy, Delete, More, Menu, Down, Up, Play, Stop }

@Composable
internal fun StudioIcon(icon: ToolIcon) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(20.dp)) {
        val line = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 20f, size.height / 20f, pivot = Offset.Zero) {
            fun drawLinePath(path: Path.() -> Unit) = drawPath(Path().apply(path), color, style = line)
            when (icon) {
                ToolIcon.Undo, ToolIcon.Redo -> {
                    val direction = if (icon == ToolIcon.Undo) 1f else -1f
                    scale(direction, 1f, pivot = Offset(10f, 10f)) {
                        drawLinePath {
                            moveTo(7f, 4f)
                            lineTo(3f, 8f)
                            lineTo(7f, 12f)
                            moveTo(3f, 8f)
                            lineTo(12f, 8f)
                            cubicTo(18f, 8f, 18f, 16f, 12f, 16f)
                        }
                    }
                }

                ToolIcon.Copy -> {
                    drawLinePath {
                        moveTo(12f, 3f)
                        lineTo(3f, 3f)
                        lineTo(3f, 12f)
                    }
                    drawRect(color, Offset(7f, 7f), Size(10f, 10f), style = line)
                }

                ToolIcon.Delete -> {
                    drawLinePath {
                        moveTo(3f, 6f)
                        lineTo(17f, 6f)
                        moveTo(7f, 6f)
                        lineTo(7f, 3f)
                        lineTo(13f, 3f)
                        lineTo(13f, 6f)
                        moveTo(5f, 6f)
                        lineTo(6f, 17f)
                        lineTo(14f, 17f)
                        lineTo(15f, 6f)
                    }
                }

                ToolIcon.More -> {
                    for (x in listOf(4f, 10f, 16f)) drawCircle(color, 1.4f, Offset(x, 10f))
                }

                ToolIcon.Menu -> {
                    for (y in listOf(5f, 10f, 15f)) drawLine(color, Offset(3f, y), Offset(17f, y), 1.8f, StrokeCap.Round)
                }

                ToolIcon.Down, ToolIcon.Up -> {
                    val direction = if (icon == ToolIcon.Down) 1f else -1f
                    scale(1f, direction, pivot = Offset(10f, 10f)) {
                        drawLinePath {
                            moveTo(5f, 8f)
                            lineTo(10f, 13f)
                            lineTo(15f, 8f)
                        }
                    }
                }

                ToolIcon.Play -> {
                    drawPath(
                        Path().apply {
                            moveTo(6f, 4f)
                            lineTo(16f, 10f)
                            lineTo(6f, 16f)
                            close()
                        },
                        color,
                    )
                }

                ToolIcon.Stop -> {
                    drawRect(color, Offset(5f, 5f), Size(10f, 10f))
                }
            }
        }
    }
}
