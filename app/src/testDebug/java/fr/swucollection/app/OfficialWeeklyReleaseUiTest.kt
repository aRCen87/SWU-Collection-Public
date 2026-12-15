package fr.swucollection.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Same real MainActivity and bundled catalog as released app, with disposable synthetic stock. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w360dp-h780dp-320dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OfficialWeeklyReleaseUiTest {
    @get:Rule(order=0) val fixture=object:ExternalResource() {
        override fun before() {
            val context=org.robolectric.RuntimeEnvironment.getApplication()
            runCatching { androidx.work.WorkManager.initialize(context,androidx.work.Configuration.Builder().build()) }
            assertTrue(CatalogSyncWorker.importBundled(context))
            ScanPrintCatalogue.initialize(context)
            context.getSharedPreferences("collection_filters",0).edit().putString("collectionScope","Toutes les cartes")
                .putString("collectionSetFilter","SOR").putString("language","FR").putString("collectionView","Visuel")
                .putString("groupVersions","false").putBoolean("visual_family_default",true).commit()
            coil.Coil.setImageLoader(coil.ImageLoader.Builder(context).allowHardware(false).build())
            CollectionDatabase(context).use { database ->
                val card=database.catalogCardsForSet("SOROP").first{it.number=="012"}
                database.addOrIncrement(card.name,card.setCode,card.number,"Foil","FR",3)
                database.addOrIncrement(card.name,card.setCode,card.number,"Foil","EN",4)
                database.addOrIncrement(card.name,card.setCode,card.number,"Weekly Play","FR",2)
                for(print in database.catalogCardsForSet("SOROP")) {
                    javaClass.getResourceAsStream("/scan/portrait.jpg")?.use { file ->
                        val bytes=file.readBytes()
                        listOf(print.imageUrl,CardLanguageArtwork.displayFace(context,print,"FR","Foil").first,
                            CardLanguageArtwork.displayFace(context,print,"FR","Weekly Play").first)
                            .distinct().filter{it.startsWith("https://")}.forEach { OfflineImages.saveBytes(context,it,bytes) }
                    }
                }
            }
        }
    }
    @get:Rule(order=1) val ui=createAndroidComposeRule<MainActivity>()

    @Test fun coverUsesFrenchWeeklyFoilStock()=checkFilter()
    @Test @Config(qualifiers="w840dp-h700dp-336dpi") fun innerFoldUsesFrenchWeeklyFoilStock()=checkFilter()
    private fun checkFilter() {
        ui.waitUntil(20000) { ui.onAllNodesWithText("MA COLLECTION").fetchSemanticsNodes().isNotEmpty() ||
            ui.onAllNodesWithContentDescription("Collection").fetchSemanticsNodes().isNotEmpty() }
        val shortcut=ui.onAllNodesWithContentDescription("Collection").fetchSemanticsNodes().isNotEmpty()
        if(shortcut)ui.onAllNodesWithContentDescription("Collection").onLast().performClick()
        else ui.onAllNodesWithText("MA COLLECTION").onFirst().performScrollTo().performClick()
        ui.onAllNodesWithText("Filtres",substring=true).onFirst().performClick()
        ui.onNodeWithText("Version : Toutes les versions").performScrollTo().performClick()
        ui.onNodeWithText("Weekly Play Foil").performClick()
        ui.onNodeWithText("Voir les cartes").performClick()
        val stock=hasContentDescription("Réapprovisionnement, 3 exemplaire(s)")
        ui.waitUntil(20000) { ui.onAllNodes(stock).fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(stock).assertExists()
        ui.onAllNodesWithContentDescription("Réapprovisionnement, 9 exemplaire(s)").assertCountEquals(0)
    }
}
