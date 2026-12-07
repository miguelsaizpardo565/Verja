package com.saizpardo.verja

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri

class MainActivity : AppCompatActivity() {

    private val overlayPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (Settings.canDrawOverlays(this)) {
                startFloatingServiceAndFinish()
            } else {
                Toast.makeText(
                    this,
                    "Permiso de mostrar sobre otras apps necesario",
                    Toast.LENGTH_SHORT
                ).show()
                finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ensureOverlayAndStartService()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ensureOverlayAndStartService()
    }

    private fun ensureOverlayAndStartService() {
        if (Settings.canDrawOverlays(this)) {
            startFloatingServiceAndFinish()
        } else {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                "package:$packageName".toUri()
            )
            overlayPermissionLauncher.launch(intent)
        }
    }

    private fun startFloatingServiceAndFinish() {
        startService(Intent(this, FloatingButtonService::class.java))
        finish()
    }
}