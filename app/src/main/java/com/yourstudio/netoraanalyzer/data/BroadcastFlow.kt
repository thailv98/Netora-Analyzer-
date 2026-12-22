package com.yourstudio.netoraanalyzer.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * System broadcasts for as long as the flow is collected. Only for protected actions, which
 * no other app can send: the receiver is registered as exported.
 */
internal fun Context.broadcasts(vararg actions: String): Flow<Intent> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(intent)
        }
    }
    ContextCompat.registerReceiver(
        this@broadcasts,
        receiver,
        IntentFilter().apply { actions.forEach(::addAction) },
        ContextCompat.RECEIVER_EXPORTED
    )
    awaitClose { unregisterReceiver(receiver) }
}
