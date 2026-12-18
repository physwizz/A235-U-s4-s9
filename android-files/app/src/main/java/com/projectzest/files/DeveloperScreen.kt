package com.projectzest.files

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background

/** Developer page: who made Zile and how to reach him. */
internal const val DEV_NAME = "BODA"
internal const val DEV_TELEGRAM = "A_BODA_0"

internal fun developerTitle(): String = tr("Developer", "المطوّر")

/** Opens the Telegram app straight on the profile; falls back to the t.me link (browser) if Telegram is not installed. */
internal fun openDeveloperTelegram(ctx: android.content.Context): Boolean {
    val tries = listOf("tg://resolve?domain=$DEV_TELEGRAM", "https://t.me/$DEV_TELEGRAM")
    for (u in tries) {
        val ok = runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (ok) return true
    }
    return false
}

@Composable
internal fun DeveloperScreen(vm: FilesViewModel, pad: PaddingValues) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.size(96.dp).clip(CircleShape).background(cs.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text("B", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
        }
        Text(DEV_NAME, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            tr("Developer of Zile", "مطوّر تطبيق Zile"),
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant,
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Telegram", "تليجرام"), style = MaterialTheme.typography.labelLarge, color = cs.primary)
                Text("@$DEV_TELEGRAM", style = MaterialTheme.typography.titleLarge)
                Text(
                    tr("Bugs, ideas and suggestions are welcome.", "أي مشكلة أو فكرة أو اقتراح ابعته هنا."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            }
        }
        Button(
            onClick = {
                if (!openDeveloperTelegram(ctx)) vm.message = tr("Could not open Telegram", "مقدرتش أفتح تليجرام")
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(tr("Message on Telegram", "كلّمه على تليجرام"))
        }
        OutlinedButton(
            onClick = { clip.setText(AnnotatedString("@$DEV_TELEGRAM")); vm.message = tr("Copied", "اتنسخ") },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(tr("Copy username", "انسخ اليوزر"))
        }
        Text(
            "Zile · v${runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""}",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}
