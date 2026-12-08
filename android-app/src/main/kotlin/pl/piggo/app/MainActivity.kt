package pl.piggo.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.piggo.app.ui.MainViewModel
import pl.piggo.app.ui.PiggoTheme
import pl.piggo.app.ui.MainScreen

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val vm: MainViewModel = viewModel()
            val prefs by vm.state.collectAsState()
            PiggoTheme(prefs.prefs.theme) {
                Surface(color = MaterialTheme.colorScheme.background) { MainScreen(vm) }
            }
        }
    }
}
