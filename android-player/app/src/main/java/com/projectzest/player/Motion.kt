package com.projectzest.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** true لو "إزالة الأنيميشن" مفعّلة في النظام (animator scale = 0) أو وضع توفير الطاقة شغّال. */
internal fun isReduceMotion(ctx: Context): Boolean {
    val scaleOff = try {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Exception) {
        false
    }
    val saver = (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
    return scaleOff || saver
}

/**
 * الحركات المستمرة (الطيف، الـ equalizer، الأسطوانة الدوّارة، الثيم المتحرك) بتقف لما تكون true.
 * بتتحدّث لوحدها لما وضع توفير الطاقة يتبدّل.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    var reduce by remember { mutableStateOf(isReduceMotion(ctx)) }
    DisposableEffect(ctx) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { reduce = isReduceMotion(ctx) }
        }
        ContextCompat.registerReceiver(ctx, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        reduce = isReduceMotion(ctx)
        onDispose { try { ctx.unregisterReceiver(receiver) } catch (_: Exception) { } }
    }
    return reduce
}
