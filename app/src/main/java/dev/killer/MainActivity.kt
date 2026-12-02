package dev.killer

import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import dev.killer.engine.SHIZUKU_REQUEST_CODE
import dev.killer.ui.KillerRoot
import dev.killer.ui.KillerViewModel
import dev.killer.ui.theme.KillerTheme
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    /**
     * Slice 12: Shizuku answers its permission request through this
     * listener (not through `onRequestPermissionsResult`). Registered here
     * so the result reaches the same ViewModel the screens use.
     */
    private val shizukuPermissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_REQUEST_CODE) {
                ViewModelProvider(this)[KillerViewModel::class.java]
                    .onShizukuPermissionResult(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        setContent {
            KillerTheme {
                KillerRoot()
            }
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        super.onDestroy()
    }
}
