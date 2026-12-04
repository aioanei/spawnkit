package dev.spawnkit.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.spawnkit.render.Grayscale

/**
 * The line a "Say" block is showing (#136): a box at the bottom of the game with the speaker's name and the words, in
 * the grayscale player style. A tap anywhere, or Jump, shows the next line; play waits meanwhile.
 */
@Composable
fun DialogueLayer(
    session: PlaySession,
    modifier: Modifier = Modifier,
) {
    val line = session.line ?: return
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .fillMaxSize()
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { session.nextLine() }
            .testTag("dialogue-layer"),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .padding(16.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .background(Grayscale.Panel, shape)
                .border(1.dp, Grayscale.Outline, shape)
                .padding(16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("dialogue"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (line.speaker.isNotBlank()) {
                Text(
                    line.speaker,
                    color = Grayscale.Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("dialogue-speaker"),
                )
            }
            Text(line.text, color = Grayscale.Ink, fontSize = 18.sp, modifier = Modifier.testTag("dialogue-text"))
            Text("Tap or press Jump to continue", color = Grayscale.Muted, fontSize = 13.sp)
        }
    }
}
