package com.mergetacticsai.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mergetacticsai.adapt.AdaptController

@Composable
private fun TroopRow(c: AdaptController, id: String, detail: String) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PortraitStore.get(context, id)?.let { Image(it, contentDescription = null, modifier = Modifier.size(40.dp)) }
        Column {
            Text(c.troop(id)?.name ?: id, style = MaterialTheme.typography.bodyMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Purchase log and bench for the currently selected opponent. */
@Composable
fun ScoutSections(c: AdaptController) {
    c.snapshots // recompose when a new scan is recorded
    val label = c.label
    val t = c.tracked(label)
    val bench = c.benchCounts[label] ?: 0
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Purchases: $label", style = MaterialTheme.typography.titleMedium)
            val copies = t.purchases.sumOf { it.copies }
            val elixir = t.purchases.sumOf { it.copies * (c.troop(it.troopId)?.cost ?: 0) }
            Text("At least $copies cards, $elixir elixir. Inferred from board scans.", style = MaterialTheme.typography.bodySmall)
            for (p in t.purchases.asReversed()) {
                val cost = c.troop(p.troopId)?.cost ?: 0
                TroopRow(c, p.troopId, "#${p.order}, round ${p.round}: ${p.copies} x $cost = ${p.copies * cost} elixir")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Bench: $label", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { c.setBench(label, bench - 1) }) { Text("-") }
                Text("Hidden silhouettes: $bench  " + "[?] ".repeat(bench))
                TextButton(onClick = { c.setBench(label, bench + 1) }) { Text("+") }
            }
            Text("Seen before, now off the board (benched or sold):", style = MaterialTheme.typography.bodySmall)
            if (t.offBoard.isEmpty()) Text("Nothing to report", style = MaterialTheme.typography.bodySmall)
            for (o in t.offBoard) TroopRow(c, o.troopId, "best seen ${o.stars}★, ${o.copies} copies missing, last seen round ${o.lastRound}")
        }
    }
}
