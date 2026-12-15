package fr.swucollection.app

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun rememberCollectionFilter(key: String, fallback: String): MutableState<String> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("collection_filters", 0) }
    val state = remember(key) {
        if (key == "groupVersions" && AppChannel.supportsExperience(context.packageName) &&
            !prefs.getBoolean("visual_family_default", false)) {
            prefs.edit().putString(key, "true").putBoolean("visual_family_default", true).apply()
        }
        mutableStateOf(prefs.getString(key, fallback) ?: fallback)
    }
    LaunchedEffect(state.value) { prefs.edit().putString(key, state.value).apply() }
    return state
}

/** Search is cleared independently; grouping and visual mode are display preferences. */
internal fun collectionFilterCount(set: String, language: String, scope: String, sort: CollectionPriceSort, version: CollectionVersion = CollectionVersion.ALL): Int =
    listOf(set != "Toutes", language != "Toutes", scope == "Doublons", sort != CollectionPriceSort.CATALOG, version != CollectionVersion.ALL).count { it }
