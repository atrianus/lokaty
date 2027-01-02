package pl.piggo.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.piggo.app.R
import pl.piggo.app.data.SnapshotSource
import pl.piggo.app.data.ThemeMode
import pl.lokaty.engine.BreakOption
import pl.lokaty.engine.Confidence
import pl.lokaty.engine.Freshness
import pl.lokaty.engine.LockedLeg
import pl.lokaty.engine.OfferRef
import pl.lokaty.engine.Snapshot
import pl.lokaty.engine.Strategy
import java.math.BigDecimal
import java.time.LocalDate

internal val labelText = mapOf(
    "new_customers_only" to "tylko nowi klienci",
    "new_funds_only" to "tylko nowe środki",
    "account_required" to "wymaga konta",
    "partial_data" to "niepełne dane o ofercie",
    "offer_expired" to "oferta wygasła",
    "offer_without_end_date" to "brak daty końca oferty",
    "day_count_assumed" to "założona liczba dni w roku",
    "tax_timing_assumed" to "założony moment podatku",
    "rounding_default" to "domyślne zaokrąglanie",
    "payout_period_assumed" to "założona wypłata odsetek",
    "one_time_unknown" to "oferta jednorazowa? do sprawdzenia",
    "interest_type_unsupported" to "typ odsetków nieobsługiwany",
    "early_termination_unknown" to "zasady zerwania nieznane",
    "rate_on_break_assumed" to "założona stawka przy zerwaniu",
)

private fun confidenceText(c: Confidence) = when (c) {
    Confidence.EXACT -> "dokładny"
    Confidence.APPROXIMATE -> "przybliżony"
    Confidence.UNVERIFIED -> "niezweryfikowany"
}

/** Nazwy banków i ofert do wyświetlania (zwykła mapa po identyfikatorach z migawki). */
internal class Names(snapshot: Snapshot?) {
    private val offers: Map<String, OfferRef> = snapshot?.offers?.associateBy { it.id } ?: emptyMap()
    private val banks: Map<String, String> = snapshot?.banks?.associate { it.id to it.name } ?: emptyMap()
    fun offer(id: String): OfferRef? = offers[id]
    fun bank(id: String): String = offers[id]?.let { banks[it.bankId] } ?: id.substringBefore('/')
    fun product(id: String): String = offers[id]?.title?.takeIf { it.isNotBlank() } ?: id
    fun details(id: String): String = offers[id]?.let { o ->
        listOfNotNull(percent(o.offer.rateAnnual), term(o.offer.termValue, o.offer.termUnit)).joinToString(" · ")
    } ?: ""
}

internal const val TAB_PANEL = 0
internal const val TAB_PROPOSALS = 1
internal const val TAB_OFFERS = 2
internal const val TAB_PLAN = 3
internal const val TAB_OPTIONS = 4


private const val PRIVACY_POLICY_URL = "https://atrianus.github.io/lokaty/prywatnosc.html"

@Composable
fun MainScreen(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsState()

    // -1: jeszcze nie wybrano. Ekran startowy to panel „Strategia”, gdy jest wybrana strategia, a inaczej propozycje.
    var tabChoice by remember { mutableIntStateOf(-1) }
    val tab = if (tabChoice >= 0) tabChoice else if (state.decision != null) TAB_PANEL else TAB_PROPOSALS

    // Najpierw deklarujemy stan szczegółów, a potem funkcję, która z niego korzysta.
    var detailId by remember { mutableStateOf<String?>(null) }
    fun go(t: Int) { tabChoice = t; detailId = null }

    val names = remember(state.snapshot) { Names(state.snapshot) }
    val detail = detailId?.let { names.offer(it) }

    // Przycisk „wstecz” zamyka ekran szczegółów zamiast wychodzić z aplikacji.
    BackHandler(enabled = detail != null) { detailId = null }

    // Pierwsze uruchomienie: najpierw wprowadzenie i dane planu, dopiero potem aplikacja (ekran startowy: Strategie).
    if (!state.prefs.onboarded) {
        OnboardingScreen(state, vm::completeOnboarding)
        return
    }
    // Dopóki nie wczytano danych, nie wiadomo, czy jest wybrana strategia: pokazujemy chwilowy ekran ładowania zamiast przeskoku.
    if (tabChoice < 0 && state.snapshot == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.mascot_happy), contentDescription = null, modifier = Modifier.size(120.dp))
        }
        return
    }
    val navColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(selected = tab == TAB_PANEL, onClick = { go(TAB_PANEL) }, label = { Text("Strategia", maxLines = 1) }, colors = navColors,
                    icon = { Icon(painterResource(R.drawable.ic_tab_panel), contentDescription = null) })
                NavigationBarItem(selected = tab == TAB_PROPOSALS, onClick = { go(TAB_PROPOSALS) }, label = { Text("Pomysły", maxLines = 1) }, colors = navColors,
                    icon = { Icon(painterResource(R.drawable.ic_tab_strategies), contentDescription = null) })
                NavigationBarItem(selected = tab == TAB_OFFERS, onClick = { go(TAB_OFFERS) }, label = { Text("Oferty", maxLines = 1) }, colors = navColors,
                    icon = { Icon(painterResource(R.drawable.ic_tab_offers), contentDescription = null) })
                NavigationBarItem(selected = tab == TAB_PLAN, onClick = { go(TAB_PLAN) }, label = { Text("Mój plan", maxLines = 1) }, colors = navColors,
                    icon = { Icon(painterResource(R.drawable.ic_tab_settings), contentDescription = null) })
                NavigationBarItem(selected = tab == TAB_OPTIONS, onClick = { go(TAB_OPTIONS) }, label = { Text("Opcje", maxLines = 1) }, colors = navColors,
                    icon = { Icon(painterResource(R.drawable.ic_tab_options), contentDescription = null) })
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxWidth()) {
            state.notice?.let { NoticeBar(it, vm::dismissNotice) }
            if (detail != null) {
                OfferDetailScreen(
                    offer = detail, bankName = names.bank(detail.id), excluded = detail.id in state.excluded,
                    onToggleExcluded = { vm.toggleExcluded(detail.id) }, onBack = { detailId = null },
                )
            } else {
                when (tab) {
                    TAB_PANEL -> StrategyPanelTab(state, names, vm, onFindStrategy = { go(TAB_PROPOSALS) }) { id -> if (names.offer(id) != null) detailId = id }
                    TAB_PROPOSALS -> StrategiesTab(state, names, vm, onChosen = { go(TAB_PANEL) }, onShowPanel = { go(TAB_PANEL) }) { id -> if (names.offer(id) != null) detailId = id }
                    TAB_OFFERS -> OffersTab(state, names) { id -> if (names.offer(id) != null) detailId = id }
                    TAB_PLAN -> PlanTab(state) { a, b, c, d, e -> vm.saveSettings(a, b, c, d, e) { go(TAB_PROPOSALS) } }  // po udanym zapisie przenosimy do przeliczonych strategii
                    else -> OptionsTab(state, vm)
                }
            }
        }
    }
}

@Composable
private fun NoticeBar(text: String, onDismiss: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    }
}

@Composable
private fun StrategiesTab(state: UiState, names: Names, vm: MainViewModel, onChosen: () -> Unit, onShowPanel: () -> Unit, onOpenOffer: (String) -> Unit) {
    val result = state.result
    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text("Piggo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(goalTitle(state), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Niech Twoje pieniądze pracują", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Mascot(state) }
        item { GoalCard(state) }
        if (state.source == SnapshotSource.SAMPLE) {
            item { InfoCard("Dane przykładowe: banki i oferty są wymyślone. Prawdziwe oferty pojawią się po uruchomieniu publikacji ofert.", warning = true) }
        }
        state.snapshotNote?.let { n -> item { Text(n, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        item {
            Button(onClick = vm::refresh, enabled = !state.loading, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (state.loading) "Liczę…" else "Sprawdź strategię teraz")
            }
        }
        state.decision?.let { d ->
            item {
                Card(
                    Modifier.fillMaxWidth().clickable(onClick = onShowPanel),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Masz wybraną strategię: ${money(BigDecimal(d.finalValue))}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        state.advice?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = if (state.adviceIsBetter) FontWeight.SemiBold else FontWeight.Normal)
                        }
                        Text("Dotknij, żeby zobaczyć szczegóły i kroki w zakładce Strategia.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (state.breakOptions.isNotEmpty()) {
            item { SectionTitle("Opcje ze zerwaniem", "Informacyjnie: aplikacja nie rekomenduje zerwania lokaty.") }
            items(state.breakOptions, key = { "brk-" + it.offerId }) { BreakCard(it, names) }
        }
        if (result != null) {
            item {
                SectionTitle(
                    "Strategie dopasowane do Twojego planu",
                    if (state.settings.capital.isNotBlank()) "Kwota ${money(BigDecimal(state.settings.capital))}, czas lokowania ${state.settings.horizonMonths} mies." else null,
                )
            }
            if (result.inHorizon.isEmpty()) {
                item { InfoCard("Brak strategii mieszczących się w Twoim czasie lokowania. Spróbuj wydłużyć czas w zakładce Mój plan albo sprawdź ponownie po pobraniu świeższych ofert.") }
            }
            items(result.inHorizon, key = { "in-" + it.fingerprint }) { s -> StrategyCard(s, state, names, vm, onChosen, onOpenOffer) }
            if (result.overHorizon.isNotEmpty()) {
                item { SectionTitle("Dłuższe niż Twój czas lokowania", "Dają więcej, ale kończą się później. Możesz je odrzucić; aplikacja to zapamięta.") }
                items(result.overHorizon, key = { "over-" + it.fingerprint }) { s -> StrategyCard(s, state, names, vm, onChosen, onOpenOffer) }
            }
            if (result.unverified.isNotEmpty()) {
                item {
                    Text(
                        "Pominięto ${result.unverified.size} strategii z niezweryfikowanych ofert; nie biorą udziału w rankingu.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

/** Cel oszczędzania: kremowa karta z kwotą celu i paskiem postępu liczonym z najlepszej strategii. Bez celu nic nie pokazuje. */
@Composable
internal fun GoalCard(state: UiState) {
    val goal = runCatching { BigDecimal(state.settings.goalAmount) }.getOrDefault(BigDecimal.ZERO)
    if (goal.signum() <= 0) return
    val capital = runCatching { BigDecimal(state.settings.capital) }.getOrDefault(BigDecimal.ZERO)
    val best = state.decision?.let { runCatching { BigDecimal(it.finalValue) }.getOrNull() } ?: state.result?.inHorizon?.firstOrNull()?.finalValue
    val shown = best ?: capital
    val progress = shown.divide(goal, 4, java.math.RoundingMode.DOWN).toFloat().coerceIn(0f, 1f)
    val percent = shown.multiply(BigDecimal(100)).divide(goal, 0, java.math.RoundingMode.DOWN).toInt()
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Twój cel", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
            Text(money(goal), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(12.dp), color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surface)
            Text(
                if (best == null) "Masz ${money(capital)} z ${money(goal)} ($percent% celu)."
                else "Po ${state.settings.horizonMonths} mies. najlepsza strategia da ${money(best)}. To $percent% celu.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (best != null && best < goal) {
                Text(
                    "Brakuje jeszcze ${money(goal.subtract(best))}. Pomoże większa kwota albo dłuższy czas lokowania (zakładka Mój plan).",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
internal fun SectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
internal fun InfoCard(text: String, warning: Boolean = false) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (warning) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (warning) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) { Text(text, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium) }
}

@Composable
internal fun Chip(text: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = container, contentColor = content) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun ConfidenceChip(c: Confidence) {
    val scheme = MaterialTheme.colorScheme
    when (c) {
        Confidence.EXACT -> Chip(confidenceText(c), scheme.primaryContainer, scheme.onPrimaryContainer)
        Confidence.APPROXIMATE -> Chip(confidenceText(c), scheme.tertiaryContainer, scheme.onTertiaryContainer)
        Confidence.UNVERIFIED -> Chip(confidenceText(c), scheme.errorContainer, scheme.onErrorContainer)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StrategyCard(s: Strategy, state: UiState, names: Names, vm: MainViewModel, onChosen: () -> Unit, onOpenOffer: (String) -> Unit) {
    val capital = BigDecimal(state.settings.capital)
    val isApproved = state.decision?.fingerprint == s.fingerprint
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Wartość na końcu", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ConfidenceChip(s.confidence)
            }
            Text(money(s.finalValue), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            val lockedPart = s.lockedLegs.size
            Text(
                "Zysk netto ${signedMoney(s.finalValue - (s.lockedLegs.firstOrNull()?.amount ?: capital))} · ${lockedPart + s.legs.size} " +
                    (if (lockedPart + s.legs.size == 1) "lokata" else "lokaty") + " · dostępne ${date(s.availableDate)}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
            )
            if (s.overHorizon) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                    Text(
                        "Kończy się później niż Twój czas lokowania o ${s.extraDays ?: "?"} dni; dodatkowy zysk względem najlepszej mieszczącej się w czasie: ${s.extraProfit?.let { signedMoney(it) } ?: "?"}.",
                        Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            val stale = remember(state.snapshot, s.fingerprint) {
                Freshness.staleOffers(state.snapshot?.offers ?: emptyList(), s.legs.map { it.offerId }, LocalDate.now())
            }
            if (stale.isNotEmpty()) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                    Text(
                        "Stawki nie były potwierdzane od ponad ${Freshness.STALE_DAYS} dni: ${stale.joinToString(", ") { names.bank(it.id) }}. Sprawdź je w banku przed założeniem lokaty.",
                        Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Column {
                s.lockedLegs.forEach { l -> LockedRow(l, names, onOpenOffer) }
                s.legs.forEachIndexed { i, leg ->
                    TimelineRow(
                        title = names.bank(leg.offerId),
                        subtitle = listOf(names.product(leg.offerId), names.details(leg.offerId)).filter { it.isNotBlank() }.joinToString(" · "),
                        info = "${date(leg.start)} → ${date(leg.result.maturityDate)} · odsetki netto ${signedMoney(leg.result.interestNet)}",
                        tag = null,
                        last = i == s.legs.lastIndex,
                        onClick = { onOpenOffer(leg.offerId) },
                    )
                }
            }
            Text("Dotknij lokaty, żeby zobaczyć jej szczegóły i warunki.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (s.labels.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.labels.forEach { Chip(labelText[it] ?: it, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            if (isApproved) {
                Text("To jest Twoja wybrana strategia.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            if (s.legs.isNotEmpty()) {
                Button(onClick = { vm.lockFirstLeg(s); onChosen() }, modifier = Modifier.fillMaxWidth()) { Text("Zawarłem pierwszą lokatę") }
                Text(
                    "Wskazówka: po założeniu lokaty w banku dotknij tego przycisku. Dzięki temu Piggo przypomni Ci, gdy lokata będzie się kończyć.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (!isApproved) {
                    OutlinedButton(onClick = { vm.approve(s); onChosen() }, modifier = Modifier.weight(1f)) { Text("Wybierz tę strategię") }
                }
                TextButton(onClick = { vm.reject(s) }, modifier = Modifier.weight(1f)) { Text("Odrzuć") }
            }
        }
    }
}

@Composable
private fun LockedRow(l: LockedLeg, names: Names, onOpenOffer: (String) -> Unit) {
    TimelineRow(
        title = names.bank(l.offerId),
        subtitle = listOf(names.product(l.offerId), names.details(l.offerId)).filter { it.isNotBlank() }.joinToString(" · "),
        info = "${date(l.start)} → dostępne ${date(l.availableDate)} · wypłata ${money(l.payout)}",
        tag = "zawarta",
        last = false,
        onClick = { onOpenOffer(l.offerId) },
    )
}

/** Wiersz osi czasu: kropka i linia po lewej, dane lokaty po prawej. */
@Composable
private fun TimelineRow(title: String, subtitle: String, info: String, tag: String?, last: Boolean, onClick: (() -> Unit)? = null) {
    Row(Modifier.height(IntrinsicSize.Min).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Column(Modifier.width(24.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 5.dp).size(12.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
            if (!last) {
                Box(Modifier.width(2.dp).weight(1f).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
            }
        }
        Column(Modifier.padding(start = 8.dp, bottom = if (last) 0.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                tag?.let { Chip(it, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) }
            }
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium)
            Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BreakCard(o: BreakOption, names: Names) {
    val uriHandler = LocalUriHandler.current
    val url = names.offer(o.offerId)?.sourceUrl
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Zerwanie: ${names.bank(o.offerId)}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                ConfidenceChip(if (o.variants.size > 1) Confidence.APPROXIMATE else o.confidence)
            }
            Text("Gdybyś zerwał lokatę ${date(o.breakDate)}:", style = MaterialTheme.typography.bodyMedium)
            o.variants.forEach { v ->
                val title = if (o.variants.size > 1) (if (v.optimistic) "Wariant optymistyczny (odsetki proporcjonalne)" else "Wariant ostrożny (odsetki utracone)") else "Wynik"
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.labelLarge)
                    Text("Wypłata ${money(v.payoutNow)}, dostępna ${date(v.availableDate)}.", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Wartość na końcu czasu lokowania: ${money(v.finalValue)} (${signedMoney(v.difference)} względem utrzymania lokaty).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (v.difference.signum() > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (o.labels.isNotEmpty()) Text(o.labels.joinToString(", ") { labelText[it] ?: it }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Sprawdź warunki zerwania w banku przed jakąkolwiek decyzją.", style = MaterialTheme.typography.bodySmall)
            if (url != null) TextButton(onClick = { uriHandler.openUri(url) }) { Text("Warunki w banku") }
        }
    }
}

@Composable
private fun PlanFields(state: UiState, initial: Boolean, buttonText: String, onSubmit: (String, String, String, String, String) -> Unit) {
    var capital by remember(if (initial) Unit else state.settings) { mutableStateOf(if (initial) "" else state.settings.capital) }
    var months by remember(if (initial) Unit else state.settings) { mutableStateOf(if (initial) "" else state.settings.horizonMonths.toString()) }
    var threshold by remember(if (initial) Unit else state.settings) { mutableStateOf(if (initial) "" else state.settings.thresholdPln) }
    var goalName by remember(if (initial) Unit else state.settings) { mutableStateOf(if (initial) "" else state.settings.goalName) }
    var goalAmount by remember(if (initial) Unit else state.settings) {
        mutableStateOf(if (initial || state.settings.goalAmount.toBigDecimalOrNull()?.signum() != 1) "" else state.settings.goalAmount)
    }
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    val ready = capital.isNotBlank() && months.isNotBlank() && threshold.isNotBlank()
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FormField("Kwota do ulokowania (zł)", capital, { capital = it }, "Pieniądze, które chcesz ulokować na lokatach. Od tej kwoty liczymy zysk.", decimal)
        FormField(
            "Na ile miesięcy odkładasz pieniądze", months, { months = it }, "Po ilu miesiącach chcesz znów mieć je do dyspozycji. Dłuższe strategie pokażemy osobno.",
            KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        FormField(
            "Powiadom mnie, gdy zyskam więcej o (zł)", threshold, { threshold = it },
            "Aplikacja sprawdza oferty codziennie i wyśle powiadomienie, gdy znajdzie strategię lepszą o co najmniej tyle. Mniejsze różnice zobaczysz w aplikacji.", decimal,
        )
        Text("Cel oszczędzania (opcjonalnie)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FormField("Na co oszczędzasz?", goalName, { goalName = it.take(60) }, "Np. wakacje, laptop, kaucja za mieszkanie.")
        FormField("Ile to kosztuje (zł)", goalAmount, { goalAmount = it }, "Pokażemy pasek postępu. Zostaw puste, jeśli nie masz celu.", decimal)
        state.settingsError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Button(onClick = { onSubmit(capital, threshold, months, goalName, goalAmount) }, enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(buttonText) }
    }
}

@Composable
private fun OnboardingScreen(state: UiState, onDone: (String, String, String, String, String) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Spacer(Modifier.height(24.dp)) }
        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.mascot_happy), contentDescription = null, modifier = Modifier.size(150.dp))
            }
        }
        item { Text("Cześć, jestem Piggo!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
        item {
            Text(
                "Aplikacja układa z aktualnych ofert polskich banków najlepszą kolejność lokat dla Twoich pieniędzy i powiadamia, gdy pojawi się lepsza. " +
                    "Nie zakłada lokat za Ciebie, a wszystkie dane zostają na tym telefonie.",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        item { SectionTitle("Zacznijmy od trzech informacji", "Wszystkie są potrzebne, żeby policzyć strategie. Zmienisz je później w zakładce Mój plan.") }
        item { PlanFields(state, initial = true, buttonText = "Zacznij", onSubmit = onDone) }
        item {
            Text(
                "Wyniki są przybliżone i nie są poradą finansową; przed założeniem lokaty sprawdź warunki w banku, w tym limit gwarancji BFG.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlanTab(state: UiState, onSave: (String, String, String, String, String) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Mój plan", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
        item { Text("Na tej podstawie aplikacja liczy strategie. Po zapisaniu przeliczy je od nowa.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { PlanFields(state, initial = false, buttonText = "Zapisz plan", onSubmit = onSave) }
        item {
            InfoCard("Limity wyszukiwania: do ${state.settings.maxLegs} lokat w strategii, ${state.settings.maxShown} pokazywane strategie, przerwa między lokatami do ${state.settings.maxGapDays} dni.")
        }
    }
}

@Composable
private fun SwitchRow(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun OptionCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun OptionsTab(state: UiState, vm: MainViewModel) {
    val context = LocalContext.current
    val prefs = state.prefs
    var confirmImport by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) vm.exportTo(uri) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importFrom(uri) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> vm.testNotification(granted) }
    val snap = state.snapshot
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?" }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Opcje", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
        item {
            OptionCard("Powiadomienia") {
                SwitchRow(
                    "Powiadamiaj o lepszej strategii",
                    "Raz na dobę aplikacja w tle sprawdza oferty. Po wyłączeniu nie pobiera ofert w tle i nie wysyła powiadomień.",
                    prefs.notificationsEnabled, vm::setNotificationsEnabled,
                )
                SwitchRow(
                    "Powiadamiaj o strategiach z kilku lokat",
                    "Wyłącz, jeśli chcesz dostawać powiadomienia tylko o strategiach z jednej lokaty. Strategie z kilku lokat nadal zobaczysz w aplikacji.",
                    prefs.multiLegNotify, vm::setMultiLegNotify,
                )
                SwitchRow(
                    "Przypominaj o końcu lokaty",
                    "Dostaniesz powiadomienie, gdy zawarta lokata zaraz się kończy i gdy czas założyć kolejną. Dotyczy lokat zapisanych w aplikacji jako zawarte.",
                    prefs.maturityReminders, vm::setMaturityReminders,
                )
                if (prefs.maturityReminders) {
                    Text("Przypomnij z wyprzedzeniem:", style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        listOf(1 to "1 dzień", 3 to "3 dni", 7 to "7 dni").forEach { (days, label) ->
                            RadioButton(selected = prefs.maturityDaysBefore == days, onClick = { vm.setMaturityDaysBefore(days) })
                            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clickable { vm.setMaturityDaysBefore(days) }.padding(end = 8.dp))
                        }
                    }
                }
                var thr by remember(state.settings.thresholdPln) { mutableStateOf(state.settings.thresholdPln) }
                OutlinedTextField(
                    thr, { thr = it }, label = { Text("Powiadom, gdy da się zyskać więcej o (zł)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp), colors = piggoFieldColors(),
                    supportingText = { Text("Różnice mniejsze niż ta kwota zobaczysz w aplikacji, ale bez powiadomienia.") },
                )
                Button(
                    onClick = { vm.saveSettings(state.settings.capital, thr, state.settings.horizonMonths.toString(), state.settings.goalName, state.settings.goalAmount) },
                    enabled = thr.isNotBlank() && thr != state.settings.thresholdPln, modifier = Modifier.fillMaxWidth(),
                ) { Text("Zapisz próg") }
                SwitchRow(
                    "Sprawdzaj tylko przez Wi‑Fi",
                    "Oszczędza transfer danych w sieci komórkowej. Dotyczy sprawdzania w tle.",
                    prefs.wifiOnly, vm::setWifiOnly,
                )
                FilledTonalButton(
                    onClick = {
                        val needsAsk = Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        if (needsAsk) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.testNotification(true)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Wyślij powiadomienie testowe") }
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Ustawienia powiadomień w systemie") }
            }
        }
        item {
            OptionCard("Wygląd") {
                listOf(ThemeMode.SYSTEM to "Jak w telefonie", ThemeMode.LIGHT to "Jasny", ThemeMode.DARK to "Ciemny").forEach { (mode, label) ->
                    Row(Modifier.fillMaxWidth().clickable { vm.setTheme(mode) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = prefs.theme == mode, onClick = { vm.setTheme(mode) })
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        item {
            OptionCard("Oferty lokat") {
                Text(
                    when (state.source) {
                        SnapshotSource.NETWORK -> "Źródło: pobrane z sieci."
                        SnapshotSource.CACHE -> "Źródło: zapisane wcześniej na telefonie (brak świeżego pobrania)."
                        SnapshotSource.SAMPLE -> "Źródło: dane przykładowe (wymyślone)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (snap != null) {
                    Text("Migawka z ${date(snap.date)}, rewizja ${snap.revision}.", style = MaterialTheme.typography.bodyMedium)
                    Text("Banki: ${snap.banks.size}, oferty: ${snap.offers.size}.", style = MaterialTheme.typography.bodyMedium)
                }
                state.snapshotNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                OutlinedButton(onClick = vm::refresh, enabled = !state.loading) { Text("Pobierz oferty teraz") }
            }
        }
        item {
            OptionCard("Twoje dane") {
                Text(
                    "Plan, zatwierdzona strategia, zawarte lokaty, odrzucone strategie i wykluczone oferty są tylko na tym telefonie. " +
                        "Kopia systemowa jest wyłączona, więc zapisz eksport do pliku, żeby nie stracić danych przy zmianie telefonu.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { exportLauncher.launch("lokaty-dane.json") }, modifier = Modifier.fillMaxWidth()) { Text("Eksportuj dane do pliku") }
                OutlinedButton(onClick = { confirmImport = true }, modifier = Modifier.fillMaxWidth()) { Text("Importuj dane z pliku") }
                TextButton(onClick = { confirmDelete = true }) { Text("Usuń wszystkie moje dane", color = MaterialTheme.colorScheme.error) }
            }
        }
        item {
            OptionCard("Pomoc i informacje") {
                TextButton(onClick = vm::showOnboardingAgain) { Text("Pokaż wprowadzenie jeszcze raz") }
                TextButton(onClick = {
                    // Brak przeglądarki nie może zamknąć aplikacji.
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))) }
                }) { Text("Polityka prywatności") }
                Text("Wersja aplikacji: $version", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Aplikacja liczy i porównuje oferty, ale nie jest doradcą ani nie zakłada lokat za Ciebie. Wyniki są przybliżone; " +
                        "przed założeniem lokaty sprawdź warunki w banku, w tym limit gwarancji BFG.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("Zastąpić wszystkie dane?") },
            text = { Text("Import usuwa obecny plan, strategię, zawarte lokaty, odrzucone strategie i wykluczone oferty, a wstawia dane z pliku. Jeśli plik jest niepoprawny, nic się nie zmieni.") },
            confirmButton = {
                TextButton(onClick = { confirmImport = false; importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Wybierz plik") }
            },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text("Anuluj") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć wszystkie dane?") },
            text = { Text("Zniknie plan, zatwierdzona strategia, zawarte lokaty, odrzucone strategie i wykluczone oferty. Tej operacji nie można cofnąć (chyba że masz eksport do pliku). Aplikacja wróci do wprowadzenia.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteAllData() }) { Text("Usuń") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } },
        )
    }
}
