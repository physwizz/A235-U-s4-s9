package com.projectzest.downloader

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SettingsTab(vm: MainViewModel) {
    val ctx = LocalContext.current
    val cookiePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val ok = vm.importCookies(uri)
            Toast.makeText(ctx, if (ok) R.string.cookies_imported else R.string.cookies_invalid, Toast.LENGTH_SHORT).show()
        }
    }
    // 0 = القايمة الرئيسية، وأي رقم تاني = القسم المفتوح
    var page by rememberSaveable { mutableStateOf(0) }
    androidx.activity.compose.BackHandler(enabled = page != 0) { page = 0 }
    @Composable
    fun Section(content: @Composable () -> Unit) {
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ZestSpace.s), verticalArrangement = Arrangement.spacedBy(ZestSpace.s),
        ) { content() }
    }
    val scroll = androidx.compose.runtime.key(page) { rememberScrollState() }
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(ZestSpace.m),
    ) {
        if (page == 0) {
            Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            val scheme = MaterialTheme.colorScheme
            GroupTitle(R.string.g_menu_downloads)
            SettingsGroup {
                SettingsItem(Icons.Rounded.Download, R.string.section_download, R.string.set_download_sub, scheme.primary) { page = 1 }
                SettingsItem(Icons.Rounded.Description, R.string.section_files, R.string.set_files_sub, accent(Color(0xFFFFB870))) { page = 3 }
                SettingsItem(Icons.Rounded.Search, R.string.section_search, R.string.set_search_sub, accent(Color(0xFF6FE3A5))) { page = 4 }
                SettingsItem(Icons.Rounded.Notifications, R.string.section_subs, R.string.set_subs_sub, scheme.primary) { page = 5 }
            }
            GroupTitle(R.string.g_menu_app)
            SettingsGroup {
                SettingsItem(Icons.Rounded.Palette, R.string.section_look, R.string.set_look_sub, accent(Color(0xFFE89BE0))) { page = 2 }
                SettingsItem(Icons.Rounded.Storage, R.string.section_storage, R.string.set_storage_sub, accent(Color(0xFF6FB7FF))) { page = 8 }
                SettingsItem(Icons.Rounded.Lock, R.string.section_privacy, R.string.set_privacy_sub, accent(Color(0xFF6FE3A5))) { page = 7 }
                SettingsItem(Icons.Rounded.Build, R.string.set_maintenance, R.string.set_maintenance_sub, accent(Color(0xFFFFB870))) { page = 6 }
            }
            val allItems by Downloads.items.collectAsState()
            if (allItems.isNotEmpty()) {
                val st = StatsLogic.of(allItems)
                Text(stringResource(R.string.section_stats), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.stats_line, st.done, st.audio, st.video, FormatLogic.formatSize(st.totalBytes).ifEmpty { "0 B" }, st.failed),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(stringResource(R.string.settings_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text("Zest Downloader ${appVersion(ctx)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        } else {
            TextButton(onClick = { page = 0 }) {
                Icon(Icons.Rounded.ArrowBack, null)
                Text(stringResource(R.string.tab_settings), Modifier.padding(start = 8.dp))
            }
        }
        when (page) {
            1 -> {
                var q by rememberSaveable { mutableStateOf("") }
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (q.isNotEmpty()) androidx.compose.material3.IconButton({ q = "" }) { Icon(androidx.compose.material.icons.Icons.Rounded.Close, stringResource(R.string.recent_clear)) } }, placeholder = { Text(stringResource(R.string.search_settings)) })
                Section {
                    if (q.isBlank()) GroupTitle(R.string.g_connection)
                    if (found(q, R.string.wifi_only)) SwitchRow(vm.wifiOnly, { vm.toggleWifi() }, { Text(stringResource(R.string.wifi_only)) })
                    if (found(q, R.string.data_saver)) SwitchRow(vm.dataSaver, { vm.toggleDataSaver() }, { Text(stringResource(R.string.data_saver)) })
                    if (found(q, R.string.data_cap)) SheetRow(stringResource(R.string.data_cap, vm.dataCap), DataCapLogic.STEPS, vm.dataCap, { "${it}p" }, { vm.nextDataCap() }, enabled = vm.dataSaver)
                    if (found(q, R.string.geo_off)) PickRow({ Text(if (vm.geoCountry.isEmpty()) stringResource(R.string.geo_off) else stringResource(R.string.geo_country, vm.geoCountry)) }, GeoLogic.STEPS, vm.geoCountry, { v -> Text(if (v.isEmpty()) stringResource(R.string.geo_off) else stringResource(R.string.geo_country, v)) }, { vm.nextGeoCountry() })
                    if (found(q, R.string.force_ipv4)) SwitchRow(vm.forceIpv4, { vm.toggleForceIpv4() }, { Text(stringResource(R.string.force_ipv4)) })
                    if (found(q, R.string.throttle_fix)) SwitchRow(vm.throttleFix, { vm.toggleThrottleFix() }, { Text(stringResource(R.string.throttle_fix)) })
                    if (found(q, R.string.net_timeout)) CycleRow(vm.netTimeout != 30, { vm.nextNetTimeout() }, { Text(stringResource(R.string.net_timeout, vm.netTimeout)) })
                    if (found(q, R.string.net_retries)) CycleRow(vm.netRetries != 5, { vm.nextNetRetries() }, { Text(stringResource(R.string.net_retries, vm.netRetries)) })
                    if (q.isBlank()) GroupTitle(R.string.g_speed)
                    if (found(q, R.string.speed)) PickRow({ Text(stringResource(R.string.speed, vm.limit ?: "∞")) }, SpeedLogic.STEPS, vm.limit, { v -> Text(stringResource(R.string.speed, v ?: "∞")) }, { vm.nextLimit() })
                    if (found(q, R.string.speed_mobile)) CycleRow(vm.mobileLimit != null, { vm.nextMobileLimit() }, { Text(stringResource(R.string.speed_mobile, vm.mobileLimit ?: "∞")) })
                    if (found(q, R.string.parallel)) SheetRow(stringResource(R.string.parallel, vm.parallel), (1..ParallelLogic.MAX).toList(), vm.parallel, { "$it" }, { vm.nextParallel() })
                    if (found(q, R.string.parallel_auto)) SwitchRow(vm.parallelAuto, { vm.toggleParallelAuto() }, { Text(stringResource(R.string.parallel_auto)) })
                    if (found(q, R.string.fragments)) PickRow({ Text(stringResource(R.string.fragments, vm.fragments)) }, FragmentLogic.STEPS, vm.fragments, { v -> Text(stringResource(R.string.fragments, v)) }, { vm.nextFragments() })
                    if (found(q, R.string.retries)) PickRow({ Text(stringResource(R.string.retries, vm.retries)) }, RetryLogic.STEPS, vm.retries, { v -> Text(stringResource(R.string.retries, v)) }, { vm.nextRetries() })
                    if (found(q, R.string.gentle_retry)) SwitchRow(vm.gentleRetry, { vm.toggleGentleRetry() }, { Text(stringResource(R.string.gentle_retry)) })
                    if (found(q, R.string.auto_resume)) SwitchRow(vm.autoResume, { vm.toggleAutoResume() }, { Text(stringResource(R.string.auto_resume)) })
                    if (found(q, R.string.abort_fragments)) SwitchRow(vm.abortFragments, { vm.toggleAbortFragments() }, { Text(stringResource(R.string.abort_fragments)) })
                    if (found(q, R.string.start_gap_off)) PickRow({ Text(if (vm.startGap == 0) stringResource(R.string.start_gap_off) else stringResource(R.string.start_gap, vm.startGap)) }, StartGapLogic.STEPS, vm.startGap, { v -> Text(if (v == 0) stringResource(R.string.start_gap_off) else stringResource(R.string.start_gap, v)) }, { vm.nextStartGap() })
                    if (found(q, R.string.aria2)) SwitchRow(vm.aria2, { vm.toggleAria2() }, { Text(stringResource(R.string.aria2)) })
                    if (found(q, R.string.buffer_off)) CycleRow(vm.bufferSize.isNotEmpty(), { vm.nextBufferSize() }, {
                        Text(if (vm.bufferSize.isEmpty()) stringResource(R.string.buffer_off) else stringResource(R.string.buffer_size, vm.bufferSize))
                    })
                    if (found(q, R.string.http_chunk_off)) CycleRow(vm.httpChunk.isNotEmpty(), { vm.nextHttpChunk() }, {
                        Text(if (vm.httpChunk.isEmpty()) stringResource(R.string.http_chunk_off) else stringResource(R.string.http_chunk, vm.httpChunk))
                    })
                    if (q.isBlank()) GroupTitle(R.string.g_analysis)
                    if (found(q, R.string.prefetch_links)) SwitchRow(vm.prefetch, { vm.togglePrefetch() }, { Text(stringResource(R.string.prefetch_links)) })
                    if (found(q, R.string.prefetch_mobile)) SwitchRow(vm.prefetchMobile, { vm.togglePrefetchMobile() }, { Text(stringResource(R.string.prefetch_mobile)) })
                    if (found(q, R.string.fast_cover)) SwitchRow(vm.fastCover, { vm.toggleFastCover() }, { Text(stringResource(R.string.fast_cover)) })
                    if (found(q, R.string.fast_analysis)) SwitchRow(vm.fastAnalysis, { vm.toggleFastAnalysis() }, { Text(stringResource(R.string.fast_analysis)) })
                    if (found(q, R.string.race_clients)) SwitchRow(vm.raceClients, { vm.toggleRaceClients() }, { Text(stringResource(R.string.race_clients)) })
                    if (found(q, R.string.yt_client_off)) CycleRow(vm.ytClient.isNotEmpty(), { vm.nextYtClient() }, {
                        Text(if (vm.ytClient.isEmpty()) stringResource(R.string.yt_client_off) else stringResource(R.string.yt_client, vm.ytClient))
                    })
                    if (found(q, R.string.extractor_retries)) CycleRow(vm.extractorRetries != RequestTuneLogic.DEFAULT_EXTRACTOR_RETRIES, { vm.nextExtractorRetries() }, { Text(stringResource(R.string.extractor_retries, vm.extractorRetries)) })
                    if (found(q, R.string.request_delay_off)) CycleRow(vm.requestDelay != 0, { vm.nextRequestDelay() }, {
                        Text(if (vm.requestDelay == 0) stringResource(R.string.request_delay_off) else stringResource(R.string.request_delay, vm.requestDelay))
                    })
                    var showPerf by remember { mutableStateOf(false) }
                    if (found(q, R.string.perf_report)) TextButton(onClick = { showPerf = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.perf_report)) }
                    if (showPerf) PerfReportDialog { showPerf = false }
                    if (q.isBlank()) GroupTitle(R.string.g_quality)
                    if (found(q, R.string.audio_lang)) PickRow({ Text(stringResource(R.string.audio_lang, when (vm.audioLang) { "ar" -> "العربية"; "en" -> "English"; else -> stringResource(R.string.audio_lang_original) })) }, AudioLangLogic.STEPS, vm.audioLang, { v -> Text(stringResource(R.string.audio_lang, when (v) { "ar" -> "العربية"; "en" -> "English"; else -> stringResource(R.string.audio_lang_original) })) }, { vm.nextAudioLang() })
                    if (found(q, R.string.video_codec)) SheetRow(stringResource(R.string.video_codec, VideoCodecLogic.label(vm.videoCodec)), VideoCodecLogic.STEPS, vm.videoCodec, { VideoCodecLogic.label(it) }, { vm.nextVideoCodec() })
                    if (found(q, R.string.srt_file)) SwitchRow(vm.srtFile, { vm.toggleSrtFile() }, { Text(stringResource(R.string.srt_file)) })
                    if (found(q, R.string.video_cover)) SwitchRow(vm.videoCover, { vm.toggleVideoCover() }, { Text(stringResource(R.string.video_cover)) })
                    if (found(q, R.string.slow_subs)) SwitchRow(vm.slowSubs, { vm.toggleSlowSubs() }, { Text(stringResource(R.string.slow_subs)) })
                    if (found(q, R.string.skip_live)) SwitchRow(vm.skipLive, { vm.toggleSkipLive() }, { Text(stringResource(R.string.skip_live)) })
                    if (found(q, R.string.duration_cap_off)) PickRow({ Text(if (vm.durationCap == 0) stringResource(R.string.duration_cap_off) else stringResource(R.string.duration_cap, vm.durationCap)) }, DurationCapLogic.STEPS, vm.durationCap, { v -> Text(if (v == 0) stringResource(R.string.duration_cap_off) else stringResource(R.string.duration_cap, v)) }, { vm.nextDurationCap() })
                    if (found(q, R.string.min_duration_off)) PickRow({ Text(if (vm.minDuration == 0) stringResource(R.string.min_duration_off) else stringResource(R.string.min_duration, vm.minDuration)) }, MinDurationLogic.STEPS, vm.minDuration, { v -> Text(if (v == 0) stringResource(R.string.min_duration_off) else stringResource(R.string.min_duration, v)) }, { vm.nextMinDuration() })
                    if (q.isBlank()) GroupTitle(R.string.g_names)
                    if (found(q, R.string.strip_emoji)) SwitchRow(vm.stripEmoji, { vm.toggleStripEmoji() }, { Text(stringResource(R.string.strip_emoji)) })
                    if (found(q, R.string.no_hashtags)) SwitchRow(vm.noHashtags, { vm.toggleNoHashtags() }, { Text(stringResource(R.string.no_hashtags)) })
                    if (found(q, R.string.underscores)) SwitchRow(vm.underscores, { vm.toggleUnderscores() }, { Text(stringResource(R.string.underscores)) })
                    if (found(q, R.string.quality_tag)) SwitchRow(vm.qualityTag, { vm.toggleQualityTag() }, { Text(stringResource(R.string.quality_tag)) })
                    if (found(q, R.string.keep_full_title)) SwitchRow(vm.keepFullTitle, { vm.toggleKeepFullTitle() }, { Text(stringResource(R.string.keep_full_title)) })
                    if (found(q, R.string.name_max_off)) CycleRow(vm.nameMax != 0, { vm.nextNameMax() }, {
                        Text(if (vm.nameMax == 0) stringResource(R.string.name_max_off) else stringResource(R.string.name_max, vm.nameMax))
                    })
                    if (q.isBlank()) GroupTitle(R.string.g_rules)
                    if (found(q, R.string.dl_window_off)) PickRow({ Text(
                            if (vm.dlWindow == DlWindow.OFF) stringResource(R.string.dl_window_off)
                            else stringResource(R.string.dl_window, vm.dlWindow.label())
                        ) }, DlWindow.values().toList(), vm.dlWindow, { v -> Text(
                            if (v == DlWindow.OFF) stringResource(R.string.dl_window_off)
                            else stringResource(R.string.dl_window, v.label())
                        ) }, { vm.nextDlWindow() })
                    if (found(q, R.string.charging_only)) SwitchRow(vm.chargingOnly, { vm.toggleChargingOnly() }, { Text(stringResource(R.string.charging_only)) })
                    if (found(q, R.string.battery_guard_off)) PickRow({ Text(if (vm.minBattery == 0) stringResource(R.string.battery_guard_off) else stringResource(R.string.battery_guard, vm.minBattery)) }, BatteryGuardLogic.STEPS, vm.minBattery, { v -> Text(if (v == 0) stringResource(R.string.battery_guard_off) else stringResource(R.string.battery_guard, v)) }, { vm.nextMinBattery() })
                    if (found(q, R.string.saver_hold)) SwitchRow(vm.saverHold, { vm.toggleSaverHold() }, { Text(stringResource(R.string.saver_hold)) })
                    if (found(q, R.string.min_space)) PickRow({ Text(stringResource(R.string.min_space, SpaceLogic.label(vm.minSpaceMb))) }, SpaceLogic.STEPS, vm.minSpaceMb, { v -> Text(stringResource(R.string.min_space, SpaceLogic.label(v))) }, { vm.nextMinSpace() })
                    if (found(q, R.string.max_size)) PickRow({ Text(vm.maxSize?.let { stringResource(R.string.max_size, it) } ?: stringResource(R.string.max_size_off)) }, SizeLimitLogic.STEPS, vm.maxSize, { v -> Text(v?.let { stringResource(R.string.max_size, it) } ?: stringResource(R.string.max_size_off)) }, { vm.nextMaxSize() })
                    if (q.isBlank()) GroupTitle(R.string.g_notify)
                    if (found(q, R.string.notify_label)) PickRow({ Text(stringResource(R.string.notify_label, stringResource(when (vm.notifyMode) {
                            NotifyMode.ALL -> R.string.notify_all
                            NotifyMode.SUMMARY -> R.string.notify_summary
                            NotifyMode.OFF -> R.string.notify_off
                        }))) }, NotifyMode.values().toList(), vm.notifyMode, { v -> Text(stringResource(R.string.notify_label, stringResource(when (v) {
                            NotifyMode.ALL -> R.string.notify_all
                            NotifyMode.SUMMARY -> R.string.notify_summary
                            NotifyMode.OFF -> R.string.notify_off
                        }))) }, { vm.nextNotifyMode() })
                    if (found(q, R.string.quiet_off)) PickRow({ Text(if (vm.quietWin == DlWindow.OFF) stringResource(R.string.quiet_off) else stringResource(R.string.quiet_on, vm.quietWin.label())) }, DlWindow.values().toList(), vm.quietWin, { v -> Text(if (v == DlWindow.OFF) stringResource(R.string.quiet_off) else stringResource(R.string.quiet_on, v.label())) }, { vm.nextQuietWin() })
                    if (found(q, R.string.quick_share)) SwitchRow(vm.quickShare, { vm.toggleQuickShare() }, { Text(stringResource(R.string.quick_share)) })
                    if (q.isBlank()) GroupTitle(R.string.g_advanced)
                    if (found(q, R.string.auto_update_engine)) SwitchRow(vm.autoUpdateEngine, { vm.toggleAutoUpdateEngine() }, { Text(stringResource(R.string.auto_update_engine)) })
                    // Nightly بينزّل كود من الشبكة ويشغّله من غير مراجعة: تأكيد صريح قبل التفعيل (الإيقاف من غير سؤال)
                    var confirmNightly by remember { mutableStateOf(false) }
                    if (found(q, R.string.engine_nightly)) SwitchRow(vm.engineNightly, { if (vm.engineNightly) vm.toggleEngineNightly() else confirmNightly = true }, { Text(stringResource(R.string.engine_nightly)) }, enabled = !vm.updating)
                    if (confirmNightly) AlertDialog(
                        onDismissRequest = { confirmNightly = false },
                        title = { Text(stringResource(R.string.engine_nightly)) },
                        text = { Text(stringResource(R.string.engine_nightly_warn)) },
                        confirmButton = { TextButton(onClick = { confirmNightly = false; vm.toggleEngineNightly() }) { Text(stringResource(R.string.engine_nightly_enable)) } },
                        dismissButton = { TextButton(onClick = { confirmNightly = false }) { Text(stringResource(R.string.cancel)) } },
                    )
                    if (found(q, R.string.history_cap_off)) PickRow({ Text(if (vm.historyCap == 0) stringResource(R.string.history_cap_off) else stringResource(R.string.history_cap, vm.historyCap)) }, HistoryCapLogic.STEPS, vm.historyCap, { v -> Text(if (v == 0) stringResource(R.string.history_cap_off) else stringResource(R.string.history_cap, v)) }, { vm.nextHistoryCap() })
                }
            }
            2 -> {
                GroupTitle(R.string.g_startup)
                Section {
                    CycleRow(vm.startTab != 0, { vm.nextStartTab() }, {
                        Text(stringResource(R.string.start_tab, stringResource(when (vm.startTab) { 1 -> R.string.tab_browser; 2 -> R.string.tab_downloads; else -> R.string.tab_new })))
                    })
                }
                GroupTitle(R.string.g_theme)
                ThemeCards(vm.themeMode) { vm.setTheme(it) }
                Section {
                    SwitchRow(vm.animatedBg, { vm.toggleAnimatedBg() }, { Text(stringResource(R.string.animated_bg)) })
                    PickRow({ Text(stringResource(R.string.browser_layout_label, stringResource(browserLayoutNameRes(vm.browserLayout)))) },
                        BrowserLayout.values().toList(), vm.browserLayout,
                        { v -> Text(stringResource(R.string.browser_layout_label, stringResource(browserLayoutNameRes(v)))) }, { vm.nextBrowserLayout() })
                }
            }
            3 -> {
                GroupTitle(R.string.g_folders)
                var rootText by remember { mutableStateOf(vm.rootFolder) }
                OutlinedTextField(
                    value = rootText, onValueChange = { rootText = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.root_folder)) },
                    trailingIcon = {
                        TextButton(onClick = {
                            rootText = vm.saveRootFolder(rootText)
                            Toast.makeText(ctx, ctx.getString(R.string.root_saved, rootText), Toast.LENGTH_SHORT).show()
                        }) { Text(stringResource(R.string.proxy_save)) }
                    },
                )
                Section {
                    PickRow({ Text(stringResource(R.string.name_style, stringResource(when (vm.nameStyle) {
                            NameStyle.TITLE -> R.string.ns_title
                            NameStyle.UPLOADER_TITLE -> R.string.ns_uploader_title
                            NameStyle.TITLE_UPLOADER -> R.string.ns_title_uploader
                        }))) }, NameStyle.values().toList(), vm.nameStyle, { v -> Text(stringResource(R.string.name_style, stringResource(when (v) {
                            NameStyle.TITLE -> R.string.ns_title
                            NameStyle.UPLOADER_TITLE -> R.string.ns_uploader_title
                            NameStyle.TITLE_UPLOADER -> R.string.ns_title_uploader
                        }))) }, { vm.nextNameStyle() })
                    SwitchRow(vm.byChannel, { vm.toggleByChannel() }, { Text(stringResource(R.string.by_channel)) })
                    SwitchRow(vm.byMonth, { vm.toggleByMonth() }, { Text(stringResource(R.string.by_month)) })
                    SwitchRow(vm.datePrefix, { vm.toggleDatePrefix() }, { Text(stringResource(R.string.date_prefix)) })
                    SwitchRow(vm.cleanNames, { vm.toggleCleanNames() }, { Text(stringResource(R.string.clean_names)) })
                }
                GroupTitle(R.string.g_cleanup)
                Section {
                    SwitchRow(vm.trashBin, { vm.toggleTrashBin() }, { Text(stringResource(R.string.trash_bin)) })
                    PickRow({ Text(
                            if (vm.retention == 0) stringResource(R.string.retention_off)
                            else stringResource(R.string.retention_days, vm.retention)
                        ) }, RetentionLogic.STEPS, vm.retention, { v -> Text(
                            if (v == 0) stringResource(R.string.retention_off)
                            else stringResource(R.string.retention_days, v)
                        ) }, { vm.nextRetention() })
                    PickRow({ Text(if (vm.fileCleanDays == 0) stringResource(R.string.file_clean_off) else stringResource(R.string.file_clean_days, vm.fileCleanDays)) }, FileCleanLogic.STEPS, vm.fileCleanDays, { v -> Text(if (v == 0) stringResource(R.string.file_clean_off) else stringResource(R.string.file_clean_days, v)) }, { vm.nextFileClean() })
                    PickRow({ Text(if (vm.quotaGb == 0) stringResource(R.string.quota_off) else stringResource(R.string.quota_gb, vm.quotaGb)) }, QuotaLogic.STEPS, vm.quotaGb, { v -> Text(if (v == 0) stringResource(R.string.quota_off) else stringResource(R.string.quota_gb, v)) }, { vm.nextQuota() })
                    SwitchRow(false, { vm.clearCache() }, { Text(stringResource(R.string.clear_cache)) })
                }
            }
            4 -> {
                GroupTitle(R.string.g_search_src)
                Section {
                    PickRow({ Text(stringResource(R.string.search_source, vm.searchSource.label)) }, SearchSource.values().toList(), vm.searchSource, { v -> Text(stringResource(R.string.search_source, v.label)) }, { vm.nextSearchSource() })
                }
                GroupTitle(R.string.g_account)
                Section {
                    SwitchRow(vm.hasCookies, {
                        if (vm.hasCookies) { vm.clearCookies(); Toast.makeText(ctx, R.string.cookies_removed, Toast.LENGTH_SHORT).show() }
                        else cookiePicker.launch(arrayOf("text/plain", "text/*", "application/octet-stream"))
                    }, { Text(stringResource(if (vm.hasCookies) R.string.cookies_on else R.string.cookies_import)) })
                }
                GroupTitle(R.string.g_proxy)
                var proxyText by remember { mutableStateOf(vm.proxy ?: "") }
                OutlinedTextField(
                    value = proxyText, onValueChange = { proxyText = it },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.proxy)) }, placeholder = { Text("socks5://127.0.0.1:1080") },
                    trailingIcon = {
                        TextButton(onClick = {
                            val ok = vm.saveProxy(proxyText)
                            Toast.makeText(ctx, when {
                                !ok -> R.string.proxy_invalid
                                proxyText.isBlank() -> R.string.proxy_cleared
                                else -> R.string.proxy_saved
                            }, Toast.LENGTH_SHORT).show()
                            if (ok) proxyText = vm.proxy ?: ""
                        }) { Text(stringResource(R.string.proxy_save)) }
                    },
                )
            }
            5 -> SubscriptionsSection(vm)
            6 -> MaintenanceSection()
            7 -> PrivacySection(vm)
            8 -> StoragePage(vm)
        }
    }
}

@Composable
internal fun SettingsGroup(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(vertical = 4.dp)) { content() }
    }
}

@Composable
internal fun SettingsItem(icon: ImageVector, title: Int, sub: Int, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(ZestSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = accent)
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(sub), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

