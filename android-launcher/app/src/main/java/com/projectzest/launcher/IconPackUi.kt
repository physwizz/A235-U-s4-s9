package com.projectzest.launcher

import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** اختيار حزمة الأيقونات (بتظهر في الإعدادات ← المظهر ← الأيقونات). */
@Composable
fun IconPackPicker(vm: LauncherViewModel) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val packs = remember { IconPacks.installed(ctx) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("حزمة الأيقونات", "Icon pack"), color = look.p.onVariant, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(selected = vm.iconPack.isEmpty(), onClick = { vm.chooseIconPack("") }, label = { Text(tr("الأصلية", "Default")) })
            packs.forEach { p ->
                FilterChip(selected = vm.iconPack == p.pkg, onClick = { vm.chooseIconPack(p.pkg) }, label = { Text(p.label) })
            }
        }
        if (packs.isEmpty()) {
            Text(
                tr("مفيش حزم أيقونات متثبتة. نزّل حزمة بصيغة ADW أو Nova من المتجر وارجع هنا.", "No icon packs installed. Install an ADW/Nova-style pack from the store."),
                color = look.p.onVariant, fontSize = 13.sp,
            )
        }
    }
}
