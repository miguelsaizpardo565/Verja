package com.saizpardo.verja

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class FloatingButtonService : Service() {

    private lateinit var windowManager: WindowManager
    private var esMoviendo = false
    private lateinit var animatorSet: AnimatorSet
    private lateinit var miMqtt: MiMqtt // Instancia de nuestra clase MQTT

    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    companion object {
        const val MSG_PUERTA_ABIERTA = 0
        const val MSG_ABRIDOR_NO_FUNCIONA = 1
        private lateinit var floatingButton: ImageView

        val uiHandler = object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                when (msg.what) {
                    MSG_PUERTA_ABIERTA -> {
                        Toast.makeText(
                            floatingButton.context,
                            "¡Puerta abierta!",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    MSG_ABRIDOR_NO_FUNCIONA -> {
                        Toast.makeText(
                            floatingButton.context,
                            "Error: " + msg.obj,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                super.handleMessage(msg)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        floatingButton = ImageView(this).apply {
            setImageResource(R.drawable.llave)
            setColorFilter(Color.GREEN)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = 100
            y = 300
        }

        // Inicializar el cliente MQTT y enlazar sus callbacks con el uiHandler del servicio
        miMqtt = MiMqtt(
            onPuertaAbierta = { uiHandler.sendEmptyMessage(MSG_PUERTA_ABIERTA) },
            onErrorComando = fun(msg:String) { uiHandler.sendMessage( Message.obtain().apply{
                what = MSG_ABRIDOR_NO_FUNCIONA
                obj = msg
            })}
        )

        scheduler.scheduleWithFixedDelay({
            miMqtt.reconectaMqtt()
        }, 60, 600, TimeUnit.SECONDS)

        // Acción al pulsar el botón flotante
        floatingButton.setOnClickListener {
            animatorSet.start()
            miMqtt.publishOpenCommand() // Sustituye a la llamada antigua de Post().doSet()
        }

        floatingButton.setOnLongClickListener {
            animatorSet.start()
            miMqtt.publishOpenCommand() // Sustituye a la llamada antigua de Post().doSet()
//            stopSelf()
            true
        }

        windowManager.addView(floatingButton, params)

        // Configuración de animaciones...
        val pvhX = PropertyValuesHolder.ofFloat("scaleX", 0.9f)
        val pvhY = PropertyValuesHolder.ofFloat("scaleY", 0.9f)
        val scaleObjectAnimator = ObjectAnimator.ofPropertyValuesHolder(floatingButton, pvhX, pvhY).apply {
            repeatMode = ValueAnimator.REVERSE
            repeatCount = 1
        }

        val colorObjectAnimator = ObjectAnimator.ofArgb(floatingButton, "colorFilter", Color.GREEN, Color.RED).apply {
            repeatMode = ValueAnimator.REVERSE
            repeatCount = 1
        }

        animatorSet = AnimatorSet().apply {
            playTogether(scaleObjectAnimator, colorObjectAnimator)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        miMqtt.disconnect() // Desconectar MQTT al destruir el servicio
        windowManager.removeView(floatingButton)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}