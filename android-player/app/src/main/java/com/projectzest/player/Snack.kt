package com.projectzest.player

import android.content.Context
import android.widget.Toast

/**
 * رسائل التأكيد الموحّدة: Snackbar بدل Toast (الـ host في MainActivity بيربطها). لو الـ host مش جاهز (مثلًا
 * الشاشة اتقفلت) بترجع لـ Toast عشان الرسالة متضيعش.
 */
object ZestMsg {
    internal var say: ((String) -> Unit)? = null
    internal var undo: ((String, () -> Unit) -> Unit)? = null

    fun show(ctx: Context, msg: String) {
        val s = say
        if (s != null) s(msg) else Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    /** رسالة بزرار "تراجع". [onUndo] بيتنفّذ لو المستخدم ضغطه. */
    fun showWithUndo(ctx: Context, msg: String, onUndo: () -> Unit) {
        val u = undo
        if (u != null) u(msg, onUndo) else Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }
}

/** بدّل المفضّلة؛ ولو الأغنية بتتشال منها بتظهر رسالة فيها "تراجع". */
fun toggleFavWithUndo(ctx: Context, store: Store, id: Long) {
    val was = id in store.favorites
    store.toggleFav(id)
    if (was) ZestMsg.showWithUndo(ctx, ctx.getString(R.string.removed_from_favorites)) {
        if (id !in store.favorites) store.toggleFav(id)
    }
}
