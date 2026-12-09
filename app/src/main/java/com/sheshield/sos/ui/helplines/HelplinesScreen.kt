package com.sheshield.sos.ui.helplines

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class HelplineCategory { EMERGENCY, WOMEN, OTHER }

data class Helpline(val number: String, val name: String, val description: String, val category: HelplineCategory)

/** National helplines (India). Dialing via ACTION_DIAL needs no permission. */
object Helplines {
    val all = listOf(
        Helpline("112", "Emergency Response (ERSS)", "Single pan-India number for police, fire and ambulance", HelplineCategory.EMERGENCY),
        Helpline("100", "Police", "Police control room", HelplineCategory.EMERGENCY),
        Helpline("1091", "Women Helpline", "Police helpline for women in distress", HelplineCategory.WOMEN),
        Helpline("181", "Women Helpline (Mission Shakti)", "24x7 support for women facing violence, incl. domestic abuse", HelplineCategory.WOMEN),
        Helpline("7827170170", "NCW Helpline", "National Commission for Women - 24x7 helpline", HelplineCategory.WOMEN),
        Helpline("108", "Ambulance", "Medical emergency", HelplineCategory.OTHER),
        Helpline("101", "Fire", "Fire brigade", HelplineCategory.OTHER),
        Helpline("1930", "Cyber Crime", "Online harassment, stalking and financial fraud", HelplineCategory.OTHER),
        Helpline("1098", "Childline", "Children in need of care and protection", HelplineCategory.OTHER),
        Helpline("14567", "Elder Line", "Senior citizens helpline", HelplineCategory.OTHER),
    )

    /** SYLLABUS: Collections - groupBy builds a Map<Category, List<Helpline>>. */
    val grouped: Map<HelplineCategory, List<Helpline>> = all.groupBy { it.category }
}

@Composable
fun HelplinesScreen() {
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        Helplines.grouped.forEach { (category, lines) ->
            item(key = category.name) {
                Text(
                    category.name.lowercase().replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            items(lines, key = { it.number }) { h ->
                ListItem(
                    headlineContent = { Text("${h.name}  ·  ${h.number}", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(h.description) },
                    trailingContent = {
                        FilledTonalIconButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${h.number}")))
                            }
                        }) { Icon(Icons.Filled.Call, "Call ${h.number}") }
                    },
                )
            }
        }
    }
}
