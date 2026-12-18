package com.amy.app

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.amy.app.data.AuthState
import com.amy.app.data.Session
import kotlinx.coroutines.launch
import com.amy.app.ui.AmyNavHost
import com.amy.app.ui.theme.AmyTheme

class MainActivity : ComponentActivity() {
    /** Android 17+: the phone asks before an app talks to computers on the local network (here, the Amy API on the Mac). */
    private val askLocalNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Now the API can be reached: load the signed-in person again.
        if (granted && Session.state.value == AuthState.Error) lifecycleScope.launch { Session.loadProfile() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(this, LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        ) {
            askLocalNetwork.launch(LOCAL_NETWORK)
        }
        setContent {
            AmyTheme { AmyNavHost() }
        }
    }

    private companion object {
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
