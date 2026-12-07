package com.saizpardo.verja

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Service
import android.content.Context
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
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class FloatingButtonService : Service() {

    private lateinit var windowManager: WindowManager
    private var floatingButton: ImageView? = null
    private lateinit var animatorSet: AnimatorSet
    private lateinit var miMqtt: MiMqtt

    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    private lateinit var uiHandler: Handler

    companion object {
        const val MSG_PUERTA_ABIERTA = 0
        const val MSG_ABRIDOR_NO_FUNCIONA = 1
    }

    private class ServiceUiHandler(service: FloatingButtonService) : Handler(Looper.getMainLooper()) {
        private val serviceRef = WeakReference(service)

        override fun handleMessage(msg: Message) {
            val ctx: Context = serviceRef.get() ?: return
            when (msg.what) {
                MSG_PUERTA_ABIERTA -> {
                    Toast.makeText(ctx, "¡Puerta abierta!", Toast.LENGTH_LONG).show()
                }
                MSG_ABRIDOR_NO_FUNCIONA -> {
                    Toast.makeText(ctx, "Error: " + msg.obj, Toast.LENGTH_LONG).show()
                }
            }
            super.handleMessage(msg)
        }
    }

    override fun onCreate() {
        super.onCreate()

        uiHandler = ServiceUiHandler(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val button = ImageView(this).apply {
            setImageResource(R.drawable.llave)
            setColorFilter(Color.GREEN)
        }
        floatingButton = button

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = 100
            y = 300
        }

        miMqtt = MiMqtt(
            onPuertaAbierta = { uiHandler.sendEmptyMessage(MSG_PUERTA_ABIERTA) },
            onErrorComando = { msg ->
                uiHandler.sendMessage(
                    Message.obtain().apply {
                        what = MSG_ABRIDOR_NO_FUNCIONA
                        obj = msg
                    }
                )
            }
        )

        scheduler.scheduleWithFixedDelay({
            miMqtt.reconectaMqtt()
        }, 60, 600, TimeUnit.SECONDS)

        button.setOnClickListener {
            animatorSet.start()
            miMqtt.publishOpenCommand()
        }

        button.setOnLongClickListener {
            stopSelf();
            true
        }

        windowManager.addView(button, params)

        val pvhX = PropertyValuesHolder.ofFloat("scaleX", 0.9f)
        val pvhY = PropertyValuesHolder.ofFloat("scaleY", 0.9f)
        val scaleObjectAnimator = ObjectAnimator.ofPropertyValuesHolder(button, pvhX, pvhY).apply {
            repeatMode = ValueAnimator.REVERSE
            repeatCount = 1
        }

        val colorObjectAnimator = ObjectAnimator.ofArgb(button, "colorFilter", Color.GREEN, Color.RED).apply {
            repeatMode = ValueAnimator.REVERSE
            repeatCount = 1
        }

        animatorSet = AnimatorSet().apply {
            playTogether(scaleObjectAnimator, colorObjectAnimator)
        }
    }

    override fun onDestroy() {
        scheduler.shutdownNow()
        miMqtt.disconnect()
        floatingButton?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        floatingButton = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}