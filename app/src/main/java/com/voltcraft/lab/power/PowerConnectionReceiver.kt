package com.voltcraft.lab.power

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.voltcraft.lab.VoltCraftApp

/**
 * Receives exempt power-connection broadcasts (ACTION_POWER_CONNECTED / ACTION_POWER_DISCONNECTED)
 * and transitions the 4-state orchestrator cleanly. Never starts a service when unplugged.
 */
class PowerConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? VoltCraftApp ?: return
        when (intent?.action) {
            Intent.ACTION_POWER_CONNECTED -> app.orchestrator.onPowerConnected()
            Intent.ACTION_POWER_DISCONNECTED -> app.orchestrator.onPowerDisconnected()
            Intent.ACTION_BOOT_COMPLETED -> {
                if (app.telemetryEngine.isCurrentlyPluggedIn()) {
                    app.orchestrator.onPowerConnected()
                }
            }
        }
    }
}
