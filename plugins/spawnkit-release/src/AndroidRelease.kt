package dev.spawnkit.build.androidrelease

import dev.spawnkit.editing.GamePackageCodec
import dev.spawnkit.editing.releaseProblem
import dev.spawnkit.gameplay.StandardEngine
import org.jetbrains.amper.plugins.Configurable
import org.jetbrains.amper.plugins.Input
import org.jetbrains.amper.plugins.Output
import org.jetbrains.amper.plugins.TaskAction
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText

@Configurable
interface ReleaseSettings {
    val appName: String
}

@TaskAction
fun prepareRelease(
    @Input game: Path,
    @Input icon: Path,
    appName: String,
    @Output resources: Path,
    @Output branding: Path,
) {
    require(Files.size(game) <= 3L * GamePackageCodec.MAX_PACKAGE_CHARS) { "The game package is too large to release." }
    val packagedGame = game.readText()
    val pkg = GamePackageCodec.decode(packagedGame)
    val engine = StandardEngine()
    require(pkg.missingComponents(engine.runtime).isEmpty()) { "This game needs components the Android player does not have." }
    pkg.releaseProblem(engine.runtime, engine.host)?.let { throw IllegalArgumentException(it) }
    val artwork = readIcon(icon)

    val output = resources.resolve("spawnkit").createDirectories()
    output.resolve("game.spawnkit.json").writeText(packagedGame)
    branding
        .resolve("values")
        .createDirectories()
        .resolve("game.xml")
        .writeText(appNameResource(appName))
    for ((density, size) in LAUNCHER_SIZES) {
        val target = branding.resolve("mipmap-$density").createDirectories().resolve("game_icon.png")
        val resized = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val graphics = resized.createGraphics()
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            graphics.drawImage(artwork, 0, 0, size, size, null)
        } finally {
            graphics.dispose()
        }
        check(ImageIO.write(resized, "png", target.toFile()))
    }
}

private fun readIcon(icon: Path): BufferedImage {
    require(Files.size(icon) in 1..MAX_ICON_BYTES) { "The launcher icon must be a PNG no larger than 4 MB." }
    try {
        return ImageIO.createImageInputStream(icon.toFile()).use { input ->
            val image = ImageIO.getImageReaders(input).asSequence().firstOrNull()
            require(image != null && image.formatName.equals("png", ignoreCase = true)) { "Choose a PNG launcher icon." }
            try {
                image.setInput(input, true, true)
                val width = image.getWidth(0)
                require(width in 512..1024 && width == image.getHeight(0)) {
                    "Use a square launcher icon from 512 to 1024 pixels."
                }
                image.read(0)
            } finally {
                image.dispose()
            }
        }
    } catch (_: IOException) {
        throw IllegalArgumentException("The launcher icon could not be read. Choose a valid PNG.")
    }
}

private fun appNameResource(name: String): String {
    require(name.length in 1..80 && name == name.trim() && name.none { it.isISOControl() }) {
        "Give the app a name of 1 to 80 printable characters, without spaces at the start or end."
    }
    val escaped =
        name
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    return "<resources><string name=\"app_name\" formatted=\"false\">\"$escaped\"</string></resources>\n"
}

private const val MAX_ICON_BYTES = 4L * 1024 * 1024
private val LAUNCHER_SIZES = mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
