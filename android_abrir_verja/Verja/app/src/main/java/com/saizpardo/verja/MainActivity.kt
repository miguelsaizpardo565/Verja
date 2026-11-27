package com.saizpardo.verja

import android.app.ComponentCaller
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Solicita permiso si no está concedido
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                "package:$packageName".toUri()
            )
            val startForResult = registerForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                fun onActivityResult(
                    requestCode: Int,
                    resultCode: Int,
                    data: Intent?,
                    caller: ComponentCaller
                ) = if (Settings.canDrawOverlays(this)) {
                    startService(Intent(this, FloatingButtonService::class.java))
                    finish()
                } else {
                    Toast.makeText(this, "Permiso necesario", Toast.LENGTH_SHORT).show()
                }
            }
            startForResult.launch(intent)
        } else {
            startService(Intent(this, FloatingButtonService::class.java))
            finish() // Cierra la activity
        }
    }
}
