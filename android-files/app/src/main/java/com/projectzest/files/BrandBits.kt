package com.projectzest.files

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/** Zile's own folder: a soft back tab and a solid front sheet. */
@Composable
fun PaperFolder(modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val r = CornerRadius(w * 0.1f)
        drawRoundRect(color.copy(alpha = 0.55f), Offset(w * 0.08f, h * 0.14f), Size(w * 0.42f, h * 0.3f), r)
        drawRoundRect(color.copy(alpha = 0.55f), Offset(w * 0.08f, h * 0.24f), Size(w * 0.84f, h * 0.4f), r)
        drawRoundRect(color, Offset(w * 0.08f, h * 0.36f), Size(w * 0.84f, h * 0.5f), r)
    }
}

@Composable
fun ImagePreview(item: FileItem, onClose: () -> Unit) {
    val bmp by produceState<android.graphics.Bitmap?>(null, item.path) { value = Thumbs.load(item.path, item.name, 1080) }
    Dialog(onDismissRequest = onClose) {
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).clickable(onClick = onClose), contentAlignment = androidx.compose.ui.Alignment.Center) {
            val b = bmp
            if (b == null) CircularProgressIndicator()
            else Image(b.asImageBitmap(), item.name, Modifier.fillMaxWidth().heightIn(max = 480.dp), contentScale = ContentScale.Fit)
        }
    }
}

/** Thin progress strip for the running job: tap opens Transfers. */
@Composable
fun TransferStrip(vm: FilesViewModel, alone: Boolean) {
    val job = Transfers.jobs.firstOrNull { it.active } ?: return
    Surface(tonalElevation = 3.dp) {
        Column(
            Modifier.fillMaxWidth().clickable { vm.sub = Sub.QUEUE }
                .then(if (alone) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(job.title(), maxLines = 1, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            if (job.total > 0) LinearProgressIndicator(progress = { (job.done.toFloat() / job.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

/** Keeps the start and the end (with the extension) of a long name. */
fun middleCut(name: String, max: Int = 32): String {
    if (name.length <= max) return name
    var head = (max - 1) / 2
    var tail = name.length - (max - 1 - head)
    // never split a surrogate pair (emoji in file names)
    if (name[head - 1].isHighSurrogate()) head--
    if (name[tail].isLowSurrogate()) tail++
    return name.substring(0, head) + "…" + name.substring(tail)
}
