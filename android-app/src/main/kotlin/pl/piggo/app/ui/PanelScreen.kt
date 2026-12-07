package pl.piggo.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.lokaty.engine.HowTo
import pl.lokaty.engine.PlanLifecycle
import pl.lokaty.engine.PlanPhase
import pl.piggo.app.R
import pl.piggo.app.data.HistoryEntity
import pl.piggo.app.data.PlanJson
import pl.piggo.app.data.PlanLeg
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Panel „Strategia”: ekran startowy po wyborze strategii. Pokazuje wybraną strategię z lokatami, kolejnością kroków i instrukcją
 * zakładania. Zostaje do zastąpienia nową strategią albo 30 dni po zakończeniu, potem trafia do historii (na dole tego ekranu).
 */
@Composable
internal fun StrategyPanelTab(state: UiState, names: Names, vm: MainViewModel, onFindStrategy: () -> Unit, onOpenOffer: (String) -> Unit) {
    val today = LocalDate.now()
    val decision = state.decision
    var confirmClear by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(painterResource(R.drawable.ic_mascot), contentDescription = null, modifier = Modifier.size(52.dp))
                Column {
                    Text("Moja strategia", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Co robić krok po kroku", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (decision == null) {
            item {
                InfoCard("Nie masz jeszcze wybranej strategii. Wybierz ją w zakładce Propozycje, a tutaj pojawi się plan z instrukcją zakładania lokat.")
            }
            item { Button(onClick = onFindStrategy, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Zobacz propozycje") } }
        } else {
            val plan = state.plan
            val final = BigDecimal(decision.finalValue)
            if (plan.isEmpty()) {
                item {
                    InfoCard(
                        "Strategia: ${decision.description.split(" → ").joinToString(" → ") { names.bank(it) }}, wartość na końcu ${money(final)}. " +
                            "Szczegółowe kroki pojawią się, gdy ponownie wybierzesz tę strategię w zakładce Propozycje.",
                        warning = true,
                    )
                }
            } else {
                item { PanelSummary(plan, final, state, today) }
                itemsIndexed(plan) { index, leg ->
                    val locked = leg.key in state.lockedKeys
                    val isNext = !locked && plan.take(index).all { it.key in state.lockedKeys }
                    PanelLegCard(index, plan.size, leg, locked, isNext, waitForPrevious = index > 0, vm = vm, onOpenOffer = onOpenOffer)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onFindStrategy, modifier = Modifier.weight(1f)) { Text("Zmień strategię") }
                    TextButton(onClick = { confirmClear = true }, modifier = Modifier.weight(1f)) { Text("Wyczyść") }
                }
            }
        }
        if (state.history.isNotEmpty()) {
            item {
                Column {
                    SectionTitle("Historia strategii", "Zakończone, zastąpione i anulowane strategie.")
                    TextButton(onClick = { showHistory = !showHistory }) { Text(if (showHistory) "Ukryj historię" else "Pokaż historię (${state.history.size})") }
                }
            }
            if (showHistory) items(state.history, key = { "h-" + it.id }) { HistoryCard(it, names) }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Wyczyścić strategię?") },
            text = { Text("Strategia trafi do historii jako anulowana, a zapis zawartych lokat zostanie usunięty. Plan i odrzucone strategie zostają.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.resetDecision() }) { Text("Wyczyść") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Anuluj") } },
        )
    }
}

@Composable
private fun PanelSummary(plan: List<PlanLeg>, final: BigDecimal, state: UiState, today: LocalDate) {
    val start = plan.minOf { it.start }
    val end = PlanLifecycle.end(plan.map { it.availableDate }, today)
    val phase = PlanLifecycle.phase(start, end, today)
    val profit = final - plan.first().amount
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Wartość na końcu", style = MaterialTheme.typography.labelLarge)
            Text(money(final), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Zysk netto ${signedMoney(profit)} z ${money(plan.first().amount)} (po 19% podatku, który potrąca bank)", style = MaterialTheme.typography.bodyMedium)
            Text("${date(start)} → ${date(end)} · ${plan.size} ${if (plan.size == 1) "lokata" else "lokaty"}", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(
                progress = { PlanLifecycle.progress(start, end, today) }, modifier = Modifier.fillMaxWidth().height(10.dp),
                color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surface,
            )
            Text(
                when (phase) {
                    PlanPhase.UPCOMING -> "Start: ${date(start)}"
                    PlanPhase.RUNNING -> "W trakcie. Koniec ${date(end)}"
                    PlanPhase.FINISHED ->
                        "Zakończona. Zostanie tu jeszcze ${PlanLifecycle.daysUntilRemoval(end, today)} dni, potem trafi do historii. Wybierz nową strategię w zakładce Propozycje."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            state.advice?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = if (state.adviceIsBetter) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PanelLegCard(index: Int, total: Int, leg: PlanLeg, locked: Boolean, isNext: Boolean, waitForPrevious: Boolean, vm: MainViewModel, onOpenOffer: (String) -> Unit) {
    var expanded by remember(leg.key) { mutableStateOf(isNext) }
    val uri = LocalUriHandler.current
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Krok ${index + 1} z $total: ${leg.bank}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                when {
                    locked -> Chip("zawarta", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    isNext -> Chip("do założenia", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                    else -> Chip("kolejna", MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (leg.product.isNotBlank()) Text(leg.product, style = MaterialTheme.typography.bodyMedium)
            DetailLine("Kwota", money(leg.amount))
            if (leg.rate.isNotBlank()) DetailLine("Oprocentowanie", leg.rate + " w skali roku, stałe")
            if (leg.term.isNotBlank()) DetailLine("Okres", leg.term)
            DetailLine("Założenie", date(leg.start))
            DetailLine("Środki dostępne", date(leg.availableDate))
            DetailLine("Wypłata po podatku", money(leg.payout))
            val conditions = leg.conditions.mapNotNull { labelText[it] }
            if (conditions.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    conditions.forEach { Chip(it, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            if (!locked) {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Ukryj instrukcję" else "Pokaż instrukcję: jak założyć") }
                if (expanded) {
                    val steps = HowTo.steps(
                        bank = leg.bank, product = leg.product.ifBlank { "lokata" }, amount = money(leg.amount), rate = leg.rate.ifBlank { "z oferty" },
                        term = leg.term.ifBlank { "z oferty" }, startText = date(leg.start), conditions = leg.conditions,
                        waitForPrevious = waitForPrevious && !isNext, hasUrl = leg.url != null,
                    )
                    steps.forEachIndexed { i, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${i + 1}.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(step, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                Text("Lokata zapisana jako zawarta. Przypomnę Ci przed jej końcem.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                leg.url?.let { u -> OutlinedButton(onClick = { runCatching { uri.openUri(u) } }, modifier = Modifier.weight(1f)) { Text("Otwórz stronę oferty") } }
                TextButton(onClick = { onOpenOffer(leg.offerId) }, modifier = Modifier.weight(1f)) { Text("Szczegóły oferty") }
            }
            if (isNext) {
                Button(onClick = { vm.lockPlanLeg(leg) }, modifier = Modifier.fillMaxWidth()) { Text("Zawarłem tę lokatę") }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HistoryCard(h: HistoryEntity, names: Names) {
    val banks = PlanJson.decode(h.planJson).map { it.bank }.ifEmpty { h.description.split(" → ").map { names.bank(it) } }.joinToString(" → ")
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(banks, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Chip(h.status.lowercase(), MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${date(LocalDate.parse(h.start))} → ${date(LocalDate.parse(h.end))} · kwota ${money(BigDecimal(h.capital))}", style = MaterialTheme.typography.bodySmall)
            Text("Plan: ${money(BigDecimal(h.plannedValue))}" + (h.actualValue?.let { " · zapisana wypłata ostatniej lokaty: ${money(BigDecimal(it))}" } ?: ""), style = MaterialTheme.typography.bodySmall)
            Text("Przeniesiona do historii ${date(LocalDate.parse(h.archivedAt))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
