package com.saizpardo.portero

object TapoCameraTrigger {
    @Volatile var pendingSinceMs: Long = 0L
    const val TIMEOUT_MS = 120_000L // 2 minutos para dar margen tras desbloquear

    fun arm() {
        pendingSinceMs = System.currentTimeMillis()
    }

    fun isArmed(): Boolean {
        val elapsed = System.currentTimeMillis() - pendingSinceMs
        if (pendingSinceMs == 0L || elapsed > TIMEOUT_MS) {
            pendingSinceMs = 0L
            return false
        }
        return true
    }

    fun disarm() {
        pendingSinceMs = 0L
    }
}