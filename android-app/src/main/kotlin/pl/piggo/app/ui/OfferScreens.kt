package pl.piggo.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.lokaty.engine.DayCount
import pl.lokaty.engine.InterestType
import pl.lokaty.engine.Offer
import pl.lokaty.engine.OfferRef
import pl.lokaty.engine.Treatment
import pl.lokaty.engine.YesNoUnknown
import java.time.LocalDate

/** Nazwy brakujących pól (z pola `missing` migawki) po polsku. */
private val missingText = mapOf(
    "day_count_rule" to "zasada liczenia dni w roku",
    "early_termination" to "zasady zerwania lokaty",
    "early_termination_terms" to "zasady zerwania lokaty",
    "amount_min" to "dolny limit kwoty",
    "amount_max" to "górny limit kwoty",
    "valid_until" to "data końca oferty",
    "new_funds_definition" to "definicja nowych środków",
)

private fun isEligibilityNote(note: String) = note.startsWith("Kwalifikowalność", ignoreCase = true)

private fun earlyText(o: Offer): String = when {
    o.earlyAllowed == YesNoUnknown.NO -> "Bank nie dopuszcza zerwania lokaty."
    o.earlyAllowed == YesNoUnknown.YES && o.earlyTreatment == Treatment.LOSE_ALL -> "Zerwanie możliwe, ale odsetki są tracone."
    o.earlyAllowed == YesNoUnknown.YES && o.earlyTreatment == Treatment.PROPORTIONAL -> "Zerwanie możliwe, odsetki proporcjonalne."
    else -> "Zasady zerwania nieznane albo zależne od banku. Sprawdź w regulaminie."
}

private fun dayCountText(d: DayCount) = when (d) {
    DayCount.ACTUAL_365 -> "rzeczywista liczba dni, rok 365 dni"
    DayCount.ACTUAL_ACTUAL -> "rzeczywista liczba dni, rok 365 lub 366 dni"
    DayCount.UNKNOWN -> "nieznana (aplikacja zakłada rok 365 dni)"
}

private fun interestTypeText(t: InterestType) = when (t) {
    InterestType.AT_MATURITY -> "na koniec okresu"
    InterestType.CAPITALIZED -> "z kapitalizacją"
    InterestType.PAID_OUT -> "wypłacane w trakcie okresu"
    InterestType.PROGRESSIVE -> "progresywne (nieobsługiwane)"
    InterestType.OTHER -> "inne (nieobsługiwane)"
    InterestType.UNKNOWN -> "nieznane"
}

private fun amountText(o: Offer): String = when {
    o.amountMin != null && o.amountMax != null -> "od ${money(o.amountMin!!)} do ${money(o.amountMax!!)}"
    o.amountMin != null -> "od ${money(o.amountMin!!)}"
    o.amountMax != null -> "do ${money(o.amountMax!!)}"
    else -> "limity nie są podane"
}

private fun validityText(o: OfferRef): String =
    "od ${date(o.validFrom)} " + (o.validUntil?.let { "do ${date(it)}" } ?: "(data końca nieznana)")

private fun verifiedText(iso: String?): String =
    iso?.let { runCatching { date(LocalDate.parse(it.take(10))) }.getOrDefault(it) } ?: "brak"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OffersTab(state: UiState, names: Names, onOpen: (String) -> Unit) {
    val offers = (state.snapshot?.offers ?: emptyList()).sortedWith(compareBy<OfferRef>({ names.bank(it.id) }, { it.title }))
    val scheme = MaterialTheme.colorScheme
    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Oferty", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
        item {
            Text(
                "Oferty: ${offers.size}, wykluczone przez Ciebie: ${offers.count { it.id in state.excluded }}. " +
                    "Dotknij oferty, żeby zobaczyć warunki albo wykluczyć ją ze strategii.",
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
            )
        }
        if (offers.isEmpty()) item { InfoCard("Brak ofert do pokazania. Pobierz oferty w zakładce Dane.") }
        items(offers, key = { it.id }) { o ->
            val isExcluded = o.id in state.excluded
            Card(
                Modifier.fillMaxWidth().clickable { onOpen(o.id) },
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(names.bank(o.id), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariant)
                            Text(
                                listOf(names.product(o.id), term(o.offer.termValue, o.offer.termUnit)).joinToString(" · "),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            )
                            Text("Kwota: ${amountText(o.offer)}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                        RateBadge(percent(o.offer.rateAnnual))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isExcluded) Chip("wykluczona", scheme.errorContainer, scheme.onErrorContainer)
                        if (o.notes.any(::isEligibilityNote)) Chip("kwalifikowalność: sprawdź", scheme.tertiaryContainer, scheme.onTertiaryContainer)
                        o.labels.filter { it in setOf("new_customers_only", "new_funds_only", "account_required", "partial_data") }
                            .forEach { Chip(labelText[it] ?: it, scheme.background, scheme.primary) }
                    }
                    Text("Zobacz warunki →", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = scheme.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OfferDetailScreen(offer: OfferRef, bankName: String, excluded: Boolean, onToggleExcluded: () -> Unit, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    val o = offer.offer
    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { TextButton(onClick = onBack) { Text("← Wróć") } }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(bankName, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                Text(offer.title.ifBlank { offer.id }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }
        if (excluded) item { InfoCard("Wykluczyłeś tę ofertę: nie występuje w proponowanych strategiach. Zawarte już lokaty zostają.", warning = true) }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Fact("Oprocentowanie w skali roku", percent(o.rateAnnual))
                    Fact("Okres", term(o.termValue, o.termUnit))
                    Fact("Kwota lokaty", amountText(o))
                    Fact("Oferta obowiązuje", validityText(offer))
                    Fact("Odsetki", interestTypeText(o.interestType))
                    Fact("Liczenie dni", dayCountText(o.dayCount))
                    Fact("Zerwanie lokaty", earlyText(o))
                    Fact("Stawka sprawdzona", verifiedText(offer.lastVerifiedAt))
                }
            }
        }
        val conditions = offer.labels.filter { it in setOf("new_customers_only", "new_funds_only", "account_required") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Warunki i kwalifikowalność", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    conditions.forEach { Chip(labelText[it] ?: it, scheme.tertiaryContainer, scheme.onTertiaryContainer) }
                    when (offer.oneTimeOnly) {
                        YesNoUnknown.YES -> Chip("jedna lokata na klienta", scheme.tertiaryContainer, scheme.onTertiaryContainer)
                        YesNoUnknown.UNKNOWN -> Chip(labelText["one_time_unknown"] ?: "oferta jednorazowa? do sprawdzenia", scheme.background, scheme.onSurfaceVariant)
                        YesNoUnknown.NO -> {}
                    }
                    if (conditions.isEmpty() && offer.oneTimeOnly == YesNoUnknown.NO) Text("Brak szczególnych ograniczeń w danych banku.", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "Kwalifikowalność (np. wiek, status klienta, nowe środki) to tylko informacja: aplikacja jej nie sprawdza " +
                        "i nie blokuje przez nią obliczeń. Sprawdź warunki w banku.",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
            }
        }
        if (offer.notes.isNotEmpty()) {
            item { Text("Uwagi z oferty", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            items(offer.notes) { note ->
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isEligibilityNote(note)) scheme.tertiaryContainer else scheme.surfaceVariant,
                        contentColor = if (isEligibilityNote(note)) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                    ),
                ) { Text(note, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium) }
            }
        }
        if (offer.missing.isNotEmpty() || offer.labels.contains("partial_data")) {
            item {
                InfoCard(
                    "Dane niepełne" + (if (offer.missing.isNotEmpty()) ": brakuje " + offer.missing.joinToString(", ") { missingText[it] ?: it } + "." else ".") +
                        " Wyniki dla tej oferty są przybliżone.",
                    warning = true,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                offer.sourceUrl?.let { url ->
                    OutlinedButton(onClick = { uriHandler.openUri(url) }, modifier = Modifier.fillMaxWidth()) { Text("Warunki w banku") }
                }
                if (excluded) {
                    Button(onClick = onToggleExcluded, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Przywróć ofertę do strategii") }
                } else {
                    OutlinedButton(onClick = onToggleExcluded, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Wyklucz ofertę ze strategii") }
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.width(132.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}
