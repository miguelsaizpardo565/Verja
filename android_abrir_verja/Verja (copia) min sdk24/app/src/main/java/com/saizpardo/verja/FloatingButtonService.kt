package com.saizpardo.verja

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView

import kotlin.math.*

class FloatingButtonService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var floatingButton: ImageView
    private var esMoviendo = false;
    private var animatorSet = AnimatorSet()

    override fun onCreate() {
        super.onCreate()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        floatingButton = ImageView(this)
        floatingButton.setImageResource( R.drawable.llave );
        floatingButton.setColorFilter( Color.GREEN )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )

        params.gravity = Gravity.BOTTOM or Gravity.END
        params.x = 100
        params.y = 300

        floatingButton.setOnTouchListener(object : View.OnTouchListener {
            var initialX = 0
            var initialY = 0
            var initialTouchX = 0f
            var initialTouchY = 0f

            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        esMoviendo = false;
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        return false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX - (event.rawX - initialTouchX).toInt()
                        params.y = initialY - (event.rawY - initialTouchY).toInt()
                        esMoviendo = esMoviendo or (abs(params.x - initialX) + abs(params.y - initialY) > 30)
                        windowManager.updateViewLayout(floatingButton, params)
                        return false
                    }

                }
                return false
            }
        })



        floatingButton.setOnLongClickListener {
            if ( !esMoviendo )  {
                Log.d("msp", "saliendo")
                this@FloatingButtonService.stopSelf()
            }
            true
        }

        floatingButton.setOnClickListener {
            Log.d("msg", "post")
            animatorSet.start()
            Post().doPost();
        }


        windowManager.addView(floatingButton, params)
        windowManager.updateViewLayout(floatingButton, params)

        val pvhX = PropertyValuesHolder.ofFloat("scaleX", 0.9f)
        val pvhY = PropertyValuesHolder.ofFloat("scaleY", 0.9f)
        val scaleObjectAnimator = ObjectAnimator.ofPropertyValuesHolder(floatingButton, pvhX, pvhY)
        scaleObjectAnimator.repeatMode = ValueAnimator.REVERSE
        scaleObjectAnimator.repeatCount = 1

        val colorObjectAnimator = ObjectAnimator.ofArgb( floatingButton, "colorFilter", Color.GREEN, Color.RED)
        colorObjectAnimator.repeatMode = ValueAnimator.REVERSE
        colorObjectAnimator.repeatCount = 1

        animatorSet.playTogether( scaleObjectAnimator, colorObjectAnimator );

    }

    override fun onDestroy() {
        super.onDestroy()
        windowManager.removeView(floatingButton)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
