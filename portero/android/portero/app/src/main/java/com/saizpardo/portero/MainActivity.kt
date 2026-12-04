package com.saizpardo.portero

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

private const val TOPIC: String = "portero_llamada"
private const val ACTION_COLOR = 0xFFFF5252.toInt()
private const val OK_COLOR = 0xFF66BB6A.toInt()

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private var isTopicSubscribed: Boolean? = null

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
            if (!AccessibilityHelper.isServiceEnabled(this, TapoAutoClickService::class.java)) {
                AccessibilityHelper.openSettings(this)
            } else {
                updateStatusText()
            }
        }
        findViewById<Button?>(R.id.btnOpenTapoVerja)?.setOnClickListener {
            TapoVerjaLauncher.launchTapoAndVerja(this)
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
        val issues = mutableListOf<Pair<String, String>>()

        if (isTopicSubscribed != true) {
            val reason = if (isTopicSubscribed == false) {
                "Sin suscripción a $TOPIC"
            } else {
                "Suscripción a $TOPIC pendiente"
            }
            issues.add(reason to "Pulsa \"Resuscribir aviso FCM\"")
        }

        val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        } else {
            true
        }
        if (!canFullScreen) {
            issues.add(
                "Pantalla completa desactivada" to "Actívala en Ajustes de la aplicación"
            )
        }

        val a11yEnabled = AccessibilityHelper.isServiceEnabled(this, TapoAutoClickService::class.java)
        if (!a11yEnabled) {
            issues.add(
                "Accesibilidad desactivada" to "Pulsa \"Ajustes de accesibilidad\" y activa el servicio"
            )
        }

        if (issues.isEmpty()) {
            val okText = SpannableStringBuilder("Estado correcto").apply {
                setSpan(
                    ForegroundColorSpan(OK_COLOR),
                    0,
                    length,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            tvStatus.text = okText
            return
        }

        val builder = SpannableStringBuilder()
        issues.forEachIndexed { index, (problem, action) ->
            if (index > 0) {
                builder.append("\n")
            }
            builder.append("$problem -> ")

            val actionStart = builder.length
            builder.append(action)
            val actionEnd = builder.length

            builder.setSpan(
                ForegroundColorSpan(ACTION_COLOR),
                actionStart,
                actionEnd,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.setSpan(
                StyleSpan(Typeface.BOLD),
                actionStart,
                actionEnd,
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        tvStatus.text = builder
    }

    private fun subscribeToCallTopic() {
        isTopicSubscribed = null
        updateStatusText()
        FirebaseMessaging.getInstance().subscribeToTopic(TOPIC)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    Log.d("PorteroMain", "Suscrito a $TOPIC")
                    isTopicSubscribed = true
                } else {
                    Log.e("PorteroMain", "Error al suscribir", task.exception)
                    isTopicSubscribed = false
                }
                updateStatusText()
            }
    }
}