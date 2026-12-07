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
    private const val VERJA_LAUNCH_DELAY_MS = 300L

    private val handler = Handler(Looper.getMainLooper())
    private var verjaLaunchRunnable: Runnable? = null

    fun launchTapoAndVerja(context: Context) {
        val appContext = context.applicationContext

        cancelScheduledVerjaLaunch()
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

        val pendingVerja = Runnable {
            verjaLaunchRunnable = null
            launchVerja(appContext)
        }
        verjaLaunchRunnable = pendingVerja
        handler.postDelayed(pendingVerja, VERJA_LAUNCH_DELAY_MS)
    }

    fun cancelScheduledVerjaLaunch() {
        verjaLaunchRunnable?.let { handler.removeCallbacks(it) }
        verjaLaunchRunnable = null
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
