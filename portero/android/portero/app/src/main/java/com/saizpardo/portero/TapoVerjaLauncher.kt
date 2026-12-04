package com.saizpardo.portero

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log

object TapoVerjaLauncher {

    private const val TAG = "TapoVerjaLauncher"
    private const val TAPO_PACKAGE = "com.tplink.iot"
    private const val VERJA_PACKAGE = "com.saizpardo.verja"
    private const val VERJA_ACTIVITY = "com.saizpardo.verja.MainActivity"
    private const val VERJA_FALLBACK_DELAY_MS = 4000L

    private val handler = Handler(Looper.getMainLooper())
    private var fallbackRunnable: Runnable? = null

    fun launchTapoAndVerja(context: Context) {
        val appContext = context.applicationContext

        cancelFallbackLaunch()
        TapoCameraTrigger.arm()

        val tapoIntent = appContext.packageManager.getLaunchIntentForPackage(TAPO_PACKAGE)
        if (tapoIntent != null) {
            tapoIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                appContext.startActivity(tapoIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Error al lanzar $TAPO_PACKAGE", e)
            }
        } else {
            Log.w(TAG, "getLaunchIntentForPackage devolvió null para $TAPO_PACKAGE")
        }

        val pendingFallback = Runnable {
            fallbackRunnable = null
            if (TapoCameraTrigger.isArmed()) {
                Log.d(TAG, "Fallback: no se pulsó Tapo a tiempo, lanzando $VERJA_PACKAGE")
                TapoCameraTrigger.disarm()
                launchVerja(appContext)
            }
        }
        fallbackRunnable = pendingFallback
        handler.postDelayed(pendingFallback, VERJA_FALLBACK_DELAY_MS)
    }

    fun launchVerjaAfterTapoClick(context: Context, delayMs: Long = 500L) {
        val appContext = context.applicationContext
        cancelFallbackLaunch()
        handler.postDelayed({
            launchVerja(appContext)
        }, delayMs)
    }

    fun cancelFallbackLaunch() {
        fallbackRunnable?.let { handler.removeCallbacks(it) }
        fallbackRunnable = null
    }

    fun launchVerja(context: Context) {
        val appContext = context.applicationContext
        val verjaIntent = Intent().apply {
            component = ComponentName(VERJA_PACKAGE, VERJA_ACTIVITY)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        try {
            appContext.startActivity(verjaIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Error al lanzar $VERJA_PACKAGE/$VERJA_ACTIVITY", e)
        }
    }
}