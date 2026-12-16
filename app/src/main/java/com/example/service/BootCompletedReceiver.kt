package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val repo = SettingsRepository(context.applicationContext)
                    val config = repo.getConfig()
                    if (config.autoStartOnBoot) {
                        NilaForegroundService.start(context.applicationContext, config.assistantName)
                        if (config.floatingBubbleEnabled) {
                            NilaOverlayService.startIfAllowed(context.applicationContext)
                        }
                        DiagnosticLogBus.log("BootReceiver", "Auto-started Nila after device boot")
                    }
                } catch (e: Exception) {
                    DiagnosticLogBus.log("BootReceiver", "Boot auto-start error: ${e.message}", isError = true)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
