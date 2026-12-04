package com.saizpardo.portero

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

private const val TOPIC: String = "portero_llamada"

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Log.w("PorteroMain", "Permiso POST_NOTIFICATIONS no concedido")
            }
            subscribeToCallTopic()
            checkFullScreenIntentPermission()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }

        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        findViewById<Button>(R.id.btnResubscribe).setOnClickListener {
            subscribeToCallTopic()
        }
        findViewById<Button?>(R.id.btnAccessibility)?.setOnClickListener {
            if (!isAccessibilityServiceEnabled(this, TapoAutoClickService::class.java)) {
                openAccessibilitySettings(this)
            } else {
                updateStatusText()
            }
        }

        requestNotificationsIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        updateStatusText()
    }

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (granted) {
                subscribeToCallTopic()
                checkFullScreenIntentPermission()
            } else {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            subscribeToCallTopic()
        }
    }

    private fun checkFullScreenIntentPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.canUseFullScreenIntent()) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        }
        updateStatusText()
    }

    private fun updateStatusText() {
        val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }
        val fsiState = if (canFullScreen) "activo" else "revisar en Ajustes"

        val a11yEnabled = isAccessibilityServiceEnabled(this, TapoAutoClickService::class.java)
        val a11yState = if (a11yEnabled) "activo" else "desactivado"

        tvStatus.text = "Topic: $TOPIC | Pantalla completa: $fsiState | Accesibilidad: $a11yState"
    }

    private fun isAccessibilityServiceEnabled(
        context: Context,
        serviceClass: Class<*>
    ): Boolean {
        val expectedComponent = ComponentName(context, serviceClass).flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        return enabledServices
            .split(':')
            .any { it.equals(expectedComponent, ignoreCase = true) }
    }

    private fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun subscribeToCallTopic() {
        tvStatus.text = "Suscribiendo a $TOPIC..."
        FirebaseMessaging.getInstance().subscribeToTopic(TOPIC)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    Log.d("PorteroMain", "Suscrito a $TOPIC")
                    updateStatusText()
                } else {
                    Log.e("PorteroMain", "Error al suscribir", task.exception)
                    tvStatus.text = "Error al suscribir a $TOPIC"
                }
            }
    }
}