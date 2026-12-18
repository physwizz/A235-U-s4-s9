package com.projectzest.log

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * سلّم أحجام الخط الموحّد (بدل أرقام متفرّقة 10/11/13/17/20 في الكود). الحد الأدنى 12sp.
 * خط اللوج نفسه (LogFont) منفصل وبيتحكم فيه المستخدم من A− / A+.
 */
object ZSize {
    val Caption = 12.sp
    val Body = 14.sp
    val Lead = 16.sp
    val Title = 18.sp
    val Headline = 22.sp
    val Display = 36.sp
}

/**
 * الخطوط. من غير ملفات خط بيرجع لخطوط النظام. عشان تفعّل خطك حط ملفات TTF/OTF في `res/font/` بالأسماء دي
 * (أسماء صغيرة بس) وهتتلقط لوحدها من غير تعديل كود:
 *  - `zest_sans_regular` و`zest_sans_medium` و`zest_sans_bold`  ← واجهة عربي/إنجليزي (مثلاً IBM Plex Sans Arabic أو Cairo)
 *  - `zest_mono_regular` و`zest_mono_bold`  ← عرض اللوج (مثلاً JetBrains Mono)
 * بنستخدم getIdentifier عشان البناء ما يقعش لو الملفات مش موجودة.
 */
object ZestFonts {
    @Volatile var sans: FontFamily = FontFamily.Default; private set
    @Volatile var mono: FontFamily = FontFamily.Monospace; private set
    @Volatile var hasSans: Boolean = false; private set

    private fun id(ctx: Context, name: String) = ctx.resources.getIdentifier(name, "font", ctx.packageName)

    fun init(ctx: Context) {
        val app = ctx.applicationContext
        val sr = id(app, "zest_sans_regular")
        if (sr != 0) {
            val sm = id(app, "zest_sans_medium").takeIf { it != 0 } ?: sr
            val sb = id(app, "zest_sans_bold").takeIf { it != 0 } ?: sr
            sans = FontFamily(Font(sr, FontWeight.Normal), Font(sm, FontWeight.Medium), Font(sm, FontWeight.SemiBold), Font(sb, FontWeight.Bold))
            hasSans = true
        }
        val mr = id(app, "zest_mono_regular")
        if (mr != 0) {
            val mb = id(app, "zest_mono_bold").takeIf { it != 0 } ?: mr
            mono = FontFamily(Font(mr, FontWeight.Normal), Font(mb, FontWeight.Bold))
        }
    }
}

/** خط عرض اللوج والـ trace (monospace). بدّله من [ZestFonts] مش من كل مكان. */
val LogMono: FontFamily get() = ZestFonts.mono
