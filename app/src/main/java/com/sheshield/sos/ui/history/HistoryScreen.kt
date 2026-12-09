@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.sheshield.sos.ui.history

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.TriggerSource
import com.sheshield.sos.core.toMapsLink
import com.sheshield.sos.data.local.SosEventEntity
import com.sheshield.sos.sos.EvidenceShare
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(viewModel: HistoryViewModel) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var playingId by remember { mutableStateOf<Long?>(null) }
    val player = remember { MediaPlayer() }

    // Release the MediaPlayer when this screen leaves composition (avoids a leak LeakCanary would flag).
    DisposableEffect(Unit) { onDispose { player.release() } }

    fun play(event: SosEventEntity, audio: File) {
        runCatching {
            player.reset()
            if (playingId == event.id) { playingId = null; return }
            player.setDataSource(audio.absolutePath)
            player.setOnCompletionListener { playingId = null }
            player.setOnPreparedListener { it.start() }
            player.prepareAsync() // no blocking I/O on the main thread
            playingId = event.id
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (items.isNotEmpty()) {
            TextButton(onClick = { viewModel.clear() }, modifier = Modifier.align(Alignment.End)) { Text("Clear history") }
        }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No SOS alerts yet. Stay safe!") }
        }
        LazyColumn {
            items(items, key = { it.event.id }) { item ->
                val e = item.event
                ElevatedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        val source = runCatching { TriggerSource.valueOf(e.source).label }.getOrDefault(e.source)
                        Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(e.startedAt)), fontWeight = FontWeight.Bold)
                        Text("Trigger: $source", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "SMS sent: ${e.smsSent}, failed: ${e.smsFailed} · Call: ${if (e.called) "yes" else "no"} · " +
                                if (e.syncedToServer) "Synced" else "Not synced",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (e.smsFailed > 0) {
                            Text(
                                "Why SMS failed: " + (e.smsError ?: "unknown (older alert)"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Text(if (e.endedAt == null) "Status: ACTIVE" else "Ended: ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(e.endedAt))}",
                            style = MaterialTheme.typography.bodySmall)
                        val evidence = item.evidence
                        if (evidence.isNotEmpty()) {
                            Text(
                                "Evidence: ${evidence.count { it.extension == "jpg" }} photo(s), ${evidence.count { it.extension == "mp4" }} video(s)",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            // FlowRow wraps chips onto new lines instead of squeezing the last one.
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                evidence.forEach { f ->
                                    AssistChip(
                                        onClick = { runCatching { context.startActivity(EvidenceShare.viewIntent(context, f)) } },
                                        label = {
                                            Text(
                                                (if (f.name.contains("front")) "Front " else "Back ") + if (f.extension == "mp4") "video" else "photo",
                                                maxLines = 1,
                                            )
                                        },
                                    )
                                }
                            }
                            val all = evidence + listOfNotNull(item.audio)
                            val text = "SOS evidence" + (e.latitude?.let { lat -> e.longitude?.let { lng -> " - location: " + GeoPoint(lat, lng).toMapsLink() } } ?: "")
                            // One tap per contact: WhatsApp opens in their chat with everything attached.
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                contacts.take(5).forEach { c ->
                                    AssistChip(
                                        onClick = { runCatching { context.startActivity(EvidenceShare.whatsAppIntent(context, all, c.phone, text)) } },
                                        label = {
                                            Text(
                                                "WhatsApp " + c.name.trim().split(" ").first(),
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 160.dp),
                                            )
                                        },
                                    )
                                }
                                AssistChip(
                                    onClick = { runCatching { context.startActivity(EvidenceShare.shareIntent(context, all, text)) } },
                                    label = { Text("Other apps", maxLines = 1) },
                                    leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) },
                                )
                            }
                        }
                        Row {
                            if (e.latitude != null && e.longitude != null) {
                                val link = GeoPoint(e.latitude, e.longitude).toMapsLink()
                                TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) } }) {
                                    Icon(Icons.Filled.Place, null); Text("Map")
                                }
                            }
                            if (item.audio != null) {
                                IconButton(onClick = { play(e, item.audio) }) {
                                    Icon(if (playingId == e.id) Icons.Filled.Close else Icons.Filled.PlayArrow, "Play recording")
                                }
                                Text("Audio evidence", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
