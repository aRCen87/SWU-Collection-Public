package fr.swucollection.app

import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle

import android.os.Bundle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import android.net.Uri
import java.io.OutputStreamWriter
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.animation.Crossfade
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.window.Dialog
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var startupError by mutableStateOf<String?>(null)
    private var optionalDetails: CardDetails? = null
    private var recoveryOnly by mutableStateOf(false)
    private val updateNavigationRequest = mutableIntStateOf(0)
    private val previewDownloadRequest = mutableIntStateOf(0)
    private val foregroundRequest = mutableIntStateOf(0)
    private val communityRequest = mutableStateOf<Pair<Int, String>?>(null)

    private fun handleCommunityIntent(intent: Intent) {
        CommunityNotifications.destination(this, intent)?.let { tab ->
            communityRequest.value = ((communityRequest.value?.first ?: 0) + 1) to tab
        }
    }

    override fun onStop() {
        CommunityLiveConnection.activityVisible=false
        if (AppChannel.supportsExperience(packageName)) AutomaticBackupWorker.enqueue(applicationContext)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCommunityIntent(intent)
        if (intent.action == UpdateNotifications.ACTION_OPEN_UPDATES) updateNavigationRequest.intValue++
        if (PreviewUpdateNotifications.consumeDownloadRequest(this, intent)) {
            updateNavigationRequest.intValue++
            previewDownloadRequest.intValue++
        }
    }

    override fun onResume() {
        super.onResume()
        CommunityLiveConnection.activityVisible=true
        CommunityLiveConnection.refresh(this)
        foregroundRequest.intValue++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(AppChannel.supportsExperience(packageName)) enableEdgeToEdge(statusBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        if (AppChannel.supportsExperience(packageName)) {
            CommunityBackground.install(applicationContext)
            lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) { CommunityBackground.refresh(applicationContext); delay(30_000) }
            } }
        }
        handleCommunityIntent(intent)
        val database = CollectionDatabase(this)
        runCatching {
            database.readableDatabase
            ScanPrintCatalogue.initialize(this)
            CatalogSyncWorker.schedulePeriodic(this)
            UpdateCheckWorker.schedule(this)
            LegalitySync.initialize(applicationContext)
            LegalitySyncWorker.schedule(this)
        }.onFailure { startupError = "Le démarrage a rencontré un problème. Tes données restent sur ce téléphone."; recoveryOnly = true }
        optionalDetails = runCatching { CardDetails.load(this) }.getOrElse {
            startupError = "Les détails des cartes n’ont pas pu être chargés. Tu peux sauvegarder ta collection ou continuer avec les fonctions essentielles."
            CardDetails.empty()
        }
        if (intent.action == UpdateNotifications.ACTION_OPEN_UPDATES) updateNavigationRequest.intValue++
        if (PreviewUpdateNotifications.consumeDownloadRequest(this, intent)) {
            updateNavigationRequest.intValue++
            previewDownloadRequest.intValue++
        }
        setContent {
            val swuColors = darkColorScheme(
                primary = Color(0xFFFFD47D),
                onPrimary = Color(0xFF172033),
                primaryContainer = Color(0xFF213951),
                onPrimaryContainer = Color(0xFFFFD47D),
                secondary = Color(0xFF75C9D6),
                onSecondary = Color(0xFF10202A),
                secondaryContainer = Color(0xFF112842),
                onSecondaryContainer = Color(0xFF75C9D6),
                background = Color(0xFF050D1A),
                onBackground = Color(0xFFF3F5FA),
                surface = Color(0xFF0B1B2D),
                onSurface = Color(0xFFF3F5FA),
                surfaceVariant = Color(0xFF112842),
                surfaceContainerLowest = Color(0xFF050D1A),
                surfaceContainerLow = Color(0xFF0B1B2D),
                surfaceContainer = Color(0xFF0B1B2D),
                surfaceContainerHigh = Color(0xFF112842),
                surfaceContainerHighest = Color(0xFF17324D),
                onSurfaceVariant = Color(0xFFB4C0D4),
                outline = Color(0xFF9C7941),
                outlineVariant = Color(0xFF66583D)
            )
            MaterialTheme(colorScheme = if (AppChannel.supportsExperience(packageName)) swuColors.copy(
                primary = PremiumGold, surface = PremiumNavy, surfaceContainer = PremiumNavy,
                surfaceContainerLow = PremiumNavy, surfaceContainerHigh = Color(0xFF142235),
                outline = PremiumGold.copy(alpha = .38f), outlineVariant = Color(0xFF354255)) else swuColors) {
                CompositionLocalProvider(LocalContentColor provides swuColors.onBackground, LocalReducedMotion provides rememberReducedMotion()) {
                    if (startupError != null) {
                        StartupRecoveryPanel(database, startupError.orEmpty(), canContinue = !recoveryOnly,
                            onContinue = { startupError = null }, onRetry = { recreate() })
                    } else CollectionScreen(
                        details = optionalDetails ?: CardDetails.empty(),
                        database = database,
                        updateNavigationRequest = updateNavigationRequest.intValue,
                        previewDownloadRequest = previewDownloadRequest.intValue,
                        foregroundRequest = foregroundRequest.intValue,
                        communityNavigationRequest = communityRequest.value,
                        onExport = { uri ->
                            if (uri != null) contentResolver.openOutputStream(uri)?.use { output ->
                                OutputStreamWriter(output, Charsets.UTF_8).use { it.write(database.exportCsv()) }
                            }
                        },
                        onSyncCatalog = { onResult ->
                            lifecycleScope.launch {
                                val success = withContext(Dispatchers.IO) {
                                    CatalogSyncWorker.syncRemote(applicationContext)
                                }
                                onResult(success)
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CollectionScreen(
    details: CardDetails,
    database: CollectionDatabase,
    onExport: (Uri?) -> Unit,
    onSyncCatalog: (onResult: (Boolean) -> Unit) -> Unit,
    updateNavigationRequest: Int = 0,
    previewDownloadRequest: Int = 0,
    foregroundRequest: Int = 0,
    communityNavigationRequest: Pair<Int, String>? = null
) {
    var cards by remember { mutableStateOf(database.allCards()) }
    var collectionRevision by remember { mutableIntStateOf(0) }
    var personalLists by remember { mutableStateOf(database.cardLists()) }
    CommunityPresenceHost()
    val deckContext = LocalContext.current
    val privateLayout = AppChannel.supportsExperience(deckContext.packageName)
    val homeStore = remember(deckContext) { HomeLayoutStore(deckContext) }
    var homeLayout by remember { mutableStateOf(homeStore.read()) }
    var homeEditing by remember { mutableStateOf(false) }
    var firstStepsOpen by rememberSaveable { mutableStateOf(false) }
    val deckStore = remember(deckContext) { DeckStore(deckContext) }
    var savedDecks by remember { mutableStateOf(deckStore.all()) }
    val deckPins = remember(deckContext) { DeckPins(deckContext) }
    var pinnedDecks by remember { mutableStateOf(deckPins.all()) }
    var exportingDeckId by rememberSaveable { mutableStateOf<String?>(null) }
    var preparingDeckId by rememberSaveable { mutableStateOf<String?>(null) }
    val preparingDeck = savedDecks.firstOrNull { it.id == preparingDeckId }
    var addingToDeck by remember { mutableStateOf<CatalogCard?>(null) }
    val internetAvailable = rememberInternetAvailable()
    LaunchedEffect(savedDecks) {
        pinnedDecks = runCatching { deckPins.retain(savedDecks.map { it.id }.toSet()) }.getOrDefault(pinnedDecks)
    }
    var editingDeck by remember { mutableStateOf<DeckStore.SavedDeck?>(null) }
    var creatingDeck by remember { mutableStateOf(false) }
    var creatingSeed by rememberSaveable { mutableStateOf<String?>(null) }
    var creatingDraftKey by rememberSaveable { mutableStateOf("new") }
    var importingDeck by remember { mutableStateOf(false) }
    var communityInitialTab by remember { mutableStateOf("Mon profil") }
    var messengerInitialTab by remember { mutableStateOf("Messages") }
    var messengerConversation by remember { mutableStateOf<Pair<PlayerConversation, String>?>(null) }
    var deckMessage by remember { mutableStateOf<String?>(null) }
    var pendingCollectionAdd by remember { mutableStateOf<CollectionAddRequest?>(null) }
    var favoriteRevision by remember { mutableIntStateOf(0) }
    var additionMessage by remember { mutableStateOf<String?>(null) }
    var additionUndoId by remember { mutableStateOf<Long?>(null) }
    var additionThumbnail by remember { mutableStateOf<CatalogCard?>(null) }
    LaunchedEffect(additionMessage, additionUndoId) {
        if (additionMessage != null) { delay(7000); additionMessage = null; additionUndoId = null; additionThumbnail = null }
    }
    var quickCard by remember { mutableStateOf<CatalogCard?>(null) }
    var collectionQuickCard by remember { mutableStateOf<CatalogCard?>(null) }
    var collectionActionHint by remember { mutableStateOf<CardPreviewEntry?>(null) }
    var inventoryAddCard by remember { mutableStateOf<CatalogCard?>(null) }
    var favoriteCard by remember { mutableStateOf<CatalogCard?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
        onResult = onExport
    )
    var sets by remember { mutableStateOf(database.allCatalogSets()) }
    var name by remember { mutableStateOf("") }
    var set by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var variant by remember { mutableStateOf("Normale") }
    var search by rememberCollectionFilter("search", "")
    val navigation = remember { AppNavigation() }
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val selectedSection = UnifiedCollection.section(navigation.current.section)
    val compactCollectionLayout = privateLayout && selectedSection == "Collection" &&
        LocalConfiguration.current.screenHeightDp < 480
    val selectedSet = navigation.current.setCode
    val catalogSearch = navigation.current.catalogSearch
    var menuOpen by remember { mutableStateOf(false) }
    var collectionFiltersOpen by remember { mutableStateOf(false) }
    var catalogSyncMessage by remember { mutableStateOf<String?>(null) }
    val batchContext = LocalContext.current
    val scanBatch = remember { ScanBatchStore(batchContext) }
    var collectionWorkbench by remember { mutableStateOf(false) }
    var scanMode by rememberCollectionFilter("scanModeV3", "Une par une")
    var scanReadToken by remember { mutableIntStateOf(0) }
    var scanLastCard by remember { mutableStateOf<ScanBatchEntry?>(null) }
    var recentScanCards by remember { mutableStateOf<List<ScanBatchEntry>>(emptyList()) }
    LaunchedEffect(scanLastCard) {
        scanLastCard?.let { recentScanCards = (listOf(it) + recentScanCards).take(6) }
    }
    var scanCorrection by remember { mutableStateOf<ScanBatchEntry?>(null) }
    var batchVariant by rememberCollectionFilter("scanVariantMode", "Automatique")
    var batchMessage by remember { mutableStateOf<String?>(null) }
    var scannerOpen by remember { mutableStateOf(false) }
    var scanDeckPicker by remember { mutableStateOf(false) }
    var startDeckScan by remember { mutableStateOf(false) }
    var scanVariantMenuOpen by remember { mutableStateOf(false) }
    var scanCandidate by remember { mutableStateOf<CatalogCard?>(null) }
    var scanLanguage by remember { mutableStateOf(CardLanguages.UNKNOWN) }
    var addingLanguage by remember { mutableStateOf("FR") }
    var editingOwnedLanguage by remember { mutableStateOf<CollectionCard?>(null) }
    var languageError by remember { mutableStateOf<String?>(null) }
    var scanVariant by remember { mutableStateOf("") }
    var scanVariantError by remember { mutableStateOf<String?>(null) }
    var ownershipFilter by rememberCollectionFilter("ownershipFilter", "Toutes")
    var collectionSetFilter by rememberCollectionFilter("collectionSetFilter", "Toutes")
    var collectionView by rememberCollectionFilter("collectionView", "Visuel")
    val quickGridPreferences = LocalContext.current.getSharedPreferences("quick_collection_choices", 0)
    LaunchedEffect(Unit) {
        if (!quickGridPreferences.getBoolean("grid099", false)) {
            if (collectionView == "Gestion") collectionView = "Visuel"
            quickGridPreferences.edit().putBoolean("grid099", true).apply()
        }
    }
    var collectionScaleValue by rememberCollectionFilter("collectionCardScale", "1.0")
    val collectionCardScale = collectionScaleValue.toFloatOrNull()?.coerceIn(.8f, 1.5f) ?: 1f
    var favoriteFilterValue by rememberCollectionFilter("collectionFavoritesOnly", "false")
    val collectionFavoritesOnly = favoriteFilterValue == "true"
    var dimMissingValue by rememberCollectionFilter("dimMissing", "true")
    val dimMissing = dimMissingValue == "true"
    var collectionSilhouettesValue by rememberCollectionFilter("collectionSilhouettes", "false")
    val collectionSilhouettes = collectionSilhouettesValue == "true"
    var savedCollectionSort by rememberCollectionFilter("sort", CollectionPriceSort.CATALOG.name)
    val collectionSort = CollectionPriceSort.entries.firstOrNull { it.name == savedCollectionSort } ?: CollectionPriceSort.CATALOG
    var groupVersionsValue by rememberCollectionFilter("groupVersions", privateLayout.toString())
    val groupVersions = groupVersionsValue == "true"
    var collectionScope by rememberCollectionFilter("collectionScope", "Possédées")
    LaunchedEffect(navigation.current) {
        if (navigation.current.section == "Extensions") {
            collectionSetFilter = navigation.current.setCode ?: "Toutes"
            collectionScope = "Toutes les cartes"
            search = navigation.current.catalogSearch
        }
    }
    var sharingPlayerCard by remember { mutableStateOf<SharedPlayerCard?>(null) }
    var previewSession by remember { mutableStateOf<CardPreviewSession?>(null) }
    var previewPrint by remember { mutableStateOf<CatalogCard?>(null) }
    var previewVariant by remember { mutableStateOf("Normale") }
    var previewLanguage by remember { mutableStateOf("FR") }
    var collectionLanguage by rememberCollectionFilter("language", "Toutes")
    var collectionVersionName by rememberCollectionFilter("version", CollectionVersion.ALL.name)
    val collectionVersion = CollectionVersion.saved(collectionVersionName)
    val displayPrefs = LocalContext.current.getSharedPreferences("leader_view", 0)
    var leaderMode by remember { mutableStateOf(displayPrefs.getString("mode", "flip") ?: "flip") }
    var showReverse by remember { mutableStateOf(false) }
    LaunchedEffect(communityNavigationRequest) {
        if (privateLayout && communityNavigationRequest != null) {
            previewSession = null; favoriteCard = null; scanCandidate = null
            scannerOpen = false; menuOpen = false
            val tab = communityNavigationRequest.second.substringBefore('|')
            if (communityDestination(tab) == "Messagerie") {
                messengerInitialTab = tab; messengerConversation = null
                val thread=communityNavigationRequest.second.substringAfter('|', "")
                if(thread.isNotBlank())runCatching {
                    val service=CommunityService.create(deckContext)?:return@runCatching
                    val row=service.accountStore().collection("conversations").document(thread).get().communityAwait()
                    val members=(row.get("members") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    if(service.uid in members) {
                        val peer=members.firstOrNull{it!=service.uid}.orEmpty()
                        messengerConversation=PlayerConversation(thread,members,row.getTimestamp("updatedAt")?.toDate()?.time?:0) to (service.profile(peer)?.name?:"Discussion")
                    }
                }
            }
            else communityInitialTab = tab
            navigation.navigateTo(communityDestination(tab))
        }
    }


    fun openCollectionActions(card: CatalogCard) {
        collectionActionHint = CardPreviewEntry(card, collectionVersion.defaultFinish(card),
            collectionLanguage.takeIf { it in CardLanguages.supported } ?: card.language)
        quickCard = card
    }
    fun openPreview(card: CatalogCard, visible: List<CardPreviewEntry>, variant: String? = null, language: String = card.language) {
        previewPrint = null
        previewSession = CardPreviewSession.open(CardPreviewEntry(card, variant, language), visible)
        previewLanguage = language
        previewVariant = variant ?: ScanVariants.detect(card).let { it.variant ?: it.choices.firstOrNull() ?: "Normale" }
        showReverse = false
    }
    fun movePreview(delta: Int) {
        val previous = previewSession ?: return
        val next = previous.move(delta)
        if (next.index == previous.index) return
        previewSession = next
        previewPrint = null
        previewLanguage = next.current.language
        previewVariant = next.current.variant ?: ScanVariants.detect(next.current.card).let { it.variant ?: it.choices.firstOrNull() ?: "Normale" }
        showReverse = false
    }

    fun beginNewDeck(card: CatalogCard? = null) {
        creatingDraftKey = "new:" + java.util.UUID.randomUUID().toString()
        creatingSeed = card?.let(DeckConstruction::reference)
        editingDeck = null
        creatingDeck = true
    }

    fun openSavedDeck(saved: DeckStore.SavedDeck) {
        if ((creatingDeck || editingDeck != null) && editingDeck?.id != saved.id) {
            android.widget.Toast.makeText(deckContext, "Ferme le constructeur avant d’ouvrir un autre deck.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        previewSession = null
        creatingDeck = false
        editingDeck = saved
        navigation.navigateTo("Mes decks")
    }
    fun openScanner() {
        navigation.navigateTo("Scanner")
        batchMessage = null
        scanLastCard = null; recentScanCards = emptyList(); scanCorrection = null
        scannerOpen = true
    }
    fun closeScanner() {
        scannerOpen = false
        scanCandidate = null
        scanCorrection = null
        scanVariantMenuOpen = false
        if (scanBatch.entries.isEmpty() && navigation.current.section == "Scanner") navigation.back()
    }

    LaunchedEffect(updateNavigationRequest) {
        if (updateNavigationRequest > 0) {
            if (AppChannel.supportsExperience(deckContext.packageName)) {
                // A notification may arrive while a modal is open. Keep stored batches and drafts.
                scannerOpen = false
                scanCandidate = null
                scanVariantMenuOpen = false
                scanDeckPicker = false
                menuOpen = false
                previewSession = null
                previewPrint = null
                favoriteCard = null
                addingToDeck = null
                importingDeck = false
            }
            navigation.navigateTo("Mises à jour")
        }
    }

    // Dialogs (menu, card preview and camera) dismiss themselves before screen navigation.
    BackHandler(enabled = navigation.canGoBack && !menuOpen && previewSession == null &&
        !scannerOpen && scanCandidate == null && favoriteCard == null) {
        if (selectedSection == "Collection" && collectionFiltersOpen) collectionFiltersOpen = false
        else navigation.back()
    }

    // Keep catalogue queries out of recompositions caused by search typing or quantity edits.
    val catalogBySet = remember(sets) {
        sets.associate { it.code to database.catalogCardsForSet(it.code) }
    }
    val collectionPriceContext = LocalContext.current.applicationContext
    val cardDetails = details
    val allCatalog = remember(catalogBySet) { catalogBySet.values.flatten() }
    var badgeFocus by rememberSaveable { mutableStateOf<String?>(null) }
    val badgeRevision by BadgeChanges.revision.collectAsState()
    var badgeCelebrationSeen by remember { mutableStateOf(emptySet<String>()) }
    val badgeBook by produceState<BadgeCatalogue?>(null) {
        value = withContext(Dispatchers.IO) { BadgeCatalogue.load(deckContext) }
    }
    val badgeProgress by produceState<List<BadgeProgress>>(emptyList(), cards, allCatalog, badgeRevision, badgeBook, foregroundRequest) {
        val book = badgeBook
        if(book != null && allCatalog.isNotEmpty()) value = withContext(Dispatchers.IO) {
            database.resolvePendingBadgeScans(allCatalog,cardDetails)
            database.awardBadges(BadgeEngine.evaluate(book, allCatalog, cards, cardDetails,
                database.badgeEventCounts(), database.badgeAwards()))
        }
    }
    var searchFacets by remember { mutableStateOf(SearchFacets()) }
    val catalogByKey = remember(catalogBySet) {
        catalogBySet.values.flatten().associateBy { MarketPricing.key(it.setCode, it.number) }
    }
    val pricingGoals = remember(collectionRevision) { database.printGoals() }
    val priceRequests = remember(catalogByKey, cards, pricingGoals) {
        collectionPriceRequests(catalogByKey.values.toList(), cards, pricingGoals)
    }
    val collectionQuotes by produceState<Map<String, MarketQuote>>(emptyMap(),
        selectedSection, priceRequests, foregroundRequest) {
        if (selectedSection in listOf("Accueil", "Collection", "Compléter mon set", "Statistiques")) {
            suspend fun load(network: Boolean) = withContext(Dispatchers.IO) {
                priceRequests.map { (card, variant) ->
                    collectionPriceKey(card.setCode, card.number, variant) to runCatching {
                        CardmarketPrices.quote(collectionPriceContext, card, variant, false,
                            allowNetwork = network)
                    }.getOrElse { MarketQuote(null) }
                }.toMap()
            }
            value = load(false)
            value = load(true)
        }
    }
    val legalitySnapshot by LegalitySync.state.collectAsState()
    val legalityContext = LocalContext.current.applicationContext
    LaunchedEffect(foregroundRequest) {
        withContext(Dispatchers.IO) { LegalitySync.refresh(legalityContext) }
    }
    val premierLegality = remember(catalogBySet, legalitySnapshot.rules) {
        PremierLegality(catalogBySet.values.flatten(), legalitySnapshot.rules)
    }
    LaunchedEffect(savedDecks, allCatalog, legalitySnapshot.rules) {
        if(allCatalog.isNotEmpty()) withContext(Dispatchers.IO) {
            savedDecks.filter { DeckConstruction.report(it.deck,cards,allCatalog,cardDetails,legalitySnapshot.rules).issues.isEmpty() }
                .forEach { database.recordBadgeEvent("deck",BadgeEngine.deckSignature(it.deck,allCatalog,cardDetails)) }
        }
    }
    val total = remember(cards) { cards.sumOf { it.quantity } }
    val copiesPerPrint = remember(cards, collectionLanguage, collectionVersion) {
        cards.filter { collectionVersion.owns(it,collectionLanguage) }
            .groupBy { MarketPricing.key(it.setCode,it.number) + ":" + it.variant }
            .mapValues { (_,rows) -> rows.sumOf { it.quantity } }
    }
    val collectionSearchIndex = remember(cards, catalogByKey, cardDetails) {
        CollectionSearchIndex(cards, catalogByKey, cardDetails)
    }
    val visibleCards = remember(collectionSearchIndex, search) { collectionSearchIndex.search(search) }
    fun refresh() {
        collectionRevision++
        cards = database.allCards()
        personalLists = database.cardLists()
        savedDecks = deckStore.all()
        sets = database.allCatalogSets()
    }

    fun undoQuickChange() {
        val expected = additionUndoId
        if (expected != null && database.history().firstOrNull { !it.undone }?.id == expected) {
            runCatching { database.undoLastChange() }.onSuccess { refresh(); additionMessage = "Modification annulée" }
                .onFailure { additionMessage = "Annulation impossible. Consulte l’historique." }
        } else additionMessage = "Une autre modification a eu lieu. Consulte l’historique pour annuler."
        additionUndoId = null; additionThumbnail = null
    }
    fun quickStockChange(card: CatalogCard, language: String, finish: String, delta: Int) {
        runCatching { changeQuickStock(database, card, language, finish, delta) }.onSuccess { id ->
            if (id != null) {
                refresh(); additionUndoId = id; additionThumbnail = card
                additionMessage = "${if (delta > 0) "+1" else "−1"} · ${card.name} · $language · $finish"
            }
        }.onFailure { additionUndoId = null; additionThumbnail = null; additionMessage = it.message ?: "Modification non enregistrée" }
    }

    val appContext = LocalContext.current
    val reflectionPreferences = remember(appContext) {
        appContext.getSharedPreferences(REFLECTION_PREFERENCES, android.content.Context.MODE_PRIVATE)
    }
    var reflectionsEnabled by remember(appContext) {
        mutableStateOf(reflectionPreferences.getBoolean(REFLECTION_ENABLED, true))
    }
    val reducedMotion = LocalReducedMotion.current
    val borderTilt = rememberBorderTilt(reflectionsEnabled && !reducedMotion && selectedSection == "Accueil" &&
        !menuOpen && previewSession == null && !scannerOpen && scanCandidate == null && favoriteCard == null)
    val homeArtworkActive = selectedSection == "Accueil" && !menuOpen && !scannerOpen && scanCandidate == null && previewSession == null
    val homeHeaderProgress = rememberHomeHeaderProgress(homeArtworkActive && !reducedMotion)
    val headerReflection = rememberHeaderReflectionProgress(homeArtworkActive && reflectionsEnabled && !reducedMotion)
    val homeFilmQuote = rememberHomeFilmQuote(homeArtworkActive && !privateLayout)
    val updateScope = rememberCoroutineScope()
    val appUpdates = remember(appContext, database) { AppUpdates(appContext, database) }
    LaunchedEffect(previewDownloadRequest) {
        if (previewDownloadRequest > 0 && appContext.packageName == AppChannel.TEST_PACKAGE) appUpdates.requestPrivateDownload()
    }
    UpdateNotificationPermissionRequest()
    val latestForegroundRequest by rememberUpdatedState(foregroundRequest)
    LaunchedEffect(appUpdates) {
        snapshotFlow { latestForegroundRequest }.collect { appUpdates.check() }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            // Always refresh the catalogue bundled with the installed APK.
            // An older installed database can contain card records without image URLs,
            // and the remote catalogue may be unreachable for a private repository.
            CatalogSyncWorker.importBundled(appContext)
            runCatching { CatalogSyncWorker.syncRemote(appContext) }
        }
        refresh()
    }

    if (privateLayout && selectedSection == "Compteur") {
        MatchCounterPanel(database, onClose = { navigation.back() })
        return
    }
    val deckWorkspace = selectedSection == "Mes decks" && (creatingDeck || editingDeck != null)
    val previewPane: @Composable () -> Unit = {
    var previewFullscreen by remember { mutableStateOf(false) }
    previewSession?.let { session ->
        val card = CardLanguageArtwork.localized(deckContext,previewPrint ?: session.current.card,previewLanguage,previewVariant)
        if (previewFullscreen) FullscreenCardViewer(card, previewLanguage, previewVariant,
            session.hasPrevious, session.hasNext, { movePreview(it) }, { previewFullscreen = false })
        val swipeThreshold = with(LocalDensity.current) { 64.dp.toPx() }
        val swipeCardModifier = Modifier.pointerInput(session.index, swipeThreshold) {
            var distance = 0f
            detectHorizontalDragGestures(
                onDragStart = { distance = 0f },
                onDragCancel = { distance = 0f },
                onDragEnd = {
                    if (distance <= -swipeThreshold) movePreview(1)
                    else if (distance >= swipeThreshold) movePreview(-1)
                    distance = 0f
                },
                onHorizontalDrag = { change, amount ->
                    change.consume()
                    distance += amount
                }
            )
        }
        var compareCards by remember { mutableStateOf(false) }
        val entryScale = rememberCardEntryScale(session.current.card)
        if(compareCards) CompareCardsDialog(card, allCatalog, cardDetails) { compareCards = false }
        val maxArtworkHeight = (LocalConfiguration.current.screenHeightDp.dp * .58f).coerceIn(160.dp, 560.dp)
            Card(modifier = Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = 720.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ListPalette.Background, contentColor = ListPalette.Text),
                border = androidx.compose.foundation.BorderStroke(1.dp, ListPalette.Gold.copy(alpha = .7f))) {
                Column(Modifier.fillMaxWidth().testTag("swu_card_sheet").fillMaxHeight(0.92f).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        IconButton(onClick = { movePreview(-1) }, enabled = session.hasPrevious) {
                            Icon(Icons.Default.ChevronLeft, "Carte précédente")
                        }
                        Text("${session.index + 1} / ${session.entries.size}",
                            modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp)
                        IconButton(onClick = { movePreview(1) }, enabled = session.hasNext) {
                            Icon(Icons.Default.ChevronRight, "Carte suivante")
                        }
                        IconButton(onClick = { previewFullscreen = true }) {
                            Icon(Icons.Default.Fullscreen, "Afficher la carte en plein écran")
                        }
                        IconButton(onClick = { previewSession = null }) {
                            Icon(Icons.Default.Close, "Fermer la carte")
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val hasReverse = DeckConstruction.type(card) in listOf("leader", "chef") &&
                            CardLanguageArtwork.displayFace(deckContext,card,previewLanguage,previewVariant,true).first.isNotBlank()
                        if (hasReverse) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = leaderMode == "stack", onClick = {
                                    leaderMode = if (leaderMode == "stack") "flip" else "stack"
                                    displayPrefs.edit().putString("mode", leaderMode).apply()
                                }, label = { Text("Deux faces") })
                            }
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val imageWidth = maxWidth
                        val landscapeFace = DeckConstruction.type(card) == "base" ||
                            (DeckConstruction.type(card) in listOf("leader", "chef") && !showReverse)
                        val artworkHeight = (imageWidth / if (landscapeFace) 1.4f else (5f / 7f)).coerceAtMost(maxArtworkHeight)
                        if (hasReverse && leaderMode == "stack") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Recto")
                                TransitioningCardArtwork(card, previewVariant, index = session.index,
                                    enabled = AppChannel.supportsExperience(deckContext.packageName),
                                    modifier = Modifier.fillMaxWidth().height((imageWidth / 1.4f).coerceAtMost(maxArtworkHeight)).then(swipeCardModifier))
                                Text("Verso")
                                TransitioningCardArtwork(card, previewVariant, reverse = true, index = session.index,
                                    enabled = AppChannel.supportsExperience(deckContext.packageName),
                                    modifier = Modifier.fillMaxWidth().height((imageWidth * 1.4f).coerceAtMost(maxArtworkHeight)).then(swipeCardModifier))
                            }
                        } else if (hasReverse) {
                            if (AppChannel.supportsExperience(deckContext.packageName)) {
                                TransitioningCardArtwork(card, previewVariant, reverse = showReverse, index = session.index,
                                    enabled = true, modifier = Modifier.fillMaxWidth().height(artworkHeight).graphicsLayer { scaleX = entryScale; scaleY = entryScale }
                                        .then(swipeCardModifier).clickable(onClickLabel = "Retourner la carte") { showReverse = !showReverse })
                            } else Crossfade(targetState = showReverse, label = "Retourner le leader") { reverse ->
                                CardArtwork(card, Modifier.fillMaxWidth().height(artworkHeight).graphicsLayer { scaleX = entryScale; scaleY = entryScale }.then(swipeCardModifier).clickable(onClickLabel = "Retourner la carte") { showReverse = !showReverse }, variant = previewVariant, reverse = reverse)
                            }
                        } else {
                            TransitioningCardArtwork(card, previewVariant, index = session.index,
                                enabled = AppChannel.supportsExperience(deckContext.packageName),
                                modifier = Modifier.fillMaxWidth().height(artworkHeight).graphicsLayer { scaleX = entryScale; scaleY = entryScale }.then(swipeCardModifier))
                        }
                        }
                        Column(Modifier.fillMaxWidth()) {
                            val title = card.name.split(" — ", " – ", limit = 2)
                            Text(title.first(), fontWeight = FontWeight.Bold, fontSize = 22.sp)
                            if (title.size > 1) Text(title[1], color = ListPalette.Secondary)
                            Text("${card.setCode} · ${card.number}", color = ListPalette.Secondary, style = MaterialTheme.typography.labelSmall)
                            CardLegalityBadge(premierLegality.status(card))
                        }
                        Surface(shape = RoundedCornerShape(12.dp), color = ListPalette.Background,
                            border = androidx.compose.foundation.BorderStroke(1.dp, ListPalette.Gold.copy(alpha = .5f))) {
                            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween,
                                itemVerticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                QuickVariantSelectors(card, previewLanguage, previewVariant,
                                    { previewLanguage = it; showReverse = false }, { previewVariant = it })
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    CompactCardQuote(card, previewVariant, refreshKey = collectionQuotes)
                                    var isFavorite by remember(card.setCode, card.number) {
                                        mutableStateOf(MarketPricing.key(card.setCode, card.number) in database.favoriteCardKeys())
                                    }
                                    IconToggleButton(checked = isFavorite, onCheckedChange = { selected ->
                                        runCatching { database.setFavoriteCard(card, selected) }.onSuccess { isFavorite = selected; favoriteRevision++ }
                                    }) { Icon(if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder, "Favori", tint = ListPalette.Gold) }
                                }
                            }
                        }
                        val ownedQuantity = quickStockQuantity(cards, card, previewLanguage, previewVariant)
                        val collectionActions: @Composable () -> Unit = {
                            QuickStockBar(ownedQuantity,
                                previewLanguage in CardLanguages.supported && previewVariant in ScanVariants.detect(card).choices,
                                { delta -> quickStockChange(card, previewLanguage, previewVariant, delta) }, detailed = true)
                            additionMessage?.let { message ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Text(message, Modifier.weight(1f), maxLines = 2, style = MaterialTheme.typography.labelSmall)
                                    if (additionUndoId != null) TextButton(onClick = ::undoQuickChange) { Text("Annuler") }
                                }
                            }
                        }
                        val secondaryTools: @Composable () -> Unit = {
                        val familyStock = remember(card, cards, allCatalog, cardDetails) { DeckCompanion.stock(card, cards, allCatalog, cardDetails) }
                        if (familyStock > (ownedQuantity)) Text("$familyStock au total, autres versions comprises", color = ListPalette.Gold,
                            style = MaterialTheme.typography.bodySmall)
                        CardDeckUsagePanel(card, savedDecks, allCatalog, cardDetails, enabled = !deckWorkspace,
                            onAdd = { quickCard = card }, onOpen = ::openSavedDeck)
                        if(!privateLayout) RelatedPrintsPanel(card, allCatalog, cards, cardDetails, previewVariant, previewLanguage) { related, finish, language ->
                            previewPrint = related
                            previewVariant = finish
                            previewLanguage = language
                            showReverse = false
                        }
                        val inLists = personalLists.count { list -> list.entries.any {
                            it.card.setCode == card.setCode && it.card.number == card.number
                        } }
                        if (inLists > 0) Text("Dans $inLists liste(s)", style = MaterialTheme.typography.bodySmall)
                        Text("${card.setCode} • ${card.number} • ${card.rarity}")
                        if (previewLanguage == CardLanguages.UNKNOWN) Text("Visuel du catalogue : précise la langue pour afficher ta version.",style=MaterialTheme.typography.bodySmall)
                        if (card.imageUrl.isBlank() && previewLanguage in CardLanguages.supported) Text("Le visuel ${CardLanguages.label(previewLanguage).lowercase(java.util.Locale.FRANCE)} n’est pas publié pour cette référence. Un visuel disponible est affiché avec sa langue.", color = ListPalette.Secondary)
                        }
                        collectionActions()
                        HorizontalDivider(color = ListPalette.Gold.copy(alpha = .25f))
                        Text("Variantes", Modifier.fillMaxWidth(), fontWeight = FontWeight.SemiBold,
                            color = ListPalette.Gold)
                        VariantFan(card, allCatalog, cards, cardDetails, previewVariant, previewLanguage, alwaysExpanded = true) { related, finish, language ->
                            previewPrint = related
                            previewVariant = finish
                            previewLanguage = language
                            showReverse = false
                        }
                        CardmarketPricePanel(card, previewVariant)
                        HorizontalDivider(color = ListPalette.Gold.copy(alpha = .25f))
                        Text("Détails et utilisations", Modifier.fillMaxWidth(), fontWeight = FontWeight.SemiBold,
                            color = ListPalette.Gold)
                        secondaryTools()
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { quickCard = card }) { Text("Ajouter à un deck ou une liste") }
                            OutlinedButton(onClick = { compareCards = true }) { Text("Comparer") }
                            OutlinedButton(onClick = {
                                sharingPlayerCard = SharedPlayerCard(card.setCode, card.number, previewLanguage, previewVariant)
                            }) { Text("Partager à des amis") }
                        }

                        }
                }
            }
    }
    }
    val pageScroll = rememberScrollState()
    var bottomBarHeight by remember { mutableIntStateOf(0) }
    val bottomClearance = with(LocalDensity.current) { bottomBarHeight.toDp() } + 8.dp
    val immersiveHome=privateLayout && selectedSection=="Accueil"
    val messengerKeyboardOpen=selectedSection=="Messagerie" && WindowInsets.ime.getBottom(LocalDensity.current)>0
    val updateBanner: @Composable () -> Unit = {
        if (!deckWorkspace && appUpdates.availableVersion != null && selectedSection != "Mises à jour") {
                OutlinedButton(onClick = {
                    navigation.navigateTo("Mises à jour")
                    if (deckContext.packageName == AppChannel.TEST_PACKAGE) updateScope.launch { appUpdates.requestPrivateDownload() }
                }, enabled = !appUpdates.busy, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Mise à jour ${appUpdates.availableVersion} disponible · ${if (deckContext.packageName == AppChannel.TEST_PACKAGE) "Ouvrir" else "Télécharger"}")
                }
            }
    }
    AdaptiveWorkspace(enabled = privateLayout && selectedSection in listOf("Collection", "Extensions", "Recherche"),
        hasDetail = previewSession != null, onClose = { previewSession = null }, detail = previewPane,
        dismissOnOutside = !privateLayout) {
    Box(Modifier.fillMaxSize().background(Color(0xFF030A17))
        .then(if(immersiveHome) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier.safeDrawingPadding()).imePadding()
        .then(if (privateLayout) Modifier.semantics { testTagsAsResourceId = true }
            .testTag("swu_content_window") else Modifier)) {
        Box(Modifier.fillMaxSize().background(PremiumHomeBackground))
        Column(
            Modifier.align(androidx.compose.ui.Alignment.TopCenter)
                .then(if (privateLayout && !immersiveHome) Modifier.widthIn(max = when (selectedSection) {
                    "Accueil" -> 600.dp
                    "Collection", "Extensions", "Mes decks", "Mes proxies", "Mes listes", "Hauts faits" -> 1000.dp
                    else -> 760.dp
                }) else Modifier)
                .fillMaxSize().padding(bottom = if (deckWorkspace || selectedSection == "Messagerie") 0.dp else bottomClearance).then(
                if (selectedSection in listOf("Collection", "Extensions", "Mes decks", "Mes proxies", "Mes listes", "Compléter mon set", "Échanges", "Recherche", "Historique", "Hauts faits", "Tournois & Méta", "Prêts", "Messagerie"))
                    Modifier else Modifier.verticalScroll(pageScroll)
            ).then(if(immersiveHome) Modifier else if(selectedSection=="Messagerie")Modifier.padding(messengerContentPadding()) else Modifier.padding(horizontal = 16.dp, vertical = 10.dp)),
            horizontalAlignment=if(immersiveHome) androidx.compose.ui.Alignment.CenterHorizontally else androidx.compose.ui.Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(if(immersiveHome) 0.dp else if (compactCollectionLayout) 4.dp else 12.dp)
        ) {
            if (!immersiveHome && !messengerKeyboardOpen) updateBanner()
            if (selectedSection == "Accueil") {
            val privateHome = AppChannel.supportsExperience(deckContext.packageName)
            Box(Modifier.fillMaxWidth().then(if (privateHome) Modifier.heightIn(min = 144.dp) else Modifier)) {
                if (privateHome) PremiumHomeBanner(homeArtworkActive && reflectionsEnabled && !reducedMotion,
                    if(reflectionsEnabled) homeHeaderProgress else remember {mutableStateOf(1f)}, headerReflection)
                else HomeHeaderArtwork(homeHeaderProgress, headerReflection,
                    Modifier.fillMaxWidth().aspectRatio(475f / 185f), compactControls = false,
                    ambientActive = homeArtworkActive && reflectionsEnabled)
                if (privateHome) CommunityHomeControls(
                    onOpen = { tab ->
                        if (communityDestination(tab) == "Messagerie") { messengerInitialTab = "Messages"; messengerConversation = null }
                        else communityInitialTab = tab
                        navigation.navigateTo(communityDestination(tab))
                    },
                    onMenu = { navigation.navigateTo("Paramètres") },
                    onCounter = { navigation.navigateTo("Compteur") },
                    modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)))
                else IconButton(onClick = { menuOpen = true },
                    modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)) {
                    Icon(Icons.Default.Menu, "Ouvrir le menu", tint = Color.Transparent)
                }
            }
            }
            if (selectedSection != "Accueil" && !messengerKeyboardOpen) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (backDispatcher != null) backDispatcher.onBackPressed() else navigation.back()
                    }) { Icon(Icons.Default.ArrowBack, "Retour à l’écran précédent") }
                    Text(when (selectedSection) {
                        "Collection" -> "Ma collection"
                        "Recherche" -> "Rechercher"
                        "Ajouter" -> "Ajout manuel"
                        "Sauvegardes" -> "Sauvegardes"
                        "Mes decks" -> if (deckWorkspace) "Construire un deck" else "Mes decks"
                        "Hauts faits" -> "Badges"
                        "Communauté" -> "Mon compte"
                        else -> selectedSection
                    },
                        modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    if (!deckWorkspace && selectedSection != "Messagerie") IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.Menu, "Ouvrir le menu", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (menuOpen) {
                CollectionMenu(onDismiss = { menuOpen = false }, onNavigate = { section ->
                    if (section == "Scanner") openScanner() else navigation.navigateTo(section)
                    menuOpen = false
                })
            }
            if (selectedSection == "Accueil") {
                Column(Modifier.then(if(privateLayout) Modifier.offset(y = -PremiumHomeOverlap).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).widthIn(max=600.dp).fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp) else Modifier.fillMaxWidth()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if (!privateLayout) HomeFilmQuoteCard(homeFilmQuote)
                if(immersiveHome) updateBanner()
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedCard(onClick = { navigation.navigateTo("Recherche") },
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Carte, deck, extension…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                }
                if (!internetAvailable) OutlinedButton(onClick = { navigation.navigateTo("Hors connexion") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Hors connexion · données disponibles sur ce téléphone ›")
                }
                if (privateLayout) {
                    sets.firstOrNull { it.code == homeLayout.set }?.let { pinned ->
                        OutlinedButton(onClick = { navigation.navigateTo("Compléter mon set", pinned.code) }, modifier = Modifier.fillMaxWidth()) {
                            Text("★ ${pinned.name} · Compléter mon extension")
                        }
                    }
                }
                if (privateLayout) PremiumHomeShortcuts(UnifiedCollection.visibleHome(homeLayout.order), borderTilt, headerReflection, reflectionsEnabled,
                    afterPrimary = { FirstStepsCard(cards.isEmpty()) { firstStepsOpen = true } }) { shortcut ->
                    when (shortcut) {
                        "SCANNER" -> openScanner()
                        "MA COLLECTION" -> navigation.navigateTo("Collection")
                        "EXTENSIONS" -> navigation.navigateTo("Extensions")
                        "MES LISTES" -> navigation.navigateTo("Mes listes")
                        "MES PROXIES" -> navigation.navigateTo("Mes proxies")
                        "MES DECKS" -> { navigation.navigateTo("Mes decks") }
                        "TOURNOIS & MÉTA" -> navigation.navigateTo("Tournois & Méta")
                        "ÉCHANGES" -> navigation.navigateTo("Échanges")
                        "BADGES" -> navigation.navigateTo("Hauts faits")
                        "STATISTIQUES" -> navigation.navigateTo("Statistiques")
                    }
                } else UnifiedCollection.visibleHome(HomeLayoutStore.defaults).forEach { shortcut ->
                    when (shortcut) {
                    "SCANNER" -> HomeNavigationCard("◈", "SCANNER", "Scanner vos cartes", reflection = borderTilt, onClick = {
                    openScanner()
                })

                    "EXTENSIONS" -> HomeNavigationCard("▤", "EXTENSIONS", "Découvrir toutes les extensions", reflection = borderTilt, onClick = {
                    navigation.navigateTo("Extensions")
                })

                    "MA COLLECTION" -> HomeNavigationCard("✦", "MA COLLECTION", "Consulter et gérer votre collection", reflection = borderTilt, onClick = {
                    navigation.navigateTo("Collection")
                })

                    "MES DECKS" -> HomeNavigationCard("★", "MES DECKS", "Construire et gérer mes decks", reflection = borderTilt, onClick = {
                    navigation.navigateTo("Mes decks")
                })

                    "MES LISTES" -> HomeNavigationCard("▤", "MES LISTES", "Favoris et cartes à rechercher", reflection = borderTilt, onClick = { navigation.navigateTo("Mes listes") })
                    "MES PROXIES" -> HomeNavigationCard("▣", "MES PROXIES", "Préparer mes cartes à imprimer", reflection = borderTilt, onClick = { navigation.navigateTo("Mes proxies") })
                    "TOURNOIS & MÉTA" -> HomeNavigationCard("🏆", "TOURNOIS & MÉTA", "Résultats, méta et decks de tournoi", reflection = borderTilt, onClick = {
                    navigation.navigateTo("Tournois & Méta")
                })

                    "ÉCHANGES" -> HomeNavigationCard("⇄", "ÉCHANGES", "Comparer et échanger vos cartes", reflection = borderTilt, onClick = {
                    navigation.navigateTo("Échanges")
                })

                    "BADGES" -> HomeNavigationCard("✦", "BADGES", "Hauts faits, histoires et sagas", reflection = borderTilt, onClick = {
                    navigation.navigateTo("Hauts faits")
                })

                    "STATISTIQUES" -> HomeNavigationCard("▥", "STATISTIQUES", "Suivre votre collection", reflection = borderTilt, onClick = {
                    navigation.navigateTo("Statistiques")
                })

                    }
                }
                if (privateLayout) {
                    TextButton(onClick = { homeEditing = true }) { Text("Personnaliser mon accueil") }
                    HomeBackupStatus(database) { navigation.navigateTo("Sauvegardes") }
                }
                ResumeCollectionPanel(database, cards, catalogBySet, sets, cardDetails, collectionQuotes, scanBatch,
                    onScan = { navigation.navigateTo("Scanner"); scannerOpen = false },
                    onSet = { navigation.navigateTo("Compléter mon set", it) })
                PinnedDecksPanel(pinnedDecks.mapNotNull { id -> savedDecks.firstOrNull { it.id == id } }, cards, allCatalog, cardDetails, onOpen = ::openSavedDeck)
                Spacer(Modifier.height(10.dp))
                Text("$total exemplaires • ${cards.map { it.setCode to it.number }.distinct().size} cartes différentes",
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
            if (selectedSection == "Mes decks") {
                if (importingDeck) DeckImportDialog(catalog = allCatalog, details = cardDetails, onDismiss = { importingDeck = false }, onImport = { title, imported ->
                    editingDeck = DeckStore.SavedDeck(java.util.UUID.randomUUID().toString(), title, "Premier", imported, System.currentTimeMillis())
                    importingDeck = false
                })
                if (creatingDeck || editingDeck != null) {
                    DeckBuilderPanel(
                        catalog = allCatalog, owned = cards,
                        initial = editingDeck?.deck ?: PortableDeck("SOR-001", "SOR-024", emptyList()),
                        initialName = editingDeck?.name ?: "Mon deck", newDeck = creatingDeck && editingDeck == null, draftKey = editingDeck?.id ?: creatingDraftKey, details = cardDetails, rules = legalitySnapshot.rules,
                        startScanning = startDeckScan,
                        onScanStarted = { startDeckScan = false },
                        onScanCollection = { openScanner() },
                        seedCard = allCatalog.firstOrNull { DeckConstruction.reference(it) == creatingSeed },
                        onCancel = { editingDeck = null; creatingDeck = false },
                        onSave = { title, deck, batchId, entries ->
                            deckStore.saveWithScans(title, editingDeck?.format ?: "Premier", deck, editingDeck?.id ?: java.util.UUID.randomUUID().toString(), batchId, entries, cardDetails)
                            refresh()
                            savedDecks = deckStore.all()
                            editingDeck = null
                            creatingDeck = false
                            deckMessage = "Deck enregistré"
                        },
                        onPreview = { card, visible -> openPreview(card, visible.map { CardPreviewEntry(it) }) }
                    )
                } else {
                    deckMessage?.let { Text(it, color = Color(0xFFFFD47D)) }
                    DeckLibraryPanel(savedDecks, Modifier.weight(1f), catalog = allCatalog, owned = cards, details = cardDetails,
                        previewOpen = previewSession != null,
                        onPreview = { card, visible -> openPreview(card, visible.map { CardPreviewEntry(it) }) },
                        onInlineSave = { id, expected, next ->
                            val latest=deckStore.all().firstOrNull{it.id==id}?:error("Ce deck a été supprimé.")
                            check(latest.deck==expected){"Ce deck a changé. Rouvre-le avant de le modifier."}
                            deckStore.save(latest.name,latest.format,next,latest.id)
                            refresh()
                        },
                        onCreate = { beginNewDeck() },
                        onResumeDraft = { key -> creatingSeed = null; creatingDraftKey = key; creatingDeck = true },
                        onImport = { importingDeck = true },
                        onOpen = ::openSavedDeck, pinned = pinnedDecks.toSet(),
                        onPin = { saved ->
                            runCatching { deckPins.toggle(saved.id) }.onSuccess { pinnedDecks = it }
                                .onFailure { deckMessage = it.message ?: "Épinglage impossible." }
                        }, onPrepare = { preparingDeckId = it.id }, onExport = { exportingDeckId = it.id },
                        onDuplicate = { saved ->
                            runCatching {
                                deckStore.save((saved.name.take(110) + " — copie"), saved.format, saved.deck)
                                savedDecks = deckStore.all()
                            }.onFailure { deckMessage = "Impossible de dupliquer ce deck." }
                        },
                        onDelete = { saved ->
                            runCatching {
                                check(deckStore.delete(saved.id))
                                savedDecks = deckStore.all()
                            }.onFailure { deckMessage = "Impossible de supprimer ce deck." }
                        })
                }
                savedDecks.firstOrNull { it.id == exportingDeckId }?.let { saved ->
                    DeckExportDialog(saved.deck, saved.name, allCatalog, cardDetails, owned = cards, onDismiss = { exportingDeckId = null })
                }
            }
            if (selectedSection == "Mes proxies") {
                ProxyBuilderPanel(allCatalog, cards, cardDetails, onBack = { navigation.back() }, showBackButton = false)
            }
            if (selectedSection == "Mes listes") {
                CardListsPanel(personalLists, selectedSet, Modifier.weight(1f),
                    onOpen = { if (it == null) navigation.upToLists() else navigation.navigateTo("Mes listes", it) },
                    onCreate = { val id = database.createCardList(it); refresh(); navigation.navigateTo("Mes listes", id) },
                    onRename = { id, title -> database.renameCardList(id, title); refresh() },
                    onDelete = { database.deleteCardList(it); refresh(); navigation.back() },
                    onQuantity = { id, card, quantity -> database.putListCard(id, card, quantity); refresh() },
                    onPreview = { card, visible -> openPreview(card, visible.map { CardPreviewEntry(it) }) },
                    owned = cards, catalog = allCatalog, details = cardDetails, rules = legalitySnapshot.rules,
                    onFormat = { id, format -> database.setListFormat(id, format); refresh() })
            }
            if (selectedSection == "Tournois & Méta") {
                CompetitiveHub(allCatalog, cards, cardDetails, legalitySnapshot.rules, savedDecks, Modifier.weight(1f),
                    onSave = { title, deck ->
                        val id = CompetitiveDecks.saveCopy(deckStore, title, deck, allCatalog)
                        savedDecks = deckStore.all()
                        refresh()
                        id
                    }, onOpen = { id -> savedDecks.firstOrNull { it.id == id }?.let { saved ->
                            openSavedDeck(saved)
                    } }, onPreview = { card, visible -> openPreview(card, visible.map { CardPreviewEntry(it) }) })
            }
            if (selectedSection == "À propos") {
                LegalInformationPanel()
            }
            if (selectedSection == "Compléter mon set") {
                CompleteSetPanel(sets, catalogBySet, cards, collectionQuotes, Modifier.weight(1f),
                    onPreview = { card, visible -> openPreview(card, visible.map { CardPreviewEntry(it) }) },
                    initialSetCode = selectedSet, database = database, onGoalChanged = { refresh() }, details = cardDetails)
            }
            if (selectedSection == "Échanges") {
                if (privateLayout) {
                    CommunityPanel(savedDecks, badgeProgress.filter { it.earned }, badgeBook?.definitions.orEmpty(), allCatalog, database, cardDetails, initialTab = "Échanges",
                        onOpenMessenger = { thread, name -> messengerInitialTab = "Messages"; messengerConversation = thread to name; navigation.navigateTo("Messagerie") },
                        onOpenBackups = { navigation.navigateTo("Sauvegardes") },
                    onOpenFriends = { messengerInitialTab = "Amis"; messengerConversation = null; navigation.navigateTo("Messagerie") },
                        onRestored = { refresh(); homeLayout = homeStore.read(); pinnedDecks = deckPins.all() },
                        onImportDeck = { title, imported ->
                            editingDeck = DeckStore.SavedDeck(java.util.UUID.randomUUID().toString(), title, "Premier", imported, System.currentTimeMillis())
                            creatingDeck = false
                            navigation.navigateTo("Mes decks")
                        })
                } else ExchangePanel(sets, catalogBySet, cards, Modifier.weight(1f), database, cardDetails)
            }
            if (selectedSection == "Historique") {
                CollectionHistoryPanel(database, { refresh() }, Modifier.weight(1f))
            }
            if (selectedSection == "Statistiques") {
                CollectionValuePanel(cards, collectionQuotes, sets)
                val uniqueOwned = cards.filter { it.quantity > 0 }
                    .map { it.setCode.uppercase() to it.number }.distinct().size
                val duplicateCount = cards.sumOf { (it.quantity - 1).coerceAtLeast(0) }
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$total exemplaire(s)", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("$uniqueOwned référence(s) distincte(s)")
                        Text("$duplicateCount exemplaire(s) supplémentaire(s) par variante")
                        Text("${sets.count { catalogSet -> cards.any { it.setCode.equals(catalogSet.code, true) } }} extension(s) commencée(s)")
                    }
                }
                Text("Cartes différentes possédées par extension", fontWeight = FontWeight.Bold)
                Text("Une référence compte une fois, quelle que soit sa variante. Pour l’objectif classique ×1 ou playset, ouvre Compléter mon set.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                sets.forEach { catalogSet ->
                    val owned = cards.filter { it.quantity > 0 &&
                        it.setCode.equals(catalogSet.code, true) }
                        .map { it.number }.distinct().size
                    val count = catalogSet.cardCount
                    val progress = if (count > 0)
                        (owned.toFloat() / count.toFloat()).coerceIn(0f, 1f) else 0f
                    Card(onClick = {
                        navigation.navigateTo("Extensions", catalogSet.code)
                    }) {
                        Column(Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(catalogSet.name, fontWeight = FontWeight.SemiBold)
                            Text("$owned / $count références du catalogue • ${(progress * 100).toInt()} %",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LinearProgressIndicator(progress = { progress },
                                modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            if (selectedSection == "Recherche") {
                GlobalSearchPanel(catalogSearch, { navigation.updateCatalogSearch(it) }, allCatalog, sets, cards, savedDecks, cardDetails,
                    searchFacets, { searchFacets = it }, Modifier.fillMaxWidth().weight(1f), legality = premierLegality,
                    onCard = { card, visible -> openPreview(card, visible.map { CardPreviewEntry(it) }) },
                    onDeck = ::openSavedDeck, onSet = { navigation.navigateTo("Extensions", it) })
            }
            if (selectedSection in listOf("Communauté", "Messagerie") && AppChannel.supportsExperience(deckContext.packageName)) {
                key(communityNavigationRequest?.first, selectedSection) {
                CommunityPanel(savedDecks, badgeProgress.filter { it.earned }, badgeBook?.definitions.orEmpty(), allCatalog, database, cardDetails,
                    initialTab = if (selectedSection == "Messagerie") messengerInitialTab else communityInitialTab,
                    onOpenCard = { shared -> allCatalog.firstOrNull { it.setCode == shared.set && it.number.toIntOrNull() == shared.number.toIntOrNull() }?.let { openPreview(it, listOf(CardPreviewEntry(it, shared.variant, shared.language)), shared.variant, shared.language) } },
                    messaging = selectedSection == "Messagerie", initialConversation = if (selectedSection == "Messagerie") messengerConversation else null,
                    onOpenMessenger = { thread, name -> messengerInitialTab = "Messages"; messengerConversation = thread to name; navigation.navigateTo("Messagerie") },
                    onOpenBackups = { navigation.navigateTo("Sauvegardes") },
                    onOpenFriends = { messengerInitialTab = "Amis"; messengerConversation = null; navigation.navigateTo("Messagerie") },
                    onRestored = { refresh(); homeLayout = homeStore.read(); pinnedDecks = deckPins.all() },
                    onImportDeck = { title, imported ->
                        editingDeck = DeckStore.SavedDeck(java.util.UUID.randomUUID().toString(), title, "Premier", imported, System.currentTimeMillis())
                        creatingDeck = false
                        navigation.navigateTo("Mes decks")
                    })
                }
            }
            if (selectedSection == "Hauts faits") BadgesPanel(badgeProgress, allCatalog,
                initialSelection = badgeFocus, onSelectionConsumed = { badgeFocus = null }, onCard = { card ->
                    openPreview(card, allCatalog.map { CardPreviewEntry(it, null) })
                })
            if (privateLayout && selectedSection == "Prêts") CardLoansPanel(database, allCatalog)
            if (selectedSection == "Hors connexion") OfflineImagesPanel(allCatalog, sets, savedDecks, internetAvailable)
            if (selectedSection == "Paramètres") {
                SettingsOverview(onNavigate = { navigation.navigateTo(it) }, updateAvailable = appUpdates.availableVersion)
                if (privateLayout) OutlinedButton(onClick = { firstStepsOpen = true }) { Text("Revoir le guide des premiers pas") }
            }
            if (selectedSection == "Apparence") {
                ReducedMotionSettings()
                if (privateLayout) OutlinedButton(onClick = { homeEditing = true }) { Text("Personnaliser mon accueil") }
                BorderReflectionSettings(reflectionsEnabled) { enabled ->
                    reflectionsEnabled = enabled
                    reflectionPreferences.edit().putBoolean(REFLECTION_ENABLED, enabled).apply()
                }
            }
            if (selectedSection == "Sauvegardes") {
                if (privateLayout) AccountBackupPanel(database, onAccount = { navigation.navigateTo("Communauté") }, onRestored = { refresh(); homeLayout = homeStore.read(); pinnedDecks = deckPins.all() })
                PortableBackupPanel(database, onRestored = { refresh() })
                var advancedBackups by remember { mutableStateOf(false) }
                TextButton(onClick = { advancedBackups = !advancedBackups }) {
                    Text(if (advancedBackups) "Masquer les options secondaires" else "Export CSV et récupération locale  ▾")
                }
                if (advancedBackups) {
                    Text("Le CSV sert à consulter tes cartes dans un tableur. Pour changer de téléphone, utilise la sauvegarde complète ci-dessus.", fontSize = 12.sp)
                    OutlinedButton(onClick = { exportLauncher.launch("SWU-Collection.csv") },
                        modifier = Modifier.fillMaxWidth(), enabled = cards.isNotEmpty()) { Text("Exporter pour tableur (CSV)") }
                    UpdateSafetyPanel(database, onRestored = {
                        leaderMode = displayPrefs.getString("mode", "flip") ?: "flip"
                        refresh()
                    })
                }
            }
            if (selectedSection == "Mises à jour") {
                AppUpdatePanel(appUpdates,
                    onCheck = { updateScope.launch { appUpdates.check() } },
                    onInstall = { updateScope.launch {
                        if (appUpdates.previewRelease != null) appUpdates.requestPrivateDownload()
                        else if (appUpdates.readyToInstall) appUpdates.install()
                        else { appUpdates.download(); if (appUpdates.readyToInstall) appUpdates.install() }
                    } })
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Catalogue des cartes", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Actualiser les cartes et les extensions disponibles.", fontSize = 12.sp)
                        Button(onClick = {
                            catalogSyncMessage = "Mise à jour du catalogue en cours…"
                            onSyncCatalog { success ->
                                refresh()
                                catalogSyncMessage = if (success) "Catalogue mis à jour." else "Mise à jour impossible. Vérifie ta connexion."
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Actualiser le catalogue") }
                        catalogSyncMessage?.let { Text(it) }
                    }
                }
                LegalitySettingsPanel()
            }
            if (selectedSection == "Scanner" && !scannerOpen) {
                if (scanBatch.entries.isNotEmpty()) {
                    Text("Vérifier le lot scanné", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    ScanBatchPanel(scanBatch, catalog = allCatalog, committed = database.isScanBatchCommitted(scanBatch.id), onCommit = {
                        database.commitScanBatch(scanBatch.id, scanBatch.entries, cardDetails)
                        try { scanBatch.clear() } finally { refresh() }
                    })
                } else {
                    Text("Aucun lot en attente.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                batchMessage?.let { Text(it) }
                Button(onClick = { openScanner() }, modifier = Modifier.fillMaxWidth()) { Text("Reprendre le scan") }
                OutlinedButton(onClick = { navigation.back() }, modifier = Modifier.fillMaxWidth()) { Text("Terminer") }
            }
            if (selectedSection == "Collection" || selectedSection == "Ajouter") {
                if (selectedSection != "Collection") {
                if (selectedSection == "Ajouter") Text("GESTION DE COLLECTION", color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.2.sp)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ajouter une carte", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        OutlinedTextField(name, { name = it }, label = { Text("Nom de la carte") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(set, { set = it }, label = { Text("Extension (ex. SOR)") },
                                modifier = Modifier.weight(1f), singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
                            OutlinedTextField(number, { number = it }, label = { Text("N°") },
                                modifier = Modifier.width(90.dp), singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        }
                        CardLanguageChoices(addingLanguage, { addingLanguage = it })
                        Text("Version", fontWeight = FontWeight.Medium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ScanVariants.options.forEach { option ->
                                FilterChip(selected = variant == option, onClick = { variant = option },
                                    label = { Text(option, fontSize = 11.sp) })
                            }
                        }
                        Button(onClick = {
                            if (name.isNotBlank() && set.isNotBlank() && number.isNotBlank()) {
                                database.addOrIncrement(name, set, number, variant, addingLanguage)
                                name = ""; number = ""; refresh()
                            }
                        }, enabled = name.isNotBlank() && set.isNotBlank() && number.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()) {
                            Text("Ajouter à ma collection")
                        }
                    }
                }
                }
                if (selectedSection == "Collection") {
                val scrollingMiniatureControls = false
                val favoriteKeys = remember(favoriteRevision, cards, collectionScope) { database.favoriteCardKeys() }
                fun toggleFavorite(card: CatalogCard) {
                    runCatching { database.setFavoriteCard(card, MarketPricing.key(card.setCode, card.number) !in favoriteKeys) }
                        .onSuccess { favoriteRevision++ }
                        .onFailure { android.widget.Toast.makeText(deckContext, "Impossible de modifier les favoris", android.widget.Toast.LENGTH_SHORT).show() }
                }
                val collectionActionsMenu: @Composable () -> Unit = {
                    var moreCollection by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { moreCollection = true }) { Icon(Icons.Default.MoreVert, "Autres actions de collection") }
                        DropdownMenu(moreCollection, { moreCollection = false }) {
                            DropdownMenuItem(text = { Text("Ajout manuel") }, onClick = { moreCollection = false; navigation.navigateTo("Ajouter") })
                            DropdownMenuItem(text = { Text("Gérer ma collection") }, onClick = { moreCollection = false; collectionWorkbench = true })
                        }
                    }
                }
                val collectionExtensionControl: @Composable () -> Unit = {
                var extensionMenu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { extensionMenu = true }) {
                        Text(if (collectionSetFilter == "Toutes") "Toutes les extensions" else sets.firstOrNull { it.code == collectionSetFilter }?.let { "${it.code} · ${it.name}" } ?: collectionSetFilter)
                    }
                    DropdownMenu(extensionMenu, onDismissRequest = { extensionMenu = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                        DropdownMenuItem(text = { Text("Toutes les extensions") }, onClick = { collectionSetFilter = "Toutes"; extensionMenu = false })
                        sets.forEach { extension -> DropdownMenuItem(text = { Text("${extension.code} · ${extension.name}") },
                            onClick = { collectionSetFilter = extension.code; extensionMenu = false }) }
                    }
                }
                if (collectionSetFilter != "Toutes") {
                    TextButton(onClick = { navigation.navigateTo("Compléter mon set", collectionSetFilter) }) { Text("Progression et objectif de cette extension") }
                }
                }
                val collectionScopeControls: @Composable () -> Unit = {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CollectionScopeMenu(collectionScope) { collectionScope = it }
                        FilterChip(collectionFavoritesOnly, onClick = { favoriteFilterValue = (!collectionFavoritesOnly).toString() }, label = { Text("★ Favoris") })
                    }
                }
                val collectionControls: @Composable () -> Unit = {
                OutlinedTextField(value = search, onValueChange = { search = it },
                    label = { Text("Rechercher une carte") },
                    placeholder = { Text("Nom français ou anglais, extension, numéro", maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { search = "" }) {
                        Icon(Icons.Default.Close, "Effacer la recherche")
                    } },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = { openScanner() }, modifier = Modifier.widthIn(min = 112.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                        Icon(Icons.Default.PhotoCamera, null, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(5.dp)); Text("Scanner", maxLines = 1)
                    }
                    OutlinedButton(onClick = { collectionFiltersOpen = true }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                        Icon(Icons.Default.Tune, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(5.dp))
                        val count = collectionFilterCount(collectionSetFilter, collectionLanguage, collectionScope, collectionSort, collectionVersion)
                        Text(if (count == 0) "Filtres" else "Filtres ($count)")
                    }
                    collectionActionsMenu()
                }
                collectionScopeControls()
                }
                if (compactCollectionLayout) Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(search, { search = it }, label = { Text("Rechercher une carte") }, singleLine = true,
                        trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, "Effacer la recherche")
                        } }, modifier = Modifier.weight(1f))
                    IconButton(onClick = { openScanner() }) { Icon(Icons.Default.PhotoCamera, "Scanner") }
                    OutlinedButton(onClick = { collectionFiltersOpen = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        val count = collectionFilterCount(collectionSetFilter, collectionLanguage, collectionScope, collectionSort, collectionVersion)
                        Text(if (count == 0) "Filtres" else "Filtres ($count)")
                    }
                    collectionActionsMenu()
                } else if (!scrollingMiniatureControls) Column(Modifier.fillMaxWidth()
                    .heightIn(max = 180.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) { collectionControls() }
                if (collectionFiltersOpen) {
                    AlertDialog(onDismissRequest = { collectionFiltersOpen = false },
                        title = { Text("Filtres et affichage") },
                        text = {
                            Column(Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (compactCollectionLayout) collectionScopeControls()
                collectionExtensionControl()
                TextButton(onClick = {
                    search = ""; collectionSetFilter = "Toutes"; collectionLanguage = "Toutes"; collectionVersionName = CollectionVersion.ALL.name; collectionView = "Visuel"
                    savedCollectionSort = CollectionPriceSort.CATALOG.name; collectionScope = "Possédées"
                    ownershipFilter = "Toutes"; favoriteFilterValue = "false"
                    collectionScaleValue = "1.0"; collectionSilhouettesValue = "false"; dimMissingValue = "true"
                }) { Text("Tout réinitialiser") }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Uniquement mes doublons", Modifier.weight(1f))
                    Switch(collectionScope == "Doublons", { collectionScope = if (it) "Doublons" else "Possédées" })
                }
                Text("Doublons : au moins 2 exemplaires d’une même carte et variante. Ils ne sont pas forcément disponibles à l’échange.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Regrouper les versions", modifier = Modifier.weight(1f))
                    Switch(groupVersions, { groupVersionsValue = it.toString() })
                }
                if (privateLayout || !groupVersions) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (if (privateLayout) listOf("Visuel", "Gestion", "Miniatures") else listOf("Visuel", "Liste")).forEach { option ->
                        FilterChip(selected = collectionView == option,
                            onClick = { collectionView = option },
                            label = { Text(option, fontSize = 12.sp) })
                    }
                }
                MissingCardDimmingToggle(dimMissing) { dimMissingValue = it.toString() }
                if (collectionScope in listOf("Possédées", "Doublons")) Text(
                    "Le gris s’applique dans Toutes les cartes et Manquantes. Les cartes possédées restent en couleur.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (privateLayout) {
                    Text("Affichage", style = MaterialTheme.typography.titleSmall)
                    CollectionCardDisplayOptions(collectionCardScale, { collectionScaleValue = it.toString() },
                        collectionSilhouettes, { collectionSilhouettesValue = it.toString() }, showSize = collectionView == "Miniatures",
                        showSilhouettes = dimMissing && collectionScope !in listOf("Possédées", "Doublons"))
                }
                var priceSortMenuOpen by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { priceSortMenuOpen = true }) {
                        Text("Tri : " + collectionSort.label)
                    }
                    DropdownMenu(expanded = priceSortMenuOpen,
                        onDismissRequest = { priceSortMenuOpen = false }) {
                        CollectionPriceSort.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(option.label) }, onClick = {
                                savedCollectionSort = option.name
                                priceSortMenuOpen = false
                            })
                        }
                    }
                }
                Text("Cote à l’unité · Cardmarket · fourchettes triées sur le minimum. Sans cote en fin de liste.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                var collectionVersionMenuOpen by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { collectionVersionMenuOpen = true }) { Text("Version : " + collectionVersion.label) }
                    DropdownMenu(expanded = collectionVersionMenuOpen, onDismissRequest = { collectionVersionMenuOpen = false }) {
                        CollectionVersion.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(option.label) }, onClick = {
                                collectionVersionName = option.name
                                collectionVersionMenuOpen = false
                            })
                        }
                    }
                }
                var collectionLanguageMenuOpen by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { collectionLanguageMenuOpen = true }) {
                        Text("Langue : " + if (collectionLanguage == "Toutes") "Toutes" else CardLanguages.label(collectionLanguage))
                    }
                    DropdownMenu(expanded = collectionLanguageMenuOpen, onDismissRequest = { collectionLanguageMenuOpen = false }) {
                        (listOf("Toutes") + CardLanguages.supported + CardLanguages.UNKNOWN).forEach { code ->
                            DropdownMenuItem(text = { Text(if (code == "Toutes") "Toutes" else CardLanguages.label(code)) },
                                onClick = { collectionLanguage = code; collectionLanguageMenuOpen = false })
                        }
                    }
                }

                            }
                        },
                        confirmButton = { TextButton(onClick = { collectionFiltersOpen = false }) { Text("Voir les cartes") } })
                }
                if (!compactCollectionLayout) {
                if (groupVersions) InputChip(true, { groupVersionsValue = "false" }, label = { Text("Versions regroupées ×") })
                ActiveCollectionFilters(collectionSetFilter, collectionScope, collectionSort, search,
                    onSet = { collectionSetFilter = "Toutes" }, onScope = { collectionScope = "Possédées" },
                    onSort = { savedCollectionSort = CollectionPriceSort.CATALOG.name }, onSearch = { search = "" })
                if (collectionLanguage != "Toutes") InputChip(true, { collectionLanguage = "Toutes" }, label = { Text(CardLanguages.label(collectionLanguage) + " ×") })
                if (collectionVersion != CollectionVersion.ALL) InputChip(true,
                    { collectionVersionName = CollectionVersion.ALL.name }, label = { Text(collectionVersion.label + " ×") })
                }
                val selectedOwned = remember(visibleCards, collectionSetFilter, collectionLanguage, collectionVersion,
                    collectionScope, copiesPerPrint, collectionSort, collectionQuotes, favoriteKeys, collectionFavoritesOnly) {
                    sortCollectionByPrice(visibleCards.filter {
                    collectionVersion.matchesSet(collectionSetFilter, it.setCode) &&
                        collectionVersion.owns(it,collectionLanguage) &&
                        (!collectionFavoritesOnly || MarketPricing.key(it.setCode, it.number) in favoriteKeys) &&
                        (collectionScope != "Doublons" || (copiesPerPrint[MarketPricing.key(it.setCode,it.number) + ":" + it.variant] ?: 0) > 1)
                }, collectionSort) {
                        collectionQuotes[collectionPriceKey(it.setCode, it.number, it.variant)]?.amount
                    }
                }
                val quickOwnedCatalog = remember(selectedOwned, catalogByKey) {
                    selectedOwned.distinctBy { MarketPricing.key(it.setCode, it.number) }.map { row ->
                        catalogByKey[MarketPricing.key(row.setCode, row.number)]
                            ?: CatalogCard(row.setCode, row.number, row.name, "", "", language = row.language)
                    }
                }
                if (collectionScope in listOf("Toutes les cartes", "Manquantes") ||
                    (collectionView == "Visuel" && selectedOwned.isNotEmpty())) {
                    UnifiedCollectionCatalog(if (collectionScope in listOf("Possédées", "Doublons")) quickOwnedCatalog else allCatalog, cards, collectionScope, collectionSetFilter, collectionLanguage, search,
                        collectionView, cardDetails, Modifier.weight(1f),
                        onPreview = { card, visible ->
                            fun entry(print: CatalogCard) = CardPreviewEntry(print, collectionVersion.defaultFinish(print),
                                collectionLanguage.takeIf { it in CardLanguages.supported } ?: print.language)
                            val opened = entry(card)
                            openPreview(card, visible.map(::entry), opened.variant, opened.language)
                        },
                        onActions = ::openCollectionActions, dimMissing = dimMissing,
                        header = if (scrollingMiniatureControls) collectionControls else null, sets = sets,
                        favoritesOnlyOverride = collectionFavoritesOnly, onFavoritesOnlyChange = { favoriteFilterValue = it.toString() },
                        cardScaleOverride = collectionCardScale, onCardScaleChange = { collectionScaleValue = it.toString() },
                        silhouettesOverride = collectionSilhouettes, onSilhouettesChange = { collectionSilhouettesValue = it.toString() },
                        showDisplayOptions = false, showFavoritesControl = false, onQuickChange = ::quickStockChange, favoriteRevision = favoriteRevision, priceRefreshKey = collectionQuotes, version = collectionVersion)
                } else {
                if (!scrollingMiniatureControls && selectedOwned.isNotEmpty()) Text(if (compactCollectionLayout) "${selectedOwned.sumOf { it.quantity }} exemplaires affichés"
                    else "${selectedOwned.map { MarketPricing.key(it.setCode,it.number) + ":" + it.variant }.distinct().size} références et variantes possédées · ${selectedOwned.sumOf { it.quantity }} exemplaires", fontSize = 12.sp)
                if (collectionScope == "Doublons" && selectedOwned.isNotEmpty()) Text("Filtre Doublons actif", color = MaterialTheme.colorScheme.primary)
                if (selectedOwned.isEmpty()) {
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (scrollingMiniatureControls) collectionControls()
                    if (!compactCollectionLayout) Text("0 références et variantes possédées · 0 exemplaires", fontSize = 12.sp)
                    if (collectionScope == "Doublons") Text("Filtre Doublons actif", color = MaterialTheme.colorScheme.primary)
                    Text(if (cards.isEmpty()) "Ta collection est vide. Scanne ta première carte pour commencer." else "Aucune carte possédée ne correspond aux filtres.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (cards.isNotEmpty()) TextButton(onClick = { search = ""; collectionSetFilter = "Toutes"; collectionScope = "Possédées"; collectionLanguage = "Toutes"; collectionVersionName = CollectionVersion.ALL.name; favoriteFilterValue = "false"; savedCollectionSort = CollectionPriceSort.CATALOG.name }) { Text("Afficher toute ma collection") }
                    }
                } else if (privateLayout && collectionView != "Miniatures") {
                    val groups = remember(selectedOwned, allCatalog, cardDetails) {
                        groupOwnedVersions(selectedOwned, allCatalog, cardDetails, acrossSets = true)
                    }
                    LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("swu_inventory_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                        items(groups, key = { it.first().id }) { rows ->
                            CollectionInventoryCard(rows, catalogByKey,
                                onPreview = { owned, card -> openPreview(card,
                                    familyPreviewEntries(groups, owned, catalogByKey), owned.variant, owned.language) },
                                onQuantity = { row, delta ->
                                    runCatching { database.changeQuantity(row.id, delta) }.onSuccess {
                                        refresh()
                                        additionUndoId = database.history().firstOrNull()?.id
                                        additionThumbnail = catalogByKey[MarketPricing.key(row.setCode, row.number)]
                                        additionMessage = "Quantité modifiée · ${row.language} · ${row.variant}"
                                    }.onFailure { additionMessage = "Modification non enregistrée. Réessaie." }
                                },
                                onLanguage = { editingOwnedLanguage = it; languageError = null },
                                onAdd = { inventoryAddCard = it }, quotes = collectionQuotes)
                        }
                    }
                } else if (privateLayout && collectionView in listOf("Visuel", "Miniatures")) {
                    val groups = remember(selectedOwned, allCatalog, cardDetails, groupVersions) {
                        if (groupVersions) groupOwnedVersions(selectedOwned, allCatalog, cardDetails, acrossSets = true)
                        else selectedOwned.map { listOf(it) }
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                        val miniatures = collectionView == "Miniatures"
                        // Three on a phone; more columns as the actual window widens (Fold or landscape).
                        val miniatureColumns = ((maxWidth.value + 6f) / (110f * collectionCardScale)).toInt().coerceAtLeast(2)
                        LazyVerticalGrid(columns = if (miniatures) GridCells.Fixed(miniatureColumns)
                            else if (maxWidth < 600.dp && collectionCardScale in .95f..1.05f) GridCells.Fixed(2) else GridCells.Adaptive((145f * collectionCardScale).dp),
                            modifier = Modifier.fillMaxSize().testTag(if (miniatures) "swu_miniature_grid" else "swu_visual_grid"),
                            horizontalArrangement = Arrangement.spacedBy(if (miniatures) 6.dp else 10.dp),
                            verticalArrangement = Arrangement.spacedBy(if (miniatures) 6.dp else 10.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)) {
                            if (scrollingMiniatureControls) item(key = "miniature-controls", span = { GridItemSpan(maxLineSpan) }) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    collectionControls()
                                    Text("${selectedOwned.sumOf { it.quantity }} exemplaires affichés", fontSize = 12.sp)
                                }
                            }
                            items(groups, key = { it.first().id }) { rows ->
                                val onOpen: (CollectionCard, CatalogCard) -> Unit = { owned, card ->
                                    openPreview(card, familyPreviewEntries(groups, owned, catalogByKey), owned.variant, owned.language)
                                }
                                if (miniatures) OwnedMiniatureTile(rows, catalogByKey, onOpen, onLongPress = ::openCollectionActions, favorite = MarketPricing.key(rows.first().setCode, rows.first().number) in favoriteKeys, onFavorite = { catalogByKey[MarketPricing.key(rows.first().setCode, rows.first().number)]?.let(::toggleFavorite) })
                                else PremiumOwnedTile(rows, catalogByKey, collectionQuotes, premierLegality.status(rows.first()), onOpen, onLongPress = ::openCollectionActions, favorite = MarketPricing.key(rows.first().setCode, rows.first().number) in favoriteKeys, onFavorite = { catalogByKey[MarketPricing.key(rows.first().setCode, rows.first().number)]?.let(::toggleFavorite) })
                            }
                        }
                    }
                } else if (groupVersions) {
                    val groups = remember(selectedOwned, allCatalog, cardDetails, privateLayout) {
                        groupOwnedVersions(selectedOwned, allCatalog, cardDetails, acrossSets = privateLayout)
                    }
                    LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(groups, key = { it.first().id }) { rows ->
                            GroupedOwnedCard(rows, catalogByKey, collectionQuotes,
                                onPreview = { owned, card -> openPreview(card,
                                    familyPreviewEntries(groups, owned, catalogByKey), owned.variant, owned.language) },
                                onQuantity = { id, delta -> database.changeQuantity(id, delta); refresh() },
                                onLanguage = { editingOwnedLanguage = it; languageError = null }, openDirect = privateLayout, onLongPress = ::openCollectionActions)
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(selectedOwned, key = { it.id }) { card ->
                            val catalogMatch = catalogByKey[MarketPricing.key(card.setCode, card.number)]
                            Card(onClick = {
                                catalogMatch?.let { matched ->
                                    val visible = selectedOwned.mapNotNull { owned ->
                                        catalogByKey[MarketPricing.key(owned.setCode, owned.number)]
                                            ?.let { CardPreviewEntry(it, owned.variant, owned.language) }
                                    }
                                    openPreview(matched, visible, card.variant, card.language)
                                }
                            }) {
                                Column(Modifier.fillMaxWidth().combinedClickable(
                                    onClick = { catalogMatch?.let { openPreview(it, listOf(CardPreviewEntry(it, card.variant, card.language)), card.variant, card.language) } },
                                    onLongClickLabel = "Gérer cette carte", onLongClick = { catalogMatch?.let(::openCollectionActions) }
                                ).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (collectionView == "Visuel") {
                                            if (catalogMatch != null) CardArtwork(catalogMatch, Modifier.width(55.dp).height(78.dp), language = card.language, variant = card.variant)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(card.name, fontWeight = FontWeight.SemiBold, maxLines = 2,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                            CardLegalityBadge(premierLegality.status(card))
                                            Text(card.setCode + " • N° " + card.number + " • " + card.variant,
                                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            CollectionPriceLabel(collectionQuotes[collectionPriceKey(
                                                card.setCode, card.number, card.variant)], collectionQuotes.isNotEmpty())
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(onClick = { editingOwnedLanguage = card; languageError = null },
                                            modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text(CardLanguages.label(card.language)) }
                                        TextButton(onClick = { database.changeQuantity(card.id, -1); refresh() },
                                            modifier = Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) { Text("−") }
                                        Text(card.quantity.toString(), modifier = Modifier.widthIn(min = 24.dp),
                                            textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                                        TextButton(onClick = { database.changeQuantity(card.id, 1); refresh() },
                                            modifier = Modifier.size(48.dp), contentPadding = PaddingValues(0.dp)) { Text("+") }
                                    }
                                }
                            }
                        }
                    }
                }
                }
                }
            }
        }
            additionMessage?.let { message ->
                // Keep quantity controls reachable during repeated taps: the receipt
                // floats below the collection header instead of covering the grid footer.
                val collectionReceipt = selectedSection == "Collection"
                Surface(Modifier.align(if (collectionReceipt) androidx.compose.ui.Alignment.TopCenter else androidx.compose.ui.Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, top = if (collectionReceipt) 64.dp else 0.dp,
                        bottom = if (collectionReceipt) 0.dp else if (deckWorkspace || selectedSection == "Messagerie") 12.dp else bottomClearance + 4.dp)
                    .widthIn(max = 640.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp), tonalElevation = 6.dp,
                    color = ListPalette.Raised, contentColor = ListPalette.Gold) {
                    Row(Modifier.padding(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (!collectionReceipt) additionThumbnail?.let { AddedCardReceipt(it) }
                        Text("✓ $message", Modifier.weight(1f).padding(horizontal = 8.dp),
                            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall)
                        if (additionUndoId != null) TextButton(onClick = {
                            val expected = additionUndoId
                            if (database.history().firstOrNull { !it.undone }?.id == expected) {
                                runCatching { database.undoLastChange() }.onSuccess { refresh(); additionMessage = "Modification annulée" }
                                    .onFailure { additionMessage = "Annulation impossible. Consulte l’historique." }
                            } else additionMessage = "Une autre modification a eu lieu. Consulte l’historique pour annuler."
                            additionUndoId = null; additionThumbnail = null
                        }) { Text("Annuler") }
                        IconButton(onClick = { additionMessage = null; additionUndoId = null; additionThumbnail = null }) {
                            Icon(Icons.Default.Close, "Fermer le message d’ajout")
                        }
                    }
                }
            }
        if (immersiveHome && pageScroll.value > with(LocalDensity.current) { 160.dp.toPx() }) {
            Surface(Modifier.align(androidx.compose.ui.Alignment.TopCenter).fillMaxWidth(), color = PremiumNavy.copy(alpha = .97f)) {
                Row(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("SWU COLLECTION", Modifier.weight(1f), color = PremiumGold, style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { navigation.navigateTo("Recherche") }) { Icon(Icons.Default.Search, "Rechercher une carte") }
                    IconButton(onClick = { navigation.navigateTo("Paramètres") }) { Icon(Icons.Default.Settings, "Paramètres") }
                }
            }
        }
        if (!deckWorkspace && selectedSection != "Messagerie") Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
            .then(if (privateLayout) Modifier.widthIn(max = 640.dp) else Modifier).fillMaxWidth().onSizeChanged { bottomBarHeight = it.height }) {
            CollectionBottomBar(navigation.current.section) { section -> if (section == "Scanner") openScanner() else navigation.navigateTo(section) }
        }
    }
    }
    sharingPlayerCard?.let { shared -> CardShareDialog(shared,allCatalog) { sharingPlayerCard=null } }
    editingOwnedLanguage?.let { owned ->
        var chosen by remember(owned.id) { mutableStateOf(owned.language) }
        var reassignedCopies by remember(owned.id) { mutableIntStateOf(owned.quantity) }
        AlertDialog(onDismissRequest = { editingOwnedLanguage = null }, title = { Text("Langue de ces exemplaires") },
            text = { Column(Modifier.heightIn(max=300.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("${owned.quantity} × ${owned.name} · ${owned.variant}")
                CardLanguageChoices(chosen,{ chosen = it; languageError = null })
                if (owned.quantity > 1) Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    TextButton(enabled = reassignedCopies > 1,onClick = { reassignedCopies-- }) { Text("−") }
                    Text("$reassignedCopies sur ${owned.quantity} exemplaires",Modifier.weight(1f),textAlign=TextAlign.Center)
                    TextButton(enabled = reassignedCopies < owned.quantity,onClick = { reassignedCopies++ }) { Text("+") }
                }
                Text("Les quantités seront regroupées uniquement avec la même langue et la même finition.",style=MaterialTheme.typography.bodySmall)
                languageError?.let { Text(it,color=MaterialTheme.colorScheme.error) }
            } },
            confirmButton = { TextButton(enabled = chosen in CardLanguages.supported && chosen != owned.language, onClick = {
                runCatching { database.changeLanguage(owned.id,chosen,reassignedCopies) }
                    .onSuccess { editingOwnedLanguage = null; refresh() }
                    .onFailure { languageError = it.message }
            }) { Text("Valider") } },
            dismissButton = { TextButton(onClick = { editingOwnedLanguage = null }) { Text("Annuler") } })
    }
    preparingDeck?.let { saved ->
        DeckPreparationDialog(saved.name, saved.deck, cards, allCatalog, cardDetails, onDismiss = { preparingDeckId = null })
    }
    addingToDeck?.let { card ->
        AddCardToDeckDialog(card, savedDecks, onDismiss = { addingToDeck = null },
            onCreate = { beginNewDeck(card); addingToDeck = null; previewSession = null; navigation.navigateTo("Mes decks") },
            onAdd = { saved, zone ->
                runCatching {
                    val latest = deckStore.all().firstOrNull { it.id == saved.id } ?: error("Ce deck a été supprimé.")
                    val baseline = DeckInterchange.exportJson(latest.deck, latest.name)
                    check(DeckDraftStore(deckContext).read(latest.id, baseline) == null) { "Un brouillon existe pour ce deck. Ouvre-le et enregistre-le avant cet ajout." }
                    val next = DeckCompanion.add(latest.deck, card, allCatalog, cardDetails, zone)
                    deckStore.save(latest.name, latest.format, next, latest.id)
                    savedDecks = deckStore.all()
                    additionUndoId = null; additionThumbnail = card
                    additionMessage = "${card.name} ajouté au deck ${latest.name}"
                    android.widget.Toast.makeText(deckContext, "Deck mis à jour", android.widget.Toast.LENGTH_SHORT).show()
                }.fold({ null }, { it.message ?: "Ajout impossible. Ton deck reste inchangé." })
            })
    }
    if (firstStepsOpen) FirstStepsDialog(onClose = { firstStepsOpen = false }, onScan = { firstStepsOpen = false; openScanner() })
    if (collectionWorkbench) CollectionWorkbench(database, allCatalog, savedDecks, cardDetails, { collectionWorkbench = false }, { refresh() })
    scanCorrection?.let { entry -> QuickScanCorrection(entry, { scanCorrection = null }) { language, finish ->
        if (scanMode == "Rafale") {
            val source = scanBatch.entries.firstOrNull { it.card.setCode == entry.card.setCode && it.card.number == entry.card.number && it.card.language == entry.card.language && it.variant == entry.variant }
                ?: error("Cette ligne a changé. Vérifie le lot.")
            scanBatch.resolve(source, language, finish, 1)
        } else { database.correctScannedCopy(entry, language, finish); refresh() }
        scanLastCard = entry.copy(card = entry.card.copy(language = language), variant = finish)
        scanCorrection = null; scanReadToken++
    } }
    if (homeEditing) HomeLayoutEditor(homeLayout, sets, { homeEditing = false }) { layout ->
        runCatching { homeStore.write(layout) }.onSuccess { homeLayout = layout; homeEditing = false }
            .onFailure { deckMessage = it.message }
    }
    if (scannerOpen) {
        CardScannerDialog(
            onDismiss = { closeScanner() },
            paused = scanCandidate != null || scanVariantMenuOpen || scanDeckPicker || scanCorrection != null,
            rescanToken = scanReadToken,
            destinationControls = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(true, onClick = {}, label = { Text("Ajouter à ma collection") })
                        FilterChip(false, onClick = { scanDeckPicker = true }, label = { Text("Choisir un deck…") })
                    }
                    ScannerModeChoices(scanMode, enabled = scanCandidate == null) { scanMode = it }
                }
            },
            inlineControls = {
                val candidate = scanCandidate
                if (candidate != null) {
                    ScannerCardConfirmation(candidate, scanLanguage, scanVariant, "Ajouter à ma collection",
                        scanVariantError, onCancel = { scanCandidate = null; scanReadToken++ },
                        onConfirm = confirm@{ language, finish ->
                            if (scanCandidate != candidate) return@confirm
                            runCatching {
                                database.addScannedCard(candidate.copy(language = language), finish, cardDetails.family(candidate))
                                refresh()
                            }.onSuccess {
                                scanLastCard = ScanBatchEntry(candidate.copy(language = language), finish, 1)
                                scanCandidate = null
                                scanReadToken++
                            }.onFailure { scanVariantError = it.message ?: "Impossible d’enregistrer cet ajout." }
                        })
                } else {
                    if (recentScanCards.size > 1) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            recentScanCards.forEach { scanned ->
                                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                                    CardArtwork(scanned.card, Modifier.size(40.dp, 56.dp), language = scanned.card.language, variant = scanned.variant)
                                    Text("×${scanned.quantity}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    scanLastCard?.let { last ->
                        ScannerCardSummary(last.card, last.variant, if (scanMode == "Rafale") "En attente de validation" else "Ajoutée à ma collection",
                            quantity = if (scanMode == "Rafale") scanBatch.entries.filter { it.card.setCode == last.card.setCode && it.card.number == last.card.number && it.card.language == last.card.language && it.variant == last.variant }.sumOf { it.quantity } else last.quantity)
                        TextButton(onClick = { scanCorrection = last }) { Text("Corriger ce scan") }
                    }
                    if (scanMode == "Rafale") TextButton(onClick = { closeScanner() }) {
                        Text("Vérifier la liste (${scanBatch.entries.sumOf { it.quantity }})")
                    }
                }
            },
            batchCount = if (scanMode == "Rafale") scanBatch.entries.sumOf { it.quantity } else null,
            controls = {
                Text("La variante est identifiée automatiquement à partir du numéro exact et du catalogue.", fontSize = 12.sp)
                Box {
                    OutlinedButton(onClick = { scanVariantMenuOpen = true }) { Text("Finition indécidable : $batchVariant  ▾") }
                    DropdownMenu(expanded = scanVariantMenuOpen, onDismissRequest = { scanVariantMenuOpen = false }) {
                        (listOf("Automatique") + ScanVariants.options).forEach { option ->
                            DropdownMenuItem(text = { Text(if (option == "Automatique") "Demander seulement en cas de doute" else option) },
                                onClick = { batchVariant = option; scanVariantMenuOpen = false })
                        }
                    }
                }
                Text("Ce réglage sert uniquement aux références dont la finition n’est pas identifiable. Une variante déterminée par son numéro reste prioritaire.", fontSize = 11.sp)
                TextButton(onClick = { closeScanner(); navigation.navigateTo("Ajouter") }) { Text("Ajouter une carte manuellement") }
            },
            onUncertain = if (scanMode == "Rafale") ({ candidates ->
                val ref = candidates.firstOrNull()
                val card = ref?.let { r -> allCatalog.firstOrNull { it.setCode == r.first && it.number.trimStart('0') == r.second.trimStart('0') } }
                if (card != null) runCatching { check(!database.isScanBatchCommitted(scanBatch.id)); scanBatch.uncertain(card) }.onFailure { batchMessage = it.message; closeScanner() }
            }) else null,
            onDetected = detected@{ detectedSet, detectedNumber, raw ->
                if (scanCandidate != null || scanVariantMenuOpen || scanCorrection != null) return@detected false
                if (detectedSet.isNotBlank()) set = detectedSet
                if (detectedNumber.isNotBlank()) number = detectedNumber
                val match = if (detectedSet.isNotBlank() && detectedNumber.isNotBlank())
                    (catalogBySet[detectedSet] ?: database.catalogCardsForSet(detectedSet))
                        .firstOrNull { catalogCard ->
                            catalogCard.number.trimStart('0').ifEmpty { "0" } ==
                                detectedNumber.trimStart('0').ifEmpty { "0" }
                        }
                else null
                if (match != null) {
                    name = match.name
                    val detectedLanguage = ScanRecognition.language(raw)
                    scanLanguage = detectedLanguage ?: CardLanguages.UNKNOWN
                    val identified = ScanVariants.detect(match).resolve(batchVariant)
                    if (scanMode == "Rafale") {
                        try {
                            check(!database.isScanBatchCommitted(scanBatch.id)) { "Ce lot est déjà validé. Ferme-le dans le récapitulatif." }
                            scanBatch.add(CardLanguageArtwork.localized(deckContext,match,scanLanguage,identified), identified.orEmpty())
                            scanLastCard = ScanBatchEntry(match.copy(language = scanLanguage), identified.orEmpty(), 1)
                        } catch (error: Exception) {
                            batchMessage = error.message ?: "Impossible d’enregistrer le scan."
                            scannerOpen = false
                            return@detected false
                        }
                    } else {
                        scanVariant = identified.orEmpty()
                        scanVariantError = null
                        scanCandidate = match
                    }
                }
                match != null
            }
        )
    }
    if (scanDeckPicker) AlertDialog(
        onDismissRequest = { scanDeckPicker = false },
        title = { Text("Scanner vers un deck") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Les cartes déjà scannées vers la collection y restent en attente.")
                if (creatingDeck || editingDeck != null) {
                    Button(onClick = {
                        scanDeckPicker = false; closeScanner(); startDeckScan = true
                        navigation.navigateTo("Mes decks")
                    }, modifier = Modifier.fillMaxWidth()) { Text("Reprendre le deck en cours") }
                } else {
                    Button(onClick = {
                        scanDeckPicker = false; closeScanner()
                        beginNewDeck()
                        startDeckScan = true
                        navigation.navigateTo("Mes decks")
                    }, modifier = Modifier.fillMaxWidth()) { Text("Créer un deck") }
                    DeckDraftStore(deckContext).newDrafts().forEach { (key, draft) ->
                        OutlinedButton(onClick = {
                            scanDeckPicker = false; closeScanner()
                            creatingSeed = null; creatingDraftKey = key; creatingDeck = true; startDeckScan = true
                            navigation.navigateTo("Mes decks")
                        }, modifier = Modifier.fillMaxWidth()) { Text("${draft.name} · brouillon") }
                    }
                    savedDecks.forEach { saved ->
                        OutlinedButton(onClick = {
                            scanDeckPicker = false; closeScanner(); startDeckScan = true
                            openSavedDeck(saved)
                        }, modifier = Modifier.fillMaxWidth()) { Text(saved.name) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { scanDeckPicker = false }) { Text("Rester sur la collection") } })


    val lifecycleState by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val pendingBadges = badgeProgress.filter { it.award?.seen == false && it.badge.id !in badgeCelebrationSeen }
    if(selectedSection == "Accueil" && lifecycleState == androidx.lifecycle.Lifecycle.State.RESUMED &&
        !menuOpen && !scannerOpen && scanCandidate == null && scanBatch.entries.isEmpty() &&
        previewSession == null && favoriteCard == null && selectedSection != "Mes proxies" && preparingDeck == null && pendingBadges.isNotEmpty()) {
        fun finishBadges() {
            val ids = pendingBadges.map { it.badge.id }
            badgeCelebrationSeen = badgeCelebrationSeen + ids
            updateScope.launch(Dispatchers.IO) { database.markBadgesSeen(ids) }
        }
        BadgeCelebration(pendingBadges,allCatalog,onContinue = { finishBadges() },onView = { id ->
            finishBadges(); badgeFocus = id; navigation.navigateTo("Hauts faits")
        })
    }

    pendingCollectionAdd?.let { request ->
        CollectionAddConfirmation(request, onDismiss = { pendingCollectionAdd = null }) { language, finish ->
            database.addOrIncrement(request.card.name, request.card.setCode, request.card.number, finish, language)
            refresh()
            additionUndoId = database.history().firstOrNull()?.id
            additionThumbnail = request.card
            additionMessage = "${request.card.name} ajouté · ${CardLanguages.label(language)} · $finish"
            android.widget.Toast.makeText(deckContext, "Carte ajoutée ✓", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    inventoryAddCard?.let { card ->
        CollectionVariantSheet(card, allCatalog, cards, cardDetails, onDismiss = { inventoryAddCard = null }) { print, language, finish, quantity ->
            database.addOrIncrement(print.name, print.setCode, print.number, finish, language, quantity)
            refresh()
            additionUndoId = database.history().firstOrNull()?.id
            additionThumbnail = print
            additionMessage = "$quantity exemplaire(s) ajouté(s) · $language · $finish"
        }
    }
    quickCard?.let { card ->
        CardDestinationDialog(card, onDismiss = { quickCard = null; collectionActionHint = null },
            onCollection = { quickCard = null; collectionQuickCard = card },
            onDeck = { quickCard = null; collectionActionHint = null; addingToDeck = card },
            onList = { quickCard = null; collectionActionHint = null; favoriteCard = card }, deckEnabled = !deckWorkspace)
    }
    collectionQuickCard?.let { card ->
        AlertDialog(onDismissRequest = { collectionQuickCard = null; collectionActionHint = null }, title = { Text("Ma collection · ${card.name}") }, text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                Text("Choisis la langue et la finition dans la fiche pour ajouter une nouvelle version.")
                cards.filter { it.setCode.equals(card.setCode, true) && it.number == card.number }.forEach { row ->
                    var managing by remember(row.id) { mutableStateOf(false) }
                    OutlinedButton(onClick = { managing = true }) { Text("${row.language} · ${row.variant} · ×${row.quantity}") }
                    if (managing) CardQuantityDialog(row.name, row.quantity, { managing = false }, { target ->
                        database.changeQuantity(row.id, target - row.quantity); refresh()
                    })
                }
                Button(onClick = {
                    collectionQuickCard = null
                    val hint = collectionActionHint
                    collectionActionHint = null
                    val print = ScanVariants.detect(card)
                    pendingCollectionAdd = CollectionAddRequest(card,
                        hint?.variant ?: print.variant ?: print.choices.firstOrNull().orEmpty(), hint?.language ?: card.language)
                }) { Text("Ajouter un exemplaire…") }
            }
        }, confirmButton = { TextButton(onClick = { collectionQuickCard = null; collectionActionHint = null }) { Text("Fermer") } })
    }
    favoriteCard?.let { card ->
        FavoriteListDialog(card, personalLists, onDismiss = { favoriteCard = null },
            onAdd = { database.putListCard(it, card); refresh(); additionUndoId = null; additionThumbnail = card; additionMessage = "${card.name} ajouté à la liste"; favoriteCard = null },
            onCreate = {
                val id = database.createCardList(it)
                database.putListCard(id, card)
                refresh()
                favoriteCard = null
            })
    }
}

@Composable
private fun ReferenceArtwork(x: Int, y: Int, width: Int, height: Int,
    description: String?, modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    val sheet = remember(resources) {
        BitmapFactory.decodeResource(resources, R.drawable.collection_design_reference)
    }
    val artwork = remember(sheet, x, y, width, height) {
        Bitmap.createBitmap(sheet, x, y, width, height).asImageBitmap()
    }
    Image(bitmap = artwork, contentDescription = description, modifier = modifier,
        contentScale = ContentScale.Crop)
}

@Composable
private fun CollectionMenu(onDismiss: () -> Unit, onNavigate: (String) -> Unit) {
    val privateLayout = AppChannel.supportsExperience(LocalContext.current.packageName)
    Dialog(onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = androidx.compose.ui.Alignment.CenterEnd) {
            val menuWidth = (maxWidth * 0.88f).coerceAtMost(400.dp)
            Surface(Modifier.fillMaxHeight().then(if (privateLayout) Modifier.width(menuWidth) else Modifier.fillMaxWidth(0.88f)),
                color = Color(0xFF030B12), shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)) {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp)) {
                        Row(Modifier.fillMaxWidth(),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            ReferenceArtwork(1195, 102, 150, 80, "SWU Collection",
                                Modifier.weight(1f).height(78.dp))
                            IconButton(onClick = { onNavigate("Recherche") }) {
                                Icon(Icons.Default.Search, "Rechercher une carte", tint = Color(0xFFFFD47D))
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, "Fermer le menu", tint = Color(0xFFFFD47D))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val communityEntries = if (AppChannel.supportsExperience(LocalContext.current.packageName))
                            listOf(Triple(Icons.Default.Person, "Mon compte", "Communauté"),
                                Triple(Icons.Default.Handshake, "Mes prêts de cartes", "Prêts")) else emptyList()
                        val entries = listOf(Triple(Icons.Default.Home, "Accueil", "Accueil")) + communityEntries + listOf(
                            Triple(Icons.Default.PhotoCamera, "Scanner", "Scanner"),
                            Triple(Icons.Default.CollectionsBookmark, "Compléter mon set", "Compléter mon set"),
                            Triple(Icons.Default.EmojiEvents, "Tournois & Méta", "Tournois & Méta"),
                            Triple(Icons.Default.WorkspacePremium, "Badges", "Hauts faits"),
                            Triple(Icons.Default.Info, "Statistiques", "Statistiques"),
                            Triple(Icons.Default.History, "Historique et annulation", "Historique"),
                            Triple(Icons.Default.Info, "À propos", "À propos"),
                            Triple(Icons.Default.Download, "Mises à jour", "Mises à jour"),
                            Triple(Icons.Default.Settings, "Paramètres", "Paramètres")
                        )
                        entries.forEachIndexed { index, (icon, label, section) ->
                            val group = when {
                                section == "Communauté" && communityEntries.isNotEmpty() -> "Compte et partage"
                                section == "Scanner" -> "Collection et jeu"
                                section == "Historique" -> "Outils et réglages"
                                else -> null
                            }
                            if (group != null) Text(group, color = Color(0xFFE6C17A), fontSize = 12.sp, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                            Row(Modifier.fillMaxWidth().clickable { onNavigate(section) }.padding(vertical = 17.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Icon(icon, null, tint = Color(0xFFE6C17A), modifier = Modifier.size(27.dp))
                                Text(label, color = Color(0xFFF5F1E8), fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Text("›", color = Color(0xFFE6C17A), fontSize = 25.sp)
                            }
                            HorizontalDivider(color = Color(0xFF66583D).copy(alpha = 0.4f))
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun GalaxyBackground() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(brush = Brush.verticalGradient(listOf(
            Color(0xFF020714), Color(0xFF0B2541), Color(0xFF030918)
        )))
        val w = size.width
        val h = size.height
        for (i in 0 until 145) {
            val x = ((i * 173 + 29) % 997) / 997f * w
            val y = ((i * 389 + 61) % 991) / 991f * h
            val r = if (i % 11 == 0) 2.2f else if (i % 3 == 0) 1.3f else 0.7f
            drawCircle(Color(0xFFC6D9F3).copy(alpha = if (i % 4 == 0) 0.75f else 0.32f),
                radius = r, center = Offset(x, y))
        }
        val center = Offset(w * 0.77f, h * 0.29f)
        drawCircle(
            brush = Brush.radialGradient(listOf(
                Color(0xFF366A92).copy(alpha = 0.55f),
                Color(0xFF122C50).copy(alpha = 0.35f),
                Color.Transparent
            ), center = center, radius = w * 0.73f),
            radius = w * 0.73f, center = center
        )
        drawCircle(
            brush = Brush.linearGradient(listOf(
                Color(0xFF47718F), Color(0xFF172E4B), Color(0xFF071322)
            ), start = Offset(w * 0.50f, h * 0.09f),
                end = Offset(w * 1.1f, h * 0.52f)),
            radius = w * 0.46f, center = Offset(w * 0.93f, h * 0.31f),
            alpha = 0.30f
        )
        val horizon = h * 0.29f
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, Color(0xFFDBA969).copy(alpha = 0.25f), Color(0xFF020815)),
                startY = horizon - h * 0.08f, endY = horizon + h * 0.08f
            ),
            topLeft = Offset(0f, horizon - h * 0.08f),
            size = Size(w, h * 0.16f)
        )
        val buildings = Path().apply {
            moveTo(0f, horizon + h * 0.04f)
            for (i in 0..50) {
                val x = i * w / 50f
                val tower = if (i % 13 == 0) h * 0.09f
                    else if (i % 7 == 0) h * 0.055f
                    else h * (0.012f + (i * 17 % 11) / 650f)
                lineTo(x, horizon - tower)
                lineTo(x + w / 100f, horizon - tower)
                lineTo(x + w / 100f, horizon + h * 0.04f)
            }
            lineTo(w, horizon + h * 0.04f)
            close()
        }
        drawPath(buildings, Color(0xFF030A14))
    }
}

@Composable
internal fun CardArtwork(card: CatalogCard?, modifier: Modifier = Modifier, language: String = card?.language ?: CardLanguages.UNKNOWN,
    variant: String? = null, reverse: Boolean = false, grayscale: Boolean = false, showLanguageLabel: Boolean = true) {
    if (card == null) { CardArtwork("",modifier,grayscale); return }
    val context = LocalContext.current
    val face = remember(card,language,variant,reverse) { CardLanguageArtwork.displayFace(context,card,language,variant,reverse) }
    Box(modifier.then(rememberVariantArtworkSheen(variant.takeUnless { grayscale }))) {
        CardArtwork(face.first, Modifier.fillMaxSize(), grayscale)
        if (showLanguageLabel && !variant.isNullOrBlank() && variant != "Standard") {
            Surface(color = Color(0xE6071322), shape = RoundedCornerShape(6.dp),
                modifier = Modifier.align(androidx.compose.ui.Alignment.TopStart).padding(4.dp)) {
                Text(variant, color = PremiumGold, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
            }
        }
        if (showLanguageLabel && face.second != null && face.second != language) {
            Surface(color = Color(0xEE071322), shape = RoundedCornerShape(4.dp),
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) {
                Text("Visuel ${face.second}", color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(horizontal=4.dp,vertical=2.dp))
            }
        }
    }
}

@Composable
internal fun CardArtwork(url: String, modifier: Modifier = Modifier, grayscale: Boolean = false) {
    Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        if (url.startsWith("https://")) {
            var loading by remember(url) { mutableStateOf(true) }
            var failed by remember(url) { mutableStateOf(false) }
            var retry by remember(url) { mutableIntStateOf(0) }
            if (loading || failed) Box(Modifier.fillMaxSize().background(Color(0xFF112235)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = PremiumGold)
            }
            key(url, retry) {
                AsyncImage(model = OfflineImages.source(LocalContext.current, url), contentDescription = "Visuel de la carte",
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                    onSuccess = { loading = false; failed = false }, onError = { loading = false; failed = true },
                    colorFilter = if (grayscale) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null)
            }
            if (failed) IconButton(onClick = { failed = false; loading = true; retry++ },
                modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(4.dp).size(48.dp)
                    .background(Color(0xEE071322), RoundedCornerShape(8.dp))) {
                Icon(Icons.Default.Refresh, contentDescription = "Réessayer le visuel de la carte", tint = PremiumGold)
            }
        } else {
            Surface(shape = RoundedCornerShape(9.dp), color = Color(0xFF152C45),
                border = BorderStroke(1.dp, Color(0xFF9C7941)),
                modifier = Modifier.fillMaxSize()) {
                Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Text("✦", color = Color(0xFFF2C66B), fontSize = 25.sp)
                }
            }
        }
    }
}

/** Display the selected left-hand logo, preserving the supplied artwork exactly. */
@Composable
private fun CollectionLogo(modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    val logo = remember(resources) {
        val source = BitmapFactory.decodeResource(resources, R.drawable.collection_logo_options)
        // Original sheet is 1536 x 1024. Isolate only its left-hand emblem.
        val cropped = Bitmap.createBitmap(source, 20, 168, 484, 630)
        source.recycle()
        cropped.asImageBitmap()
    }
    Image(
        bitmap = logo,
        contentDescription = "SWU Collection",
        modifier = modifier.aspectRatio(484f / 630f),
        contentScale = ContentScale.Fit
    )
}



@Composable
private fun AppUpdatePanel(updates: AppUpdates, onCheck: () -> Unit, onInstall: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Mise à jour de l’application", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Version installée : ${updates.installedVersion}", fontSize = 13.sp)
            UpdateNotificationControls()
            OutlinedButton(onClick = onCheck, enabled = !updates.busy, modifier = Modifier.fillMaxWidth()) {
                Text("Rechercher une mise à jour")
            }
            updates.message?.let { Text(it, fontSize = 13.sp) }
            if (updates.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            updates.previewRelease?.let { release ->
                Text("Nouvelle version Test : ${release.version}", fontWeight = FontWeight.SemiBold)
                if (release.notes.isNotBlank()) Text(release.notes, fontSize = 13.sp)
                Text("Ouvre la page privée dans ton navigateur, puis télécharge le fichier depuis cette page. Connecte-toi à ton compte ChatGPT si nécessaire. Une copie de récupération est créée avant l’ouverture.", fontSize = 12.sp)
                Button(onClick = onInstall, enabled = !updates.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Ouvrir la mise à jour privée")
                }
            }
            updates.release?.let { release ->
                Text("Nouvelle version : ${release.version}", fontWeight = FontWeight.SemiBold)
                if (release.notes.isNotBlank()) Text(release.notes, fontSize = 13.sp)
                Text("Une sauvegarde locale sera créée avant l’installation. Pour conserver un fichier complet, ouvre Paramètres → Sauvegarder et restaurer.", fontSize = 12.sp)
                Button(onClick = onInstall, enabled = !updates.busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (updates.readyToInstall) "Installer la mise à jour" else "Télécharger et installer")
                }
            }
        }
    }
}




