package com.saizpardo.portero

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch

private const val TOPIC: String = "portero_llamada"
private const val ACTION_COLOR = 0xFFFF5252.toInt()
private const val OK_COLOR = 0xFF66BB6A.toInt()

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var rvCallVideos: RecyclerView
    private lateinit var tvCallsEmpty: TextView
    private lateinit var callsAdapter: CallVideosAdapter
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

        setupCallVideosList()
        requestNotificationsIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        updateStatusText()
        loadCallVideos()
    }

    private fun setupCallVideosList() {
        rvCallVideos = findViewById(R.id.rvCallVideos)
        tvCallsEmpty = findViewById(R.id.tvCallsEmpty)

        callsAdapter = CallVideosAdapter(
            onItemClick = { item ->
                val intent = Intent(this, VideoPlayerActivity::class.java).apply {
                    putExtra(VideoPlayerActivity.EXTRA_TITLE, item.displayLabel)
                    putExtra(VideoPlayerActivity.EXTRA_STREAM_URL, item.streamUrl)
                }
                startActivity(intent)
            },
            onDeleteClick = { item ->
                confirmAndDeleteCall(item)
            }
        )

        val layoutManager = LinearLayoutManager(this)
        rvCallVideos.layoutManager = layoutManager
        rvCallVideos.adapter = callsAdapter
        rvCallVideos.addItemDecoration(
            DividerItemDecoration(this, layoutManager.orientation)
        )

        findViewById<Button?>(R.id.btnRefreshCalls)?.setOnClickListener {
            loadCallVideos()
        }
    }

    private fun confirmAndDeleteCall(item: CallVideoItem) {
        AlertDialog.Builder(this)
            .setTitle("Borrar grabación")
            .setMessage("¿Seguro que quieres borrar \"${item.displayLabel}\" de Google Drive?")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Borrar") { _, _ ->
                deleteCallAndRefresh(item)
            }
            .show()
    }

    private fun deleteCallAndRefresh(item: CallVideoItem) {
        tvCallsEmpty.text = "Borrando vídeo..."
        tvCallsEmpty.visibility = android.view.View.VISIBLE

        lifecycleScope.launch {
            val result = DriveCallsRepository.deleteCallVideo( this@MainActivity, item.id )
            result.onSuccess {
                Toast.makeText(this@MainActivity, "Vídeo borrado", Toast.LENGTH_SHORT).show()
                loadCallVideos()
            }.onFailure { err ->
                Log.e("PorteroMain", "Error al borrar vídeo ${item.id}", err)
                Toast.makeText(
                    this@MainActivity,
                    "No se pudo borrar: ${err.localizedMessage ?: "sin detalle"}",
                    Toast.LENGTH_LONG
                ).show()
                loadCallVideos()
            }
        }
    }

    private fun loadCallVideos() {
        tvCallsEmpty.text = "Cargando llamadas..."
        tvCallsEmpty.visibility = android.view.View.VISIBLE

        lifecycleScope.launch {
            val result = DriveCallsRepository.fetchRecentCalls( this@MainActivity )
            result.onSuccess { list ->
                callsAdapter.submitList(list)
                if (list.isEmpty()) {
                    tvCallsEmpty.text = "No hay vídeos de llamadas en la carpeta"
                    tvCallsEmpty.visibility = android.view.View.VISIBLE
                } else {
                    tvCallsEmpty.visibility = android.view.View.GONE
                }
            }.onFailure { err ->
                Log.e("PorteroMain", "Error al cargar llamadas desde Drive", err)
                tvCallsEmpty.text = "Error al cargar llamadas: ${err.localizedMessage ?: "sin detalle"}"
                tvCallsEmpty.visibility = android.view.View.VISIBLE
            }
        }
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
            issues.add(reason to "Pulsa \"Resuscribir FCM\"")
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
                "Accesibilidad desactivada" to "Pulsa \"Accesibilidad\" y activa el servicio"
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