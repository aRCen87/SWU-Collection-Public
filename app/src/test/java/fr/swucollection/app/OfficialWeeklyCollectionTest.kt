package fr.swucollection.app

import android.app.Application
import android.content.Context
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.zip.GZIPInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=Application::class)
class OfficialWeeklyCollectionTest {
    private lateinit var context: Context
    private lateinit var db: CollectionDatabase
    private val sor = CatalogCard("SOROP","012","Réapprovisionnement","Événement","Commune")
    private val shd = CatalogCard("SHDOP","013","Poursuite Acharnée","Événement","Rare")
    private val sorOnly = CatalogCard("SOROP","001","Infanterie de Marine","Unité terrestre","Commune")
    private val base = CatalogCard("SOR","126","Réapprovisionnement","Événement","Commune")

    @Before fun init() {
        context=RuntimeEnvironment.getApplication()
        context.deleteDatabase("swu_collection.db")
        ScanPrintCatalogue.initialize(context)
        db=CollectionDatabase(context)
    }
    @After fun close() { db.close(); context.deleteDatabase("swu_collection.db") }

    @Test fun strictParserRejectsMixedLabelsWhileThePublisherKeepsOnlySupportedTreatments() {
        val mixed="""{"format":"SWU_PRINT_FINISHES","cards":{
            "SOR:236":["Foil","Normale","invented","Foil"],
            "SOROP:012":["Foil","Weekly Play","GC Prize Wall Foil"],
            "ZZ:001":["invented"]
        }}"""
        assertTrue(runCatching { ScanPrintCatalogue.parse(mixed) }.exceptionOrNull() is IllegalArgumentException)
        val tolerant=ScanPrintCatalogue.parsePublisherAsset(mixed)
        assertEquals(listOf("Normale","Foil"),tolerant["SOR:236"])
        assertEquals(setOf("Weekly Play","Foil"),tolerant["SOROP:012"]?.toSet())
        assertFalse("ZZ:001" in tolerant)
        val invalidShape="""{"format":"SWU_PRINT_FINISHES","cards":{"SOR:236":{}}}"""
        assertTrue(runCatching { ScanPrintCatalogue.parsePublisherAsset(invalidShape) }.isFailure)
    }

    @Test fun shippedCatalogueSurvivesUnrecognizedEventFinishInAnotherRow() {
        val asset = try { context.assets.open("card-print-finishes.json") }
            catch (_: java.io.FileNotFoundException) { context.assets.open("card-print-finishes.json.gz") }
        val raw=asset.buffered().use { stream ->
            stream.mark(2); val gzipped=stream.read()==0x1f && stream.read()==0x8b; stream.reset()
            (if (gzipped) GZIPInputStream(stream) else stream).bufferedReader().use { it.readText() }
        }
        assertTrue(raw.contains("GC Prize Wall Foil"))
        val recognized=ScanPrintCatalogue.parsePublisherAsset(raw)
        assertTrue(recognized.size > 8000)
        for ((set,interval) in listOf("SOROP" to (12..20), "SHDOP" to (13..20))) {
            val actual=recognized.filter { (k,f)->k.startsWith(set+":")&&"Foil" in f }.keys
            assertEquals(interval.map{ set+":"+it.toString().padStart(3,'0') }.toSet(),actual)
        }
        assertEquals(setOf("Weekly Play","Foil"),ScanVariants.detect(sor).choices.toSet())
        assertEquals(setOf("Weekly Play","Foil"),ScanVariants.detect(shd).choices.toSet())
        assertEquals(listOf("Weekly Play"),ScanVariants.detect(sorOnly).choices)
        assertFalse(CollectionVersion.WEEKLY_FOIL.matchesPrint(sorOnly))
    }

    @Test fun selectedVersionControlsOwnedMissingLanguageAndDefaultWithoutCloningPrints() {
        repeat(2){ changeQuickStock(db,sor,"FR","Weekly Play",1) }
        changeQuickStock(db,sor,"EN","Foil",1)
        val catalog=listOf(sor,shd,sorOnly,base)
        val details=CardDetails(emptyMap())
        val filtered=CollectionVersion.WEEKLY_FOIL
        assertEquals(listOf(sor),UnifiedCollection.catalogCards(catalog,db.allCards(),"Toutes les cartes","SOR","FR","",details,filtered))
        assertEquals(listOf(sor),UnifiedCollection.catalogCards(catalog,db.allCards(),"Manquantes","SOR","FR","",details,filtered))
        assertTrue(UnifiedCollection.catalogCards(catalog,db.allCards(),"Manquantes","SOR","EN","",details,filtered).isEmpty())
        changeQuickStock(db,sor,"FR","Foil",1)
        assertTrue(UnifiedCollection.catalogCards(catalog,db.allCards(),"Manquantes","SOR","FR","",details,filtered).isEmpty())
        assertEquals(1,UnifiedCollection.quantities(db.allCards(),"FR",filtered)["SOROP:012"])
        assertEquals(2,UnifiedCollection.quantities(db.allCards(),"Toutes",filtered)["SOROP:012"])
        assertEquals(2,UnifiedCollection.quantities(db.allCards(),"FR",CollectionVersion.WEEKLY)["SOROP:012"])
        assertEquals("Foil",filtered.defaultFinish(sor))
        assertEquals(2, collectionFilterCount("SOR","FR","Possédées",CollectionPriceSort.CATALOG))
        assertEquals(3, collectionFilterCount("SOR","FR","Possédées",CollectionPriceSort.CATALOG,filtered))
    }

    @Test fun nativeAcceptedTradeThenExactEditSurvivesCloseAndJsonRestoreWithReceipt() {
        repeat(2){ changeQuickStock(db,sor,"FR","Foil",1) }
        repeat(3){ changeQuickStock(db,sor,"FR","Weekly Play",1) }
        repeat(4){ changeQuickStock(db,sor,"EN","Foil",1) }
        val offer=CommunitySocial.encodeTrade(listOf(TradeSelection(DeckConstruction.reference(sor),1,"FR","Foil")))
        val wanted=CommunitySocial.encodeTrade(listOf(TradeSelection(DeckConstruction.reference(shd),2,"FR","Foil")))
        val trade=PlayerTrade("synthetic-trade",listOf("mine","other"),"mine","accepted",offer,wanted,0L)
        val catalog=listOf(sor,shd)
        assertTrue(db.applyConfirmedTrade("mine",trade,catalog))
        assertNotNull(changeQuickStock(db,shd,"FR","Foil",-1))
        fun check() {
            assertEquals(1,quickStockQuantity(db.allCards(),sor,"FR","Foil"))
            assertEquals(1,quickStockQuantity(db.allCards(),shd,"FR","Foil"))
            assertEquals(3,quickStockQuantity(db.allCards(),sor,"FR","Weekly Play"))
            assertEquals(4,quickStockQuantity(db.allCards(),sor,"EN","Foil"))
            assertTrue(db.tradeApplied("mine",trade.id))
            assertFalse(db.applyConfirmedTrade("mine",trade,catalog))
        }
        db.close(); db=CollectionDatabase(context)
        check()
        val exported=db.exportJson()
        db.close()
        assertTrue(context.deleteDatabase("swu_collection.db"))
        db=CollectionDatabase(context)
        assertTrue(db.allCards().isEmpty())
        db.importJson(exported,true)
        db.close(); db=CollectionDatabase(context)
        check()
    }
}
