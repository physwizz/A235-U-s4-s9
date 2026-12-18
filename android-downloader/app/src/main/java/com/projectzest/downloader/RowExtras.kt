package com.projectzest.downloader

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal fun shareLink(ctx: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    ctx.startActivity(Intent.createChooser(send, null))
}

internal fun openPage(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

@Composable
internal fun DetailsDialog(item: DownloadItem, status: String, onClose: () -> Unit) {
    val lines = listOfNotNull(
        item.title,
        item.uploader,
        FormatLogic.formatDuration(item.durationSec).ifEmpty { null },
        FormatLogic.formatSize(item.sizeBytes).ifEmpty { null },
        status,
        item.url,
    )
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.item_details)) },
        text = { androidx.compose.foundation.text.selection.SelectionContainer { Text(lines.joinToString("\n\n")) } },
        confirmButton = { TextButton(onClose) { Text(stringResource(android.R.string.ok)) } },
    )
}

@Composable
internal fun ScrollTop(state: LazyListState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val show by remember { derivedStateOf { state.firstVisibleItemIndex > 3 } }
    if (show) SmallFloatingActionButton({ scope.launch { state.animateScrollToItem(0) } }, modifier.padding(16.dp)) {
        Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.scroll_top))
    }
}
