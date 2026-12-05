package pl.lokaty.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.lokaty.app.ui.MainViewModel
import pl.lokaty.app.ui.LokatyTheme
import pl.lokaty.app.ui.MainScreen

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val vm: MainViewModel = viewModel()
            val prefs by vm.state.collectAsState()
            LokatyTheme(prefs.prefs.theme) {
                Surface { MainScreen(vm) }
            }
        }
    }
}
