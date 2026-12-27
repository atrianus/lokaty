package pl.piggo.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pl.lokaty.engine.MascotMood
import pl.lokaty.engine.MascotModeler
import pl.piggo.app.R

/** Czy telefon ma teraz internet. Reaguje na żywo (np. tryb samolotowy), bez ponownego uruchamiania aplikacji. */
@Composable
internal fun rememberDeviceOnline(): Boolean {
    val context = LocalContext.current
    val cm = remember { context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
    var online by remember {
        mutableStateOf(cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true)
    }
    DisposableEffect(cm) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = cm.activeNetwork != null }
            override fun onUnavailable() { online = false }
        }
        cm.registerDefaultNetworkCallback(callback)
        onDispose { cm.unregisterNetworkCallback(callback) }
    }
    return online
}

/**
 * Maskotka Piggo reaguje na stan aplikacji: śpi (z kalendarzem), gdy nie ma wybranej strategii albo brak internetu;
 * jest aktywna z roślinką z monet, gdy strategia jest wybrana; sama aktywna, gdy aplikacja liczy.
 */
@Composable
internal fun Mascot(state: UiState, height: Dp = 110.dp) {
    val online = rememberDeviceOnline()
    val mood = MascotModeler.mood(hasStrategy = state.decision != null, online = online, loading = state.loading)
    val caption = when {
        state.loading -> "Piggo liczy…"
        !online -> "Piggo śpi: brak internetu. Pokazuję zapisane oferty."
        state.decision == null -> "Piggo śpi i czeka, aż wybierzesz strategię."
        else -> "Piggo pilnuje Twojej strategii. Twoje pieniądze rosną."
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (mood) {
            MascotMood.SLEEPING -> Image(painterResource(R.drawable.mascot_sleeping), contentDescription = "Piggo śpi", modifier = Modifier.height(height))
            MascotMood.ACTIVE -> Image(painterResource(R.drawable.mascot_happy), contentDescription = "Piggo", modifier = Modifier.height(height))
            MascotMood.GROWING -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                Image(painterResource(R.drawable.mascot_happy), contentDescription = "Piggo", modifier = Modifier.height(height))
                Image(painterResource(R.drawable.mascot_growth), contentDescription = "Roślinka z monet", modifier = Modifier.height(height * 0.9f))
            }
        }
        Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** Tytuł ekranu głównego: „Cel: wakacje” (nazwa celu wpisana przez użytkownika), a bez celu ogólny. */
internal fun goalTitle(state: UiState): String {
    val hasGoal = state.settings.goalAmount.toBigDecimalOrNull()?.signum() == 1
    val name = state.settings.goalName.trim()
    return if (hasGoal && name.isNotEmpty()) "Cel: $name" else "Twoje oszczędności"
}

@Composable
internal fun piggoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = Color.Transparent,
)

/** Pole formularza: pogrubiona etykieta nad białym zaokrąglonym polem i krótka podpowiedź pod nim. */
@Composable
internal fun FormField(label: String, value: String, onChange: (String) -> Unit, hint: String, keyboardOptions: KeyboardOptions = KeyboardOptions.Default) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value, onChange, singleLine = true, keyboardOptions = keyboardOptions, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp), colors = piggoFieldColors(),
        )
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Oprocentowanie jako ciemnozielona plakietka z białym tekstem. */
@Composable
internal fun RateBadge(text: String) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
