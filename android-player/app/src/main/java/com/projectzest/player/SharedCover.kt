@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.projectzest.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/*
 * انتقال الغلاف (shared element) بين الـ mini player وشاشة التشغيل.
 * [SharedCoverHost] بيلفّ الـ AnimatedContent، و[AnimScopeProvider] جوّاه بيدّي كل شاشة الـ scope بتاعها،
 * و[coverShared] بتتحط على غلاف الـ mini player وغلاف شاشة التشغيل (نفس المفتاح). برّه الـ host بتبقى من غير أثر.
 */
private val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
private val LocalAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

private const val COVER_KEY = "now-playing-cover"

@Composable
fun SharedCoverHost(content: @Composable () -> Unit) {
    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSharedScope provides this) { content() }
    }
}

@Composable
fun AnimScopeProvider(scope: AnimatedVisibilityScope, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAnimScope provides scope) { content() }
}

/** حطّها أول modifier على الغلاف (قبل size/clip). */
@Composable
fun Modifier.coverShared(): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    val self = this
    return with(shared) { self.sharedElement(rememberSharedContentState(key = COVER_KEY), animatedVisibilityScope = anim) }
}
