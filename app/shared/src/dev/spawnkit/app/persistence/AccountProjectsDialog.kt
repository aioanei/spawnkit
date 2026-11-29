package dev.spawnkit.app.persistence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.spawnkit.ai.CloudProject

/** Open from my account (C11c): the account's games with Open and Delete. Deleting asks first. */
@Composable
fun AccountProjectsDialog(cloud: CloudProjects) {
    if (!cloud.choosing) return
    var deleting by remember { mutableStateOf<CloudProject?>(null) }
    AlertDialog(
        onDismissRequest = cloud::close,
        title = { Text("Open from my account") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (cloud.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                cloud.notice?.let { Text(it, Modifier.testTag("account-projects-notice"), style = MaterialTheme.typography.bodySmall) }
                if (!cloud.busy && cloud.list.isEmpty() && cloud.notice == null) {
                    Text("No games in your account yet. Use Project → Save to my account to keep one here.")
                }
                cloud.list.forEachIndexed { index, entry ->
                    Column(Modifier.fillMaxWidth().testTag("account-project-$index"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(entry.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Saved ${saved(entry.updatedAt)} · version ${entry.revision}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                { cloud.open(entry) },
                                Modifier.heightIn(min = 48.dp).testTag("account-project-open-$index"),
                                enabled = !cloud.busy,
                            ) { Text("Open") }
                            OutlinedButton(
                                { deleting = entry },
                                Modifier.heightIn(min = 48.dp).testTag("account-project-delete-$index"),
                                enabled = !cloud.busy,
                            ) { Text("Delete") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(cloud::close, Modifier.testTag("account-projects-close")) { Text("Close") } },
    )
    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${entry.name}?") },
            text = { Text("It is removed from your account. The game open in the builder and any project files stay.") },
            confirmButton = {
                Button({
                    cloud.delete(entry)
                    deleting = null
                }, Modifier.testTag("account-project-delete-confirm")) { Text("Delete") }
            },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancel") } },
        )
    }
}

/** When a game was saved, in UTC, for example "2026-11-29 14:05 UTC" (no date library is needed for this). */
internal fun saved(millis: Long): String {
    val minutes = millis.floorDiv(60_000L)
    val days = minutes.floorDiv(1_440L)
    val minuteOfDay = (minutes - days * 1_440L).toInt()
    // Civil date from days since 1970-01-01 (Howard Hinnant's algorithm).
    val shifted = days + 719_468L
    val era = shifted.floorDiv(146_097L)
    val dayOfEra = shifted - era * 146_097L
    val yearOfEra = (dayOfEra - dayOfEra / 1_460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365
    val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val monthIndex = (5 * dayOfYear + 2) / 153
    val day = dayOfYear - (153 * monthIndex + 2) / 5 + 1
    val month = if (monthIndex < 10) monthIndex + 3 else monthIndex - 9
    val year = yearOfEra + era * 400 + if (month <= 2) 1 else 0

    fun two(value: Long) = value.toString().padStart(2, '0')
    return "$year-${two(month)}-${two(day)} ${two(minuteOfDay / 60L)}:${two(minuteOfDay % 60L)} UTC"
}
