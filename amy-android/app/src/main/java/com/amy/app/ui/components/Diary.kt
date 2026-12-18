package com.amy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amy.app.data.DiaryEntry
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmyType
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The steps an atelier can post, in the order a piece is made (same as the website's diary.ts). */
val DIARY_STEPS = listOf(
    "started" to "Work has started",
    "making" to "Taking shape",
    "finishing" to "The finishing touches",
    "ready" to "Ready to leave the workshop",
    "note" to "A word from the workshop",
)

fun diaryLabel(step: String) = DIARY_STEPS.firstOrNull { it.first == step }?.second ?: step

/**
 * The workshop diary of one piece, as a vertical timeline with photos (newest first).
 * Used by the client (Orders) and by the atelier (one sale).
 */
@Composable
fun Diary(entries: List<DiaryEntry>, modifier: Modifier = Modifier) {
    if (entries.isEmpty()) return
    val list = entries.sortedByDescending { it.at ?: "" }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        list.forEachIndexed { i, e ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                // The newest entry has a gold dot.
                Box(Modifier.padding(top = 4.dp).size(11.dp).border(1.dp, if (i == 0) AmyColors.AdminGold else AmyColors.Ink, CircleShape)
                    .background(if (i == 0) AmyColors.AdminGold else AmyColors.Bone, CircleShape))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Caps(whenText(e.at), color = AmyColors.TextMuted, size = 9.sp)
                    Text(diaryLabel(e.step), style = AmyType.display(19.sp))
                    if (e.note.isNotBlank()) Text("“${e.note}”", style = AmyType.body.copy(fontSize = 14.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic))
                    e.imageUrl?.let { Photo(it, Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(4f / 3f)) }
                }
            }
        }
    }
}

private fun whenText(iso: String?): String =
    parseInstant(iso)?.atZone(ZoneId.of("Africa/Tunis"))?.format(DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale.ENGLISH)) ?: ""
