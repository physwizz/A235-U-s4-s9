package com.projectzest.downloader

import android.app.Activity
import android.content.Context
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** منطق قفل التطبيق (بدون أي اعتماد على أندرويد عشان يتختبر). */
object LockLogic {
    /** لو خرجت من التطبيق أقل من كده (اختيار ملف، مشاركة…) ما بنقفلش تاني. */
    const val GRACE_MS = 30_000L
    private const val ITERATIONS = 60_000

    fun validPin(p: String): Boolean = p.length in 4..8 && p.all { it in '0'..'9' }

    fun newSalt(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    fun hash(salt: String, pin: String): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt.toByteArray(), ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
    }

    fun verify(salt: String?, storedHash: String?, pin: String): Boolean =
        salt != null && storedHash != null && MessageDigest.isEqual(hash(salt, pin).toByteArray(), storedHash.toByteArray())

    /**
     * الطبقة التانية (v2): الـ hash بيتوقّع بمفتاح HMAC جوّا Android Keystore (مينفعش يتسحب من الجهاز)،
     * فنسخة من ملف الإعدادات لوحدها متكفيش لتخمين الـ PIN بره الجهاز. `mac` بترجّع null لو الـ Keystore مش شغّال.
     */
    fun hashV2(salt: String, pin: String, mac: (ByteArray) -> ByteArray?): String? =
        mac(hash(salt, pin).toByteArray())?.joinToString("") { "%02x".format(it) }

    fun verifyV2(salt: String?, storedHash: String?, pin: String, mac: (ByteArray) -> ByteArray?): Boolean {
        if (salt == null || storedHash == null) return false
        val h = hashV2(salt, pin, mac) ?: return false
        return MessageDigest.isEqual(h.toByteArray(), storedHash.toByteArray())
    }

    /** نقفل لما القفل شغّال والتطبيق كان في الخلفية GRACE_MS أو أكتر. backgroundAt = 0 معناه ما راحش للخلفية. */
    fun shouldLock(enabled: Boolean, backgroundAt: Long, now: Long): Boolean =
        enabled && backgroundAt > 0 && now - backgroundAt >= GRACE_MS

    /** بعد 5 محاولات غلط: انتظار 30 ثانية × (عدد المحاولات - 4)، بحد أقصى 5 دقايق. */
    fun lockoutMs(fails: Int): Long = if (fails < 5) 0L else minOf(300_000L, 30_000L * (fails - 4))
}

object BiometricHelper {
    fun available(ctx: Context): Boolean =
        BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun prompt(activity: FragmentActivity, title: String, negative: String, onSuccess: () -> Unit) {
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setNegativeButtonText(negative)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onSuccess() }
        }).authenticate(info)
    }
}

/** لما القفل شغّال: بيخفي محتوى التطبيق من قايمة التطبيقات الأخيرة ويمنع لقطات الشاشة. */
@Composable
fun SecureWindowEffect(enabled: Boolean) {
    val ctx = LocalContext.current
    LaunchedEffect(enabled) {
        val w = (ctx as? Activity)?.window ?: return@LaunchedEffect
        if (enabled) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

@Composable
fun LockScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var wait by remember { mutableStateOf(vm.lockoutSeconds()) }
    val bioAvailable = remember { vm.biometricOn && BiometricHelper.available(ctx) }
    val bioTitle = stringResource(R.string.biometric_title)
    val bioNegative = stringResource(R.string.biometric_use_pin)
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait = vm.lockoutSeconds() } }
    fun bio() { if (activity != null) BiometricHelper.prompt(activity, bioTitle, bioNegative) { vm.unlockWithBiometric() } }
    LaunchedEffect(Unit) { if (bioAvailable) bio() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.lock_title), style = MaterialTheme.typography.titleLarge)
            Text("●".repeat(pin.length).ifEmpty { " " }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(
                when {
                    wait > 0 -> stringResource(R.string.lock_wait, wait)
                    wrong -> stringResource(R.string.lock_wrong)
                    else -> stringResource(R.string.lock_enter)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (wrong || wait > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val enabled = wait == 0
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { k ->
                        PadKey(k, enabled) { if (pin.length < 8) { pin += k; wrong = false } }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (bioAvailable) {
                    IconButton({ bio() }, Modifier.size(72.dp)) { Icon(Icons.Rounded.Fingerprint, stringResource(R.string.biometric), Modifier.size(32.dp)) }
                } else Spacer(Modifier.size(72.dp))
                PadKey("0", enabled) { if (pin.length < 8) { pin += "0"; wrong = false } }
                PadKey("⌫", enabled) { pin = pin.dropLast(1) }
            }
            Button(
                onClick = {
                    if (!vm.tryUnlock(pin)) { wrong = true; pin = ""; wait = vm.lockoutSeconds() }
                },
                enabled = enabled && pin.length >= 4,
                modifier = Modifier.fillMaxWidth(0.7f),
            ) { Text(stringResource(R.string.lock_unlock)) }
        }
    }
}

@Composable
private fun PadKey(label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick, Modifier.size(72.dp), enabled = enabled, shape = CircleShape, contentPadding = PaddingValues(0.dp)) {
        Text(label, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun PinField(value: String, onChange: (String) -> Unit, label: Int) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.filter { c -> c in '0'..'9' }.take(8)) },
        modifier = Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(label)) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    )
}

@Composable
fun SetPinDialog(onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lock_set_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PinField(a, { a = it }, R.string.lock_pin_hint)
                PinField(b, { b = it }, R.string.lock_confirm_hint)
                err?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    !LockLogic.validPin(a) -> err = R.string.lock_pin_invalid
                    a != b -> err = R.string.lock_mismatch
                    else -> onDone(a)
                }
            }) { Text(stringResource(R.string.pin_ok)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** بيطلب الـ PIN الحالي. onConfirm بيرجّع true لو صح (والمتصل بيقفل الحوار). */
@Composable
fun PinCheckDialog(title: Int, onConfirm: (String) -> Boolean, onDismiss: () -> Unit) {
    var p by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PinField(p, { p = it; wrong = false }, R.string.lock_pin_hint)
                if (wrong) Text(stringResource(R.string.lock_wrong), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (!onConfirm(p)) { wrong = true; p = "" } }, enabled = p.length >= 4) { Text(stringResource(R.string.pin_ok)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
