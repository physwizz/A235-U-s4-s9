package com.projectzest.site

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

// Android Studio previews for the shared states, so they can be checked in light / dark, Arabic (RTL) and a big font
// without running the app. Each preview shows the three states every list needs: loading, empty, failed.

@Composable
private fun States() {
    MaterialTheme {
        Surface {
            Column(Modifier.padding(16.dp)) {
                SkeletonCards(count = 2)
                ZEmpty("Nothing here yet", "Check back later.", "Refresh", onAction = {})
                ZErrorRetry("Couldn't load the list.", "Try again") {}
                LoadMore(shown = 10, total = 45, label = "Load more") {}
            }
        }
    }
}

@Preview(name = "Light", showBackground = true)
@Composable
private fun StatesLight() = States()

@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StatesDark() = States()

@Preview(name = "Arabic RTL", showBackground = true, locale = "ar")
@Composable
private fun StatesArabic() = States()

@Preview(name = "Big font", showBackground = true, fontScale = 1.6f)
@Composable
private fun StatesBigFont() = States()

@Preview(name = "Long page", showBackground = true, heightDp = 640)
@Composable
private fun LongPage() {
    MaterialTheme {
        Surface {
            Page(refreshing = false, onRefresh = {}) {
                Title("Long list")
                repeat(30) { ZCard { Muted("Row $it") } }
                LoadMore(shown = 30, total = 45, label = "Load more") {}
            }
        }
    }
}
