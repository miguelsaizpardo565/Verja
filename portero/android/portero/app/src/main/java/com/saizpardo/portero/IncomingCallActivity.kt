package com.saizpardo.portero

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class IncomingCallActivity : AppCompatActivity() {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenBehavior()

        when (intent?.action) {
            ACTION_ACCEPT -> {
                handleAccept(intent.getStringExtra("call_id").orEmpty())
                return
            }
            ACTION_DECLINE -> {
                handleDecline(intent.getStringExtra("call_id").orEmpty())
                return
            }
        }

        setContentView(R.layout.activity_incoming_call)

        val callerName = intent?.getStringExtra("caller") ?: "Llaman a portero de Cantueso"
        val callId = intent?.getStringExtra("call_id").orEmpty()

        findViewById<TextView>(R.id.tvCallerName).text = callerName
        findViewById<Button>(R.id.btnAccept).setOnClickListener {
            handleAccept(callId)
        }
        findViewById<Button>(R.id.btnDecline).setOnClickListener {
            handleDecline(callId)
        }

        startRingtoneAndVibration()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        when (intent.action) {
            ACTION_ACCEPT -> handleAccept(intent.getStringExtra("call_id").orEmpty())
            ACTION_DECLINE -> handleDecline(intent.getStringExtra("call_id").orEmpty())
        }
    }

    private fun configureLockScreenBehavior() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun startRingtoneAndVibration() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        } catch (_: Exception) {
        }

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        val pattern = longArrayOf(0, 800, 400, 800)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    private fun stopRingtoneAndVibration() {
        ringtone?.stop()
        ringtone = null
        vibrator?.cancel()
    }

    private fun dismissCallNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(PorteroFirebaseMessagingService.CALL_NOTIFICATION_ID)
    }

    private fun handleAccept(callId: String) {
        stopRingtoneAndVibration()
        dismissCallNotification()
        Toast.makeText(this, "Llamada aceptada ($callId)", Toast.LENGTH_SHORT).show()

        val appContext = applicationContext

        TapoCameraTrigger.arm()

        val tapoIntent = appContext.packageManager.getLaunchIntentForPackage("com.tplink.iot")
        if (tapoIntent != null) {
            tapoIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(tapoIntent)
        }

        Handler(Looper.getMainLooper()).postDelayed({
            val verjaIntent = Intent().apply {
                component = ComponentName(
                    "com.saizpardo.verja",
                    "com.saizpardo.verja.MainActivity"
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            try {
                appContext.startActivity(verjaIntent)
            } catch (_: Exception) {
            }
        }, 1200L)

        finish()
    }

    private fun handleDecline(callId: String) {
        stopRingtoneAndVibration()
        dismissCallNotification()
        Toast.makeText(this, "Llamada rechazada ($callId)", Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onDestroy() {
        stopRingtoneAndVibration()
        super.onDestroy()
    }

    companion object {
        const val ACTION_ACCEPT = "com.saizpardo.portero.ACTION_ACCEPT"
        const val ACTION_DECLINE = "com.saizpardo.portero.ACTION_DECLINE"
    }
}