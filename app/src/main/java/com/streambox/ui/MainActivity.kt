package com.streambox.ui

import android.os.Bundle
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.streambox.tv.CatalogueLoader
import com.streambox.tv.CatalogueState
import com.streambox.tv.IPTVSource
import com.streambox.tv.IPTVSourceType
import com.streambox.tv.LiveChannel
import com.streambox.tv.StreamBoxStore
import com.streambox.tv.player.LivePlayerScreen
import com.streambox.tv.player.Media3PlayerFactory
import com.streambox.tv.player.VideoSurface
import com.streambox.tv.player.VodPlaybackItem
import com.streambox.tv.player.VodPlayerScreen
import com.streambox.tv.testM3u
import com.streambox.tv.testXtream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.Image
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.Crossfade
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbCloudy
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * KING BOX — fresh UI-only project.
 *
 * Home screen matching the original app screenshot. Everything is
 * sized as a fraction of the actual screen (design canvas 960x540),
 * so proportions stay identical on any TV density/resolution.
 * Colours and Michroma font extracted from the original APK.
 * Demo hero/cards only — no subscription wiring yet.
 */

private val BgBase = Color(0xFF0F0E22)
private val BgMid = Color(0xFF1A1438)
private val SurfaceCard = Color(0xFF221E3C)
private val SurfaceLiveSelected = Color(0xFF27224A)
private val NeonCyan = Color(0xFFFFB020)
private val NeonBlue = Color(0xFF2A9DF4)
private val NeonMagenta = Color(0xFFFF7A1A)
private val LiveRed = Color(0xFFF0252F)
private val TextSecondary = Color(0xFFD5D2E6)
private val TextOnAccent = Color(0xFF0B1020)

private val DisplayFont = FontFamily(Font(R.font.michroma_regular))

private const val HERO_IMAGE =
    "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?w=1920&q=90"

private data class DemoMovie(val title: String, val imageUrl: String, val progress: Float)

private val demoMovies = listOf(
    DemoMovie("THE DARK WORLD", "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=900&q=85", 0.65f),
    DemoMovie("LAST MISSION", "https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?w=900&q=85", 0.35f),
    DemoMovie("BEYOND SPACE", "https://images.unsplash.com/photo-1519608487953-e999c86e7455?w=900&q=85", 0.8f),
    DemoMovie("THE FINAL GAME", "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=900&q=85", 0.5f)
)

/** Last watched live channel/folder, restored on re-entering Live TV. */
private object LiveState {
    var folder: String = "All"
    var channelName: String? = null
}

private val livePills = listOf("NEWS", "SPORTS", "MOVIES", "ENTERTAINMENT")
private val navItems = listOf("Home", "Movies", "Series", "Live TV", "My List", "Settings")

/** Interface language, applied immediately across the UI. */
private object AppLang {
    var current by mutableStateOf("English")
}

private fun tr(english: String, arabic: String, french: String): String =
    when (AppLang.current) {
        "العربية" -> arabic
        "Français" -> french
        else -> english
    }

private var cardPrefsCache: Pair<String, String>? = null

@Composable
private fun cardColumns(): Int {
    val context = LocalContext.current
    val size = remember { StreamBoxStore.settings(context).cardSize }
    return when (size) {
        "Compact" -> 6
        "Large" -> 3
        else -> 4
    }
}

private fun navLabel(item: String): String = when (item) {
    "Home" -> tr("Home", "الرئيسية", "Accueil")
    "Movies" -> tr("Movies", "الأفلام", "Films")
    "Series" -> tr("Series", "المسلسلات", "Séries")
    "Live TV" -> tr("Live TV", "المباشر", "TV en direct")
    "My List" -> tr("My List", "قائمتي", "Ma liste")
    "Settings" -> tr("Settings", "الضبط", "Réglages")
    else -> item
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var screen by remember { mutableStateOf("Home") }
            val appContext = LocalContext.current
            LaunchedEffect(Unit) {
                AppLang.current = StreamBoxStore.settings(appContext).language
                ScreensaverCache.warmUp(appContext)
                withContext(Dispatchers.IO) { CatalogueLoader.loadActive(appContext) }
                withContext(Dispatchers.Default) { TitleIndex.warmUp(appContext) }
                ScreensaverCache.warmUp(appContext)
            }
            var showExit by remember { mutableStateOf(false) }
            BackHandler {
                when {
                    showExit -> showExit = false
                    screen == "Home" -> showExit = true
                    else -> screen = "Home"
                }
            }
            // Screensaver idle watcher: any remote key resets the
            // timer; it never starts while something is playing.
            LaunchedEffect(Unit) {
                while (true) {
                    delay(5_000)
                    val delayMin = ScreensaverPrefs.delayMinutes(appContext)
                    if (delayMin > 0 && !ScreensaverState.visible &&
                        ScreensaverState.playingCount == 0 &&
                        CatalogueState.catalogue != null &&
                        System.currentTimeMillis() -
                        ScreensaverState.lastInteractionMs >=
                        delayMin * 60_000L
                    ) {
                        ScreensaverState.visible = true
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { event ->
                        if (ScreensaverState.visible) {
                            if (event.type == KeyEventType.KeyDown) {
                                ScreensaverState.visible = false
                                ScreensaverState.touch()
                            }
                            true
                        } else {
                            if (event.type == KeyEventType.KeyDown) {
                                ScreensaverState.touch()
                            }
                            false
                        }
                    }
            ) {
            if (CatalogueState.loading && CatalogueState.catalogue == null) {
                // Startup gate: never flash demo/fallback home screens
                // while the subscription catalogue is loading.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgBase),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "KING BOX",
                            color = Color.White,
                            fontFamily = DisplayFont,
                            fontSize = 30.sp
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        CircularProgressIndicator(color = NeonCyan)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = CatalogueState.progress
                                .ifBlank { "Loading your catalogue…" },
                            color = TextSecondary,
                            fontSize = 15.sp
                        )
                    }
                }
            } else if (CatalogueState.catalogue == null &&
                StreamBoxStore.sources(appContext).isEmpty()
            ) {
                FirstRunSetupScreen()
            } else when (screen) {
                "Live TV" -> LiveScreen(onNavigate = { screen = it })
                "Movies" -> MoviesScreen(onNavigate = { screen = it })
                "Series" -> SeriesScreen(onNavigate = { screen = it })
                "Search" -> SearchScreen(onNavigate = { screen = it })
                "My List" -> MyListScreen(onNavigate = { screen = it })
                "Settings" -> SettingsScreen(onNavigate = { screen = it })
                "Profile" -> ProfileScreen(onNavigate = { screen = it })
                else -> HomeScreen(onNavigate = { screen = it })
            }
            if (showExit) {
                ExitDialog(
                    onExit = { finish() },
                    onCancel = { showExit = false }
                )
            }
            val pinScale = Scale(1f)
            PinGate.pendingKey?.let { key ->
                PinPadDialog(
                    sc = pinScale,
                    title = tr(
                        "Enter PIN", "أدخل الرقم السري", "Entrez le PIN"
                    ),
                    onDismiss = {
                        PinGate.pendingKey = null
                        PinGate.pendingAction = null
                    },
                    onPin = { pin ->
                        if (PinLock.verify(appContext, pin)) {
                            PinSession.unlocked.add(key)
                            PinGate.pendingKey = null
                            PinGate.pendingAction?.invoke()
                            PinGate.pendingAction = null
                        }
                    }
                )
            }
            PinGate.lockKey?.let { key ->
                PinPadDialog(
                    sc = pinScale,
                    title = tr(
                        "Enter PIN to unlock folder",
                        "أدخل الرقم السري لفك قفل المجلد",
                        "PIN pour déverrouiller"
                    ),
                    onDismiss = { PinGate.lockKey = null },
                    onPin = { pin ->
                        if (PinLock.verify(appContext, pin)) {
                            PinLock.setLocked(appContext, key, false)
                            PinGate.lockKey = null
                            PinGate.refreshTick++
                        }
                    }
                )
            }
            PinGate.setPinForKey?.let { key ->
                PinPadDialog(
                    sc = pinScale,
                    title = tr(
                        "Set a 4-digit PIN",
                        "عيّن رقماً سرياً من 4 أرقام",
                        "Définir un PIN à 4 chiffres"
                    ),
                    onDismiss = { PinGate.setPinForKey = null },
                    onPin = { pin ->
                        PinLock.setPin(appContext, pin)
                        PinLock.setLocked(appContext, key, true)
                        PinGate.setPinForKey = null
                        PinGate.refreshTick++
                    }
                )
            }
            if (ScreensaverState.visible) {
                ScreensaverOverlay()
            }
            }
        }
    }
}

/** Scale helper: design units (960x540 canvas) -> actual dp/sp. */
private class Scale(val u: Float) {
    fun d(v: Float): Dp = (v * u).dp
    fun s(v: Float) = (v * u).sp
}

@Composable
private fun HomeScreen(onNavigate: (String) -> Unit = {}) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        var selectedNav by remember { mutableStateOf("Home") }
        var heroIndex by remember { mutableStateOf(0) }
        val homeFilms = currentFilms()
        val homeSeries = currentSeries()
        var homeMovie by remember { mutableStateOf<DemoFilm?>(null) }
        var homeSeriesDetails by remember { mutableStateOf<DemoFilm?>(null) }
        homeMovie?.let { film ->
            MovieDetails(movie = film, onBack = { homeMovie = null })
            return@BoxWithConstraints
        }
        homeSeriesDetails?.let { show ->
            SeriesDetails(series = show, onBack = { homeSeriesDetails = null })
            return@BoxWithConstraints
        }
        val homeContext = LocalContext.current
        var topMovies by remember {
            mutableStateOf(HomeTopCache.movies)
        }
        var topSeries by remember {
            mutableStateOf(HomeTopCache.series)
        }
        var heroBackdrops by remember {
            mutableStateOf(HomeTopCache.backdrops)
        }
        LaunchedEffect(homeFilms, homeSeries) {
            // Restore last TMDB Top 10 from disk instantly, so Home
            // never flashes the rating fallback while TMDB loads.
            if (topMovies.isEmpty() && CatalogueState.catalogue != null) {
                val prefs = homeContext.getSharedPreferences(
                    "streambox_home_top", android.content.Context.MODE_PRIVATE
                )
                fun restore(key: String, pool: List<DemoFilm>): List<DemoFilm> {
                    val byId = pool.associateBy { it.id }
                    return prefs.getString(key, "")?.lines()
                        ?.mapNotNull { byId[it.substringBefore("|")] }
                        ?: emptyList()
                }
                val savedMovies = restore("movies", homeFilms)
                val savedSeries = restore("series", homeSeries)
                if (savedMovies.isNotEmpty()) {
                    topMovies = savedMovies
                    HomeTopCache.movies = savedMovies
                    heroBackdrops = prefs.getString("movies", "")?.lines()
                        ?.mapNotNull { line ->
                            val parts = line.split("|", limit = 3)
                            if (parts.size == 3 && parts[2].isNotBlank()) {
                                (parts[0] + parts[1]) to parts[2]
                            } else {
                                null
                            }
                        }?.toMap() ?: emptyMap()
                    HomeTopCache.backdrops = heroBackdrops
                }
                if (savedSeries.isNotEmpty()) {
                    topSeries = savedSeries
                    HomeTopCache.series = savedSeries
                }
            }
            val apiKey = StreamBoxStore.settings(homeContext).tmdbApiKey
            if (apiKey.isNotBlank() && CatalogueState.catalogue != null) {
                val movieTrend = TmdbClient.trendingItems(apiKey, "movie")
                val tvTrend = TmdbClient.trendingItems(apiKey, "tv")
                withContext(Dispatchers.Default) {
                    fun match(
                        items: List<TmdbTrendingItem>,
                        pool: List<DemoFilm>
                    ): List<Pair<DemoFilm, String>> {
                        val byTitle = HashMap<String, DemoFilm>()
                        pool.forEach {
                            if (normalizeTitle(it.title) !in byTitle) {
                            byTitle[normalizeTitle(it.title)] = it
                        }
                        }
                        return items.mapNotNull { trend ->
                            byTitle[normalizeTitle(trend.title)]
                                ?.let { it to trend.backdropUrl }
                        }.distinctBy { it.first.id + it.first.title }
                            .take(10)
                    }
                    val matchedMovies = match(movieTrend, homeFilms)
                    val matchedSeries = match(tvTrend, homeSeries)
                    if (matchedMovies.isNotEmpty()) {
                        topMovies = matchedMovies.map { it.first }
                        HomeTopCache.movies = topMovies
                    }
                    if (matchedSeries.isNotEmpty()) {
                        topSeries = matchedSeries.map { it.first }
                        HomeTopCache.series = topSeries
                    }
                    heroBackdrops = matchedMovies
                        .filter { it.second.isNotBlank() }
                        .associate { (it.first.id + it.first.title) to it.second }
                    HomeTopCache.backdrops = heroBackdrops
                    homeContext.getSharedPreferences(
                        "streambox_home_top",
                        android.content.Context.MODE_PRIVATE
                    ).edit()
                        .putString(
                            "movies",
                            matchedMovies.joinToString("\n") {
                                "${it.first.id}|${it.first.title}|${it.second}"
                            }
                        )
                        .putString(
                            "series",
                            matchedSeries.joinToString("\n") {
                                "${it.first.id}|${it.first.title}|${it.second}"
                            }
                        )
                        .apply()
                }
            }
        }
        val fallbackHero = remember(homeFilms) {
            homeFilms.filter { it.imageUrl.isNotBlank() }
                .sortedByDescending { it.rating }.take(10)
        }
        val heroItems = if (topMovies.isNotEmpty()) {
            topMovies.take(10)
        } else {
            fallbackHero
        }
        val hero = heroItems.getOrNull(heroIndex % heroItems.size.coerceAtLeast(1))
        var heroBackdrop by remember { mutableStateOf("") }
        LaunchedEffect(hero?.id, hero?.title) {
            val current = hero ?: return@LaunchedEffect
            heroBackdrop = heroBackdrops[current.id + current.title] ?: ""
            if (heroBackdrop.isNotBlank()) return@LaunchedEffect
            val apiKey = StreamBoxStore.settings(homeContext).tmdbApiKey
            if (apiKey.isNotBlank()) {
                heroBackdrop = TmdbClient
                    .titleInfo(apiKey, current.title, current.year, false)
                    .backdropUrl
            }
        }
        LaunchedEffect(heroItems.size) {
            while (heroItems.size > 1) {
                kotlinx.coroutines.delay(7000)
                heroIndex = (heroIndex + 1) % heroItems.size
            }
        }

        // Hero backdrop spans the full screen width, extending
        // behind the title and description on the left. Poster
        // fallback (no backdrop) keeps its 2:3 panel on the right.
        // Fixed height, so rotating hero images can never move
        // the card rows below.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(sc.d(if (heroBackdrop.isNotBlank()) 960f else 227f))
                .height(sc.d(400f))
                .clipToBounds()
        ) {
            val heroImage = heroBackdrop.ifBlank {
                hero?.imageUrl?.ifBlank { HERO_IMAGE } ?: HERO_IMAGE
            }
            val heroMove = remember(heroImage) {
                (heroImage.hashCode() and 3)
            }
            val heroZoom = remember(heroImage) {
                Animatable(if (heroMove % 2 == 0) 1f else 1.07f)
            }
            val heroPan = remember(heroImage) {
                Animatable(if (heroMove < 2) -14f else 14f)
            }
            LaunchedEffect(heroImage) {
                launch {
                    heroZoom.animateTo(
                        if (heroMove % 2 == 0) 1.07f else 1f,
                        tween(durationMillis = 7000)
                    )
                }
                launch {
                    heroPan.animateTo(
                        if (heroMove < 2) 14f else -14f,
                        tween(durationMillis = 7000)
                    )
                }
            }
            Crossfade(
                targetState = heroImage,
                animationSpec = tween(durationMillis = 900),
                label = "heroCrossfade"
            ) { image ->
                AsyncImage(
                    model = image,
                    contentDescription = hero?.title ?: "",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = heroZoom.value
                            scaleY = heroZoom.value
                            translationX = heroPan.value * sc.u
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                )
            }
            // Soft dark wash on the left third only, so the title
            // and description stay readable over bright artwork;
            // the rest of the picture is unshaded. Bottom edge
            // melts into the background.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to BgBase.copy(alpha = 0.82f),
                            0.38f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.72f to Color.Transparent,
                            1f to BgBase
                        )
                    )
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f))
        ) {
            TopBar(sc, selectedNav) { selectedNav = it; onNavigate(it) }

            Spacer(modifier = Modifier.height(sc.d(72f)))

            // Hero text + buttons. Fixed height: a one-line title
            // and a two-line title take the same space, so the
            // Top 10 rows below never move when the hero rotates.
            Column(modifier = Modifier.height(sc.d(122f))) {
            Text(
                text = "KING BOX ORIGINAL",
                color = NeonCyan,
                fontSize = sc.s(11f),
                fontWeight = FontWeight.Bold,
                letterSpacing = sc.s(2f)
            )
            Spacer(modifier = Modifier.height(sc.d(7f)))
            Text(
                text = hero?.title
                    ?.replace(
                        Regex(
                            "(?i)^(4k|8k|hd)?[-_ ]?(ar|en|fr|subs|sub)?" +
                                "[-_ ]?(subs|sub)?\\s*[:|-]\\s*"
                        ),
                        ""
                    )
                    ?.uppercase() ?: "THE NEXT\nADVENTURE",
                color = Color.White,
                fontFamily = DisplayFont,
                fontWeight = FontWeight.ExtraBold,
                fontSize = sc.s(13f),
                lineHeight = sc.s(17f),
                maxLines = 2,
                modifier = Modifier.width(sc.d(330f))
            )
            Spacer(modifier = Modifier.height(sc.d(7f)))
            if (hero != null && CatalogueState.catalogue != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(sc.d(6f))) {
                    if (hero.rating > 0) {
                        DetailBadge(
                            sc,
                            "★ " + String.format("%.1f", hero.rating)
                        )
                    }
                    if (hero.year.isNotBlank()) {
                        DetailBadge(sc, hero.year)
                    }
                }
            } else {
                Text(
                    text = "Discover a world of entertainment.",
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
            }
            Spacer(modifier = Modifier.height(sc.d(14f)))
            Row(horizontalArrangement = Arrangement.spacedBy(sc.d(10f))) {
                HeroButton(
                    sc, "▶  " + tr("WATCH NOW", "شاهد الآن", "REGARDER"),
                    primary = true, sizeScale = 0.5f
                ) {
                    if (hero != null) homeMovie = hero
                    else onNavigate("Movies")
                }
                HeroButton(
                    sc, tr("MORE INFO", "معلومات أكثر", "PLUS D'INFOS"),
                    primary = false, sizeScale = 0.5f
                ) {
                    if (hero != null) homeMovie = hero
                    else onNavigate("Movies")
                }
            }
            }

            Spacer(modifier = Modifier.height(sc.d(10f)))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(sc.d(18f)),
                contentPadding = PaddingValues(bottom = sc.d(24f)),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    HomeRowTitle(sc, tr("Top 10 Movies • TMDB", "أفضل 10 أفلام • TMDB", "Top 10 Films • TMDB"))
                    Spacer(modifier = Modifier.height(sc.d(9f)))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                        contentPadding = PaddingValues(
                            top = sc.d(8f), bottom = sc.d(8f),
                            start = sc.d(4f), end = sc.d(4f)
                        )
                    ) {
                        items(
                            topMovies.ifEmpty {
                                homeFilms.filter { it.imageUrl.isNotBlank() }
                                    .sortedByDescending { it.rating }.take(10)
                            },
                            key = { "hm-" + it.id + it.title }
                        ) { film ->
                            Box(modifier = Modifier.width(sc.d(112f))) {
                                PosterCard(sc, film, big = true) {
                                    homeMovie = film
                                }
                            }
                        }
                    }
                }
                item {
                    HomeRowTitle(sc, tr("Top 10 Series • TMDB", "أفضل 10 مسلسلات • TMDB", "Top 10 Séries • TMDB"))
                    Spacer(modifier = Modifier.height(sc.d(9f)))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                        contentPadding = PaddingValues(
                            top = sc.d(8f), bottom = sc.d(8f),
                            start = sc.d(4f), end = sc.d(4f)
                        )
                    ) {
                        items(
                            topSeries.ifEmpty {
                                homeSeries.filter { it.imageUrl.isNotBlank() }
                                    .sortedByDescending { it.rating }.take(10)
                            },
                            key = { "hs-" + it.id + it.title }
                        ) { show ->
                            Box(modifier = Modifier.width(sc.d(112f))) {
                                PosterCard(sc, show, big = true) {
                                    homeSeriesDetails = show
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = "${(heroIndex + 1).toString().padStart(2, '0')} / " +
                heroItems.size.coerceAtLeast(1).toString().padStart(2, '0'),
            color = Color.White,
            fontSize = sc.s(11f),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = -sc.d(54f), y = sc.d(78f))
        )
    }
}

@Composable
private fun HomeRowTitle(sc: Scale, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(sc.d(4f))
                .height(sc.d(18f))
                .clip(RoundedCornerShape(sc.d(2f)))
                .background(
                    Brush.verticalGradient(listOf(NeonCyan, NeonMagenta))
                )
        )
        Spacer(modifier = Modifier.width(sc.d(9f)))
        Text(
            text = title,
            color = Color.White,
            fontSize = sc.s(11f),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TopBar(sc: Scale, selected: String, onSelect: (String) -> Unit) {
    val topBarContext = LocalContext.current
    val topBarScope = rememberCoroutineScope()
    var clock by remember { mutableStateOf("--:--") }
    LaunchedEffect(Unit) {
        val format = SimpleDateFormat("h:mm a", Locale.US)
        while (true) {
            clock = format.format(Date())
            delay(20_000)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(sc.d(44f))
            .clip(RoundedCornerShape(sc.d(16f)))
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(horizontal = sc.d(14f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "STREAM ",
                color = Color.White,
                style = TextStyle(
                    fontFamily = DisplayFont,
                    fontSize = sc.s(19f),
                    shadow = Shadow(
                        color = Color.White.copy(alpha = 0.85f),
                        offset = Offset(0f, 0f),
                        blurRadius = sc.u * 14f
                    )
                ),
                maxLines = 1
            )
            Text(
                text = "BOX",
                color = NeonCyan,
                style = TextStyle(
                    fontFamily = DisplayFont,
                    fontSize = sc.s(19f),
                    shadow = Shadow(
                        color = NeonCyan,
                        offset = Offset(0f, 0f),
                        blurRadius = sc.u * 16f
                    )
                ),
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.width(sc.d(22f)))
        FocusBox(
            sc = sc,
            corner = 7f,
            modifier = Modifier.size(sc.d(27f)),
            background = Color.White.copy(alpha = 0.10f),
            onClick = { onSelect("Search") }
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Search",
                tint = NeonCyan,
                modifier = Modifier.size(sc.d(15f))
            )
        }
        Spacer(modifier = Modifier.width(sc.d(16f)))
        Row(
            horizontalArrangement = Arrangement.spacedBy(sc.d(2f)),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            navItems.forEach { label ->
                val active = selected == label
                var focused by remember(label) { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .scale(if (focused) 1.06f else 1f)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (focused) {
                                Brush.horizontalGradient(
                                    listOf(NeonCyan, NeonMagenta)
                                )
                            } else if (active) {
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.14f),
                                        Color.White.copy(alpha = 0.14f)
                                    )
                                )
                            } else {
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, Color.Transparent)
                                )
                            }
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .clickable { onSelect(label) }
                        .padding(horizontal = sc.d(11f), vertical = sc.d(5f))
                ) {
                    Text(
                        text = navLabel(label),
                        color = when {
                            focused -> TextOnAccent
                            active -> Color.White
                            else -> TextSecondary
                        },
                        fontSize = sc.s(13.5f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        // Manual subscription refresh: a small circular button with a
        // rotating-arrow icon, matching the circular profile button.
        FocusBox(
            sc = sc,
            corner = 15f,
            modifier = Modifier.size(sc.d(30f)),
            background = Color.White.copy(alpha = 0.10f),
            borderColor = NeonCyan,
            onClick = {
                if (!CatalogueState.loading) {
                    topBarScope.launch {
                        withContext(Dispatchers.IO) {
                            CatalogueLoader.loadActive(
                                topBarContext, force = true
                            )
                        }
                        withContext(Dispatchers.Default) {
                            TitleIndex.warmUp(topBarContext)
                        }
                    }
                }
            }
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Refresh subscription",
                tint = if (CatalogueState.loading) {
                    TextSecondary
                } else {
                    NeonCyan
                },
                modifier = Modifier.size(sc.d(16f))
            )
        }
        Spacer(modifier = Modifier.width(sc.d(8f)))
        FocusBox(
            sc = sc,
            corner = 15f,
            modifier = Modifier.size(sc.d(30f)),
            background = Color.White.copy(alpha = 0.10f),
            borderColor = NeonCyan,
            onClick = { onSelect("Profile") }
        ) {
            Text(
                text = "M",
                color = NeonCyan,
                fontSize = sc.s(13f),
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(sc.d(11f)))
        Text(
            text = clock,
            color = Color.White,
            style = TextStyle(
                fontFamily = DisplayFont,
                fontSize = sc.s(13.5f),
                shadow = Shadow(
                    color = Color.White.copy(alpha = 0.7f),
                    offset = Offset(0f, 0f),
                    blurRadius = sc.u * 10f
                )
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun FocusBox(
    sc: Scale,
    corner: Float,
    modifier: Modifier = Modifier,
    background: Color,
    borderColor: Color = Color.White.copy(alpha = 0.18f),
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .scale(if (focused) 1.08f else 1f)
            .clip(RoundedCornerShape(sc.d(corner)))
            .background(background)
            .border(
                width = sc.d(if (focused) 2f else 1f),
                color = if (focused) NeonCyan else borderColor,
                shape = RoundedCornerShape(sc.d(corner))
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun HeroButton(
    sc: Scale,
    label: String,
    primary: Boolean,
    autoFocus: Boolean = false,
    onFocused: () -> Unit = {},
    downFocus: FocusRequester? = null,
    sizeScale: Float = 1f,
    onClick: () -> Unit
) {
    var focused by remember(label) { mutableStateOf(false) }
    val focusRequester = remember(label) { FocusRequester() }
    if (autoFocus) {
        LaunchedEffect(label) {
            runCatching { focusRequester.requestFocus() }
        }
    }
    Box(
        modifier = Modifier
            .scale(if (focused) 1.06f else 1f)
            .clip(RoundedCornerShape(50))
            .background(
                when {
                    focused -> Brush.horizontalGradient(
                        listOf(NeonCyan, NeonMagenta)
                    )
                    primary -> Brush.horizontalGradient(listOf(NeonCyan, NeonBlue))
                    else -> Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.Transparent)
                    )
                }
            )
            .border(
                width = sc.d(if (focused) 2f else 1f),
                brush = Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta)),
                shape = RoundedCornerShape(50)
            )
            .focusRequester(focusRequester)
            .focusProperties {
                if (downFocus != null) down = downFocus
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable(onClick = onClick)
            .padding(
                horizontal = sc.d(22f * sizeScale),
                vertical = sc.d(8f * sizeScale)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (primary || focused) TextOnAccent else Color.White,
            fontSize = sc.s((11f * sizeScale).coerceAtLeast(7f)),
            fontWeight = FontWeight.Bold,
            letterSpacing = sc.s(1f * sizeScale)
        )
    }
}

@Composable
private fun DemoCard(sc: Scale, movie: DemoMovie) {
    var focused by remember(movie.title) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(sc.d(172f))
            .height(sc.d(63f))
            .scale(if (focused) 1.05f else 1f)
            .clip(RoundedCornerShape(sc.d(12f)))
            .background(SurfaceCard)
            .border(
                width = sc.d(if (focused) 2f else 1f),
                brush = Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta)),
                shape = RoundedCornerShape(sc.d(12f))
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { }
    ) {
        AsyncImage(
            model = movie.imageUrl,
            contentDescription = movie.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = sc.d(10f), end = sc.d(10f), bottom = sc.d(7f))
        ) {
            Text(
                text = movie.title,
                color = Color.White,
                fontSize = sc.s(10f),
                fontWeight = FontWeight.Bold,
                letterSpacing = sc.s(0.5f)
            )
            Spacer(modifier = Modifier.height(sc.d(5f)))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sc.d(2.5f))
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(movie.progress)
                        .height(sc.d(2.5f))
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta))
                        )
                )
            }
        }
    }
}

@Composable
private fun LivePill(sc: Scale, label: String) {
    var focused by remember(label) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(sc.d(172f))
            .height(sc.d(31f))
            .scale(if (focused) 1.05f else 1f)
            .clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(listOf(SurfaceLiveSelected, BgMid)))
            .border(
                width = sc.d(if (focused) 2f else 1f),
                brush = Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta)),
                shape = RoundedCornerShape(50)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { }
            .padding(horizontal = sc.d(14f)),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(sc.d(5f))
                    .clip(CircleShape)
                    .background(LiveRed)
            )
            Spacer(modifier = Modifier.width(sc.d(8f)))
            Text(
                text = label,
                color = Color.White,
                fontSize = sc.s(10.5f),
                fontWeight = FontWeight.Bold,
                letterSpacing = sc.s(1f)
            )
        }
    }
}


// ---------------------------------------------------------------------
// Live TV section: vertical folders, vertical channels, preview area.
// Demo data only for visual testing, same colours/fonts/scaling.
// ---------------------------------------------------------------------

private data class DemoChannel(
    val name: String,
    val folder: String,
    val program: String,
    val imageUrl: String,
    val id: String = "",
    val streamUrl: String = ""
)

private val demoFolders = listOf(
    "All" to 128, "News" to 24, "Sports" to 18, "Movies" to 32,
    "Entertainment" to 21, "Kids" to 12, "Documentary" to 9, "Music" to 12
)

private val demoChannels = listOf(
    DemoChannel("World News 24", "News", "Global Headlines Live", "https://images.unsplash.com/photo-1504711434969-e33886168f5c?w=900&q=85"),
    DemoChannel("City News HD", "News", "Morning Report", "https://images.unsplash.com/photo-1495020689067-958852a7765e?w=900&q=85"),
    DemoChannel("Sports Arena", "Sports", "Championship Final", "https://images.unsplash.com/photo-1461896836934-ffe607ba8211?w=900&q=85"),
    DemoChannel("Football Live", "Sports", "League Matchday", "https://images.unsplash.com/photo-1574629810360-7efbbe195018?w=900&q=85"),
    DemoChannel("Cinema One", "Movies", "The Dark World", "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?w=900&q=85"),
    DemoChannel("Movie Night", "Movies", "Last Mission", "https://images.unsplash.com/photo-1478720568477-152d9b164e26?w=900&q=85"),
    DemoChannel("Fun TV", "Entertainment", "Evening Show", "https://images.unsplash.com/photo-1522869635100-9f4c5e86aa37?w=900&q=85"),
    DemoChannel("Kids World", "Kids", "Cartoon Time", "https://images.unsplash.com/photo-1566576912321-d58ddd7a6088?w=900&q=85"),
    DemoChannel("Nature Doc", "Documentary", "Wild Nature", "https://images.unsplash.com/photo-1472396961693-142e6e269027?w=900&q=85"),
    DemoChannel("Music Box", "Music", "Top Hits Live", "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=900&q=85")
)


object ChannelHistory {
    fun record(context: android.content.Context, channelId: String) {
        if (channelId.isBlank()) return
        val prefs = context.getSharedPreferences(
            "streambox_channel_history",
            android.content.Context.MODE_PRIVATE
        )
        val current = prefs.getString("ids", "")
            ?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
        val updated = (listOf(channelId) + current.filter {
            it != channelId
        }).take(30)
        prefs.edit().putString("ids", updated.joinToString(",")).apply()
    }

    fun ids(context: android.content.Context): List<String> =
        context.getSharedPreferences(
            "streambox_channel_history",
            android.content.Context.MODE_PRIVATE
        ).getString("ids", "")
            ?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
}

@Composable
private fun LiveScreen(onNavigate: (String) -> Unit) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        val allChannels = currentChannels()
        val liveHistoryContext = LocalContext.current
        var historyIds by remember {
            mutableStateOf(ChannelHistory.ids(liveHistoryContext))
        }
        val folders = remember(allChannels, historyIds) {
            listOf(
                "All" to allChannels.size,
                "History" to historyIds.count { id ->
                    allChannels.any { it.id == id }
                }
            ) + allChannels.groupingBy { it.folder }.eachCount()
                .entries.map { it.key to it.value }
        }
        var selectedFolder by remember { mutableStateOf(LiveState.folder) }
        var selectedChannel by remember(allChannels) {
            mutableStateOf(
                allChannels.firstOrNull { it.name == LiveState.channelName }
                    ?: allChannels.first()
            )
        }
        var fullScreen by remember { mutableStateOf(false) }
        val livePlayer = remember {
            Media3PlayerFactory.createLivePlayer(liveHistoryContext)
        }
        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose {
                livePlayer.stop()
                livePlayer.release()
            }
        }
        var focusChannelName by remember { mutableStateOf<String?>(null) }
        val liveContext = LocalContext.current
        var favoriteChannelIds by remember {
            mutableStateOf(
                StreamBoxStore.activeProfile(liveContext).favorites
                    .filter {
                        it.kind == com.streambox.tv.SavedEntryKind.CHANNEL
                    }
                    .map { it.id }
                    .toSet()
            )
        }
        val channelListState = rememberLazyListState()
        val channels = when (selectedFolder) {
            "All" -> allChannels
            "History" -> historyIds.mapNotNull { id ->
                allChannels.firstOrNull { it.id == id }
            }
            else -> allChannels.filter { it.folder == selectedFolder }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f), bottom = sc.d(24f))
        ) {
            TopBar(sc, "Live TV") { onNavigate(it) }

            Spacer(modifier = Modifier.height(sc.d(18f)))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tr("LIVE TV", "البث المباشر", "TV EN DIRECT"),
                    color = Color.White,
                    fontFamily = DisplayFont,
                    fontSize = sc.s(22f)
                )
                Spacer(modifier = Modifier.width(sc.d(12f)))
                Text(
                    text = "• VIEW SCREEN",
                    color = TextSecondary,
                    fontSize = sc.s(11f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = sc.s(1f)
                )
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(sc.d(6f)))
                        .background(LiveRed)
                        .padding(horizontal = sc.d(10f), vertical = sc.d(3f))
                ) {
                    Text(
                        text = "LIVE",
                        color = Color.White,
                        fontSize = sc.s(10.5f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = sc.s(1f)
                    )
                }
                Spacer(modifier = Modifier.width(sc.d(10f)))
                Text(
                    text = "HD",
                    color = NeonCyan,
                    fontSize = sc.s(13f),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(sc.d(16f)))

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(sc.d(16f))
            ) {
                // Folders — vertical column.
                Column(modifier = Modifier.width(sc.d(196f))) {
                    Text(
                        text = "CATEGORIES",
                        color = NeonCyan,
                        fontSize = sc.s(11f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = sc.s(2f)
                    )
                    Spacer(modifier = Modifier.height(sc.d(9f)))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(sc.d(7f)),
                        contentPadding = PaddingValues(top = sc.d(5f), bottom = sc.d(8f)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folders, key = { it.first }) { (name, count) ->
                            FolderRow(
                                sc = sc,
                                name = when (name) {
                                    "Connections" -> tr(
                                        "Connections", "الاتصالات", "Connexions"
                                    )
                                    "Language" -> tr(
                                        "Language", "اللغة", "Langue"
                                    )
                                    "Appearance" -> tr(
                                        "Appearance", "المظهر", "Apparence"
                                    )
                                    "Playback" -> tr(
                                        "Playback", "التشغيل", "Lecture"
                                    )
                                    "Subtitles" -> tr(
                                        "Subtitles", "الترجمة", "Sous-titres"
                                    )
                                    "Parental" -> tr(
                                        "Parental", "الرقابة", "Contrôle parental"
                                    )
                                    "Screensaver" -> tr(
                                        "Screensaver", "شاشة التوقف",
                                        "Écran de veille"
                                    )
                                    "App Update" -> tr(
                                        "App Update", "تحديث التطبيق",
                                        "Mise à jour"
                                    )
                                    "About" -> tr(
                                        "About", "حول", "À propos"
                                    )
                                    else -> name
                                },
                                count = count,
                                selected = selectedFolder == name,
                                autoFocus = name == "All",
                                locked = PinGate.refreshTick.let {
                                    PinLock.isLocked(liveContext, "live:$name")
                                },
                                onLongClick = {
                                    toggleFolderLock(liveContext, "live:$name")
                                },
                                onClick = {
                                  gateFolder(liveContext, "live:$name") {
                                    selectedFolder = name
                                    LiveState.folder = name
                                    val first = when (name) {
                                        "All" -> allChannels.firstOrNull()
                                        "History" -> historyIds
                                            .firstNotNullOfOrNull { id ->
                                                allChannels.firstOrNull {
                                                    it.id == id
                                                }
                                            }
                                        else -> allChannels.firstOrNull {
                                            it.folder == name
                                        }
                                    }
                                    if (first != null) {
                                        // Move focus only; do not play until
                                        // the channel itself is pressed.
                                        focusChannelName = first.name
                                    }
                                  }
                                }
                            )
                        }
                    }
                }

                // Channels — vertical column.
                Column(modifier = Modifier.width(sc.d(292f))) {
                    Text(
                        text = "CHANNELS • ${channels.size} CH",
                        color = NeonCyan,
                        fontSize = sc.s(11f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = sc.s(2f)
                    )
                    Spacer(modifier = Modifier.height(sc.d(9f)))
                    LaunchedEffect(focusChannelName, channels) {
                        val idx = channels.indexOfFirst { it.name == focusChannelName }
                        if (idx >= 0) channelListState.scrollToItem(idx)
                    }
                    LazyColumn(
                        state = channelListState,
                        verticalArrangement = Arrangement.spacedBy(sc.d(7f)),
                        contentPadding = PaddingValues(top = sc.d(5f), bottom = sc.d(8f)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(channels, key = { it.name }) { channel ->
                            ChannelRow(
                                sc = sc,
                                channel = channel,
                                selected = selectedChannel.name == channel.name,
                                autoFocus = focusChannelName == channel.name,
                                favorite = channel.id.isNotBlank() &&
                                    channel.id in favoriteChannelIds,
                                onLongClick = {
                                    if (channel.id.isNotBlank()) {
                                        val nowFav = StreamBoxStore
                                            .toggleFavorite(
                                                liveContext,
                                                com.streambox.tv
                                                    .SavedWatchlistEntry(
                                                        id = channel.id,
                                                        kind = com.streambox.tv
                                                            .SavedEntryKind
                                                            .CHANNEL,
                                                        title = channel.name,
                                                        category = channel.folder,
                                                        imageUrl = channel.imageUrl
                                                    )
                                            )
                                        favoriteChannelIds =
                                            if (nowFav) {
                                                favoriteChannelIds + channel.id
                                            } else {
                                                favoriteChannelIds - channel.id
                                            }
                                    }
                                },
                                onClick = {
                                    ChannelHistory.record(
                                        liveContext, channel.id
                                    )
                                    historyIds = ChannelHistory
                                        .ids(liveContext)
                                    if (selectedChannel.name == channel.name) {
                                        fullScreen = true
                                    } else {
                                        selectedChannel = channel
                                        LiveState.channelName = channel.name
                                        LiveState.folder = selectedFolder
                                    }
                                }
                            )
                        }
                    }
                }

                // Preview area.
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE PREVIEW • ${selectedChannel.folder.uppercase()}",
                        color = NeonCyan,
                        fontSize = sc.s(11f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = sc.s(2f)
                    )
                    Spacer(modifier = Modifier.height(sc.d(9f)))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(sc.d(196f))
                            .clip(RoundedCornerShape(sc.d(14f)))
                            .background(Color.Black)
                            .border(
                                width = sc.d(1.5f),
                                brush = Brush.horizontalGradient(
                                    listOf(NeonCyan, NeonMagenta)
                                ),
                                shape = RoundedCornerShape(sc.d(14f))
                            )
                    ) {
                        if (selectedChannel.streamUrl.isNotBlank() && !fullScreen) {
                            LivePreviewVideo(
                                channel = selectedChannel,
                                player = livePlayer,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            AsyncImage(
                                model = selectedChannel.imageUrl,
                                contentDescription = selectedChannel.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(sc.d(12f))
                                .clip(RoundedCornerShape(sc.d(6f)))
                                .background(LiveRed)
                                .padding(horizontal = sc.d(9f), vertical = sc.d(3f))
                        ) {
                            Text(
                                text = "● LIVE",
                                color = Color.White,
                                fontSize = sc.s(10f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(sc.d(12f)))
                    Text(
                        text = "Playing • ${selectedChannel.name}",
                        color = Color.White,
                        fontSize = sc.s(13.5f),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(sc.d(4f)))
                    Text(
                        text = "Press again for Full Screen",
                        color = TextSecondary,
                        fontSize = sc.s(12f)
                    )
                }
            }
        }
    
        if (fullScreen && selectedChannel.streamUrl.isNotBlank()) {
            val realChannels = channels.map { ch ->
                LiveChannel(
                    id = ch.id, name = ch.name, streamUrl = ch.streamUrl,
                    sourceId = "", sourceType = IPTVSourceType.XTREAM,
                    groupTitle = ch.folder, tvgLogo = ch.imageUrl
                )
            }
            val current = realChannels.firstOrNull { it.name == selectedChannel.name }
                ?: realChannels.first()
            LivePlayerScreen(
                channel = current,
                channels = realChannels,
                onSelectChannel = { picked ->
                    channels.firstOrNull { it.name == picked.name }?.let {
                        selectedChannel = it
                        LiveState.channelName = it.name
                    }
                },
                onExit = {
                    fullScreen = false
                    focusChannelName = selectedChannel.name
                },
                sharedPlayer = livePlayer
            )
        } else if (fullScreen) {
            BackHandler {
                fullScreen = false
                focusChannelName = selectedChannel.name
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { fullScreen = false }
            ) {
                AsyncImage(
                    model = selectedChannel.imageUrl,
                    contentDescription = selectedChannel.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(sc.d(24f))
                        .clip(RoundedCornerShape(sc.d(6f)))
                        .background(LiveRed)
                        .padding(horizontal = sc.d(10f), vertical = sc.d(4f))
                ) {
                    Text(
                        text = "● LIVE",
                        color = Color.White,
                        fontSize = sc.s(11f),
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(sc.d(28f))
                ) {
                    Text(
                        text = selectedChannel.name,
                        color = Color.White,
                        fontFamily = DisplayFont,
                        fontSize = sc.s(24f)
                    )
                    Spacer(modifier = Modifier.height(sc.d(5f)))
                    Text(
                        text = selectedChannel.program,
                        color = TextSecondary,
                        fontSize = sc.s(13f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    sc: Scale,
    name: String,
    count: Int,
    selected: Boolean,
    autoFocus: Boolean = false,
    locked: Boolean = false,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit
) {
    var focused by remember(name) { mutableStateOf(false) }
    val focusRequester = remember(name) { FocusRequester() }
    LaunchedEffect(autoFocus, name) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(sc.d(38f))
            .scale(if (focused) 1.03f else 1f)
            .clip(RoundedCornerShape(sc.d(10f)))
            .background(
                if (focused) {
                    Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta))
                } else if (selected) {
                    Brush.horizontalGradient(listOf(SurfaceLiveSelected, BgMid))
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.05f))
                    )
                }
            )
            .border(
                width = sc.d(1f),
                brush = Brush.horizontalGradient(
                    if (selected || focused) listOf(NeonCyan, NeonMagenta)
                    else listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))
                ),
                shape = RoundedCornerShape(sc.d(10f))
            )
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val code = event.nativeKeyEvent.keyCode
                val isOk = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                    code == android.view.KeyEvent.KEYCODE_ENTER ||
                    code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                if (isOk && event.type == KeyEventType.KeyDown &&
                    event.nativeKeyEvent.repeatCount >= 1
                ) {
                    onLongClick()
                    true
                } else {
                    false
                }
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = sc.d(13f)),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (locked) {
                Text(
                    text = "🔒 ",
                    fontSize = sc.s(11f)
                )
            }
            Text(
                text = name,
                color = if (focused) TextOnAccent else Color.White,
                fontSize = sc.s(13f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            if (count >= 0) Text(
                text = count.toString(),
                color = if (focused) TextOnAccent else NeonCyan,
                fontSize = sc.s(11.5f),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelRow(
    sc: Scale,
    channel: DemoChannel,
    selected: Boolean,
    autoFocus: Boolean = false,
    favorite: Boolean = false,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit
) {
    var focused by remember(channel.name) { mutableStateOf(false) }
    var longFired by remember(channel.name) { mutableStateOf(false) }
    val focusRequester = remember(channel.name) { FocusRequester() }
    LaunchedEffect(autoFocus, channel.name) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(sc.d(46f))
            .scale(if (focused) 1.03f else 1f)
            .clip(RoundedCornerShape(sc.d(10f)))
            .background(
                if (focused) {
                    Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta))
                } else if (selected) {
                    Brush.horizontalGradient(listOf(SurfaceLiveSelected, BgMid))
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.05f))
                    )
                }
            )
            .border(
                width = sc.d(1f),
                brush = Brush.horizontalGradient(
                    if (selected || focused) listOf(NeonCyan, NeonMagenta)
                    else listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))
                ),
                shape = RoundedCornerShape(sc.d(10f))
            )
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { event ->
                val isOk = event.key == Key.DirectionCenter ||
                    event.key == Key.Enter || event.key == Key.NumPadEnter
                if (!isOk) {
                    false
                } else if (event.type == KeyEventType.KeyDown &&
                    event.nativeKeyEvent.repeatCount >= 1
                ) {
                    // Held OK = long press: favorite, swallow the click.
                    if (!longFired) {
                        longFired = true
                        onLongClick()
                    }
                    true
                } else if (event.type == KeyEventType.KeyUp && longFired) {
                    longFired = false
                    true
                } else {
                    false
                }
            }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = sc.d(12f)),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = if (focused) TextOnAccent else Color.White,
                    fontSize = sc.s(13f),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = channel.program,
                    color = if (focused) TextOnAccent.copy(alpha = 0.75f) else TextSecondary,
                    fontSize = sc.s(10.5f),
                    maxLines = 1
                )
            }
            if (favorite) {
                Text(
                    text = "♥",
                    color = if (focused) TextOnAccent else NeonMagenta,
                    fontSize = sc.s(15f),
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(sc.d(6f)))
            }
            if (selected) {
                Text(
                    text = "●",
                    color = if (focused) TextOnAccent else LiveRed,
                    fontSize = sc.s(11f)
                )
            }
        }
    }
}


// ---------------------------------------------------------------------
// Movies section: vertical folders with counts (All / Recently Added /
// Continue Watching / categories), sort options, poster grid.
// Demo data only for visual testing.
// ---------------------------------------------------------------------

private data class DemoFilm(
    val title: String,
    val category: String,
    val year: String,
    val rating: Double,
    val addedOrder: Int,
    val progress: Float,
    val imageUrl: String,
    val id: String = "",
    val streamUrl: String = "",
    val plot: String = ""
)

private val demoFilms = listOf(
    DemoFilm("Beyond Space", "Sci-Fi", "2026", 8.7, 14, 0.8f, "https://images.unsplash.com/photo-1446776811953-b23d57bd21aa?w=600&q=85"),
    DemoFilm("Dark Horizon", "Action", "2025", 8.2, 9, 0f, "https://images.unsplash.com/photo-1519608487953-e999c86e7455?w=600&q=85"),
    DemoFilm("The Last Journey", "Adventure", "2025", 8.9, 12, 0.45f, "https://images.unsplash.com/photo-1470770841072-f978cf4d019e?w=600&q=85"),
    DemoFilm("Silent World", "Drama", "2024", 7.8, 4, 0f, "https://images.unsplash.com/photo-1518837695005-2083093ee35b?w=600&q=85"),
    DemoFilm("Night Escape", "Thriller", "2026", 8.4, 15, 0.25f, "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=600&q=85"),
    DemoFilm("Lost Kingdom", "Adventure", "2025", 8.1, 8, 0f, "https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?w=600&q=85"),
    DemoFilm("Wild Nature", "Documentary", "2024", 9.1, 3, 0f, "https://images.unsplash.com/photo-1472396961693-142e6e269027?w=600&q=85"),
    DemoFilm("The Blue Planet", "Adventure", "2025", 8.6, 11, 0.6f, "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?w=600&q=85"),
    DemoFilm("Final Mission", "Action", "2026", 8.8, 13, 0f, "https://images.unsplash.com/photo-1503376780353-7e6692767b70?w=600&q=85"),
    DemoFilm("Deep Universe", "Sci-Fi", "2025", 9.0, 10, 0f, "https://images.unsplash.com/photo-1462331940025-496dfbfc7564?w=600&q=85"),
    DemoFilm("Frozen Land", "Drama", "2024", 7.9, 2, 0f, "https://images.unsplash.com/photo-1517299321609-52687d1bc55a?w=600&q=85"),
    DemoFilm("The Great Race", "Action", "2025", 7.6, 6, 0.35f, "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=600&q=85"),
    DemoFilm("Magic Forest", "Adventure", "2026", 8.3, 7, 0f, "https://images.unsplash.com/photo-1441974231531-c6227db76b6e?w=600&q=85"),
    DemoFilm("Ocean Deep", "Documentary", "2025", 8.5, 5, 0f, "https://images.unsplash.com/photo-1439405326854-014607f694d7?w=600&q=85"),
    DemoFilm("City Lights", "Drama", "2026", 8.0, 1, 0.55f, "https://images.unsplash.com/photo-1477959858617-67f85cf4f1df?w=600&q=85")
)

private enum class MovieSort(val label: String) {
    PROVIDER("Provider"),
    TOP_RATED("Top Rated"),
    RECENT("Recently Added")
}

private object PinGate {
    var pendingKey by mutableStateOf<String?>(null)
    var pendingAction: (() -> Unit)? = null
    var lockKey by mutableStateOf<String?>(null)
    var setPinForKey by mutableStateOf<String?>(null)
    var refreshTick by mutableStateOf(0)
}

private fun gateFolder(
    context: android.content.Context,
    key: String,
    action: () -> Unit
) {
    if (PinLock.isLocked(context, key) && key !in PinSession.unlocked) {
        PinGate.pendingKey = key
        PinGate.pendingAction = action
    } else {
        action()
    }
}

private fun toggleFolderLock(
    context: android.content.Context,
    key: String
) {
    when {
        !PinLock.hasPin(context) -> PinGate.setPinForKey = key
        PinLock.isLocked(context, key) -> PinGate.lockKey = key
        else -> {
            PinLock.setLocked(context, key, true)
            PinSession.unlocked.remove(key)
            PinGate.refreshTick++
        }
    }
}

private object HomeTopCache {
    var movies: List<DemoFilm> = emptyList()
    var series: List<DemoFilm> = emptyList()
    var backdrops: Map<String, String> = emptyMap()
}

private object MoviesBrowseState {
    var folder = "All"
    var sort = MovieSort.PROVIDER
    var focusKey = ""
    var returningFromDetails = false
    val gridState = LazyGridState()
}

private object SeriesBrowseState {
    var folder = "All"
    var sort = MovieSort.PROVIDER
    var focusKey = ""
    var returningFromDetails = false
    val gridState = LazyGridState()
}

@Composable
private fun MoviesScreen(onNavigate: (String) -> Unit) {
    val moviesContext = LocalContext.current
    var details by remember { mutableStateOf<DemoFilm?>(null) }
    val currentDetails = details
    if (currentDetails != null) {
        MovieDetails(movie = currentDetails, onBack = {
            MoviesBrowseState.returningFromDetails = true
            details = null
        })
        return
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        var selectedFolder by remember { mutableStateOf(MoviesBrowseState.folder) }
        var focusKey by remember { mutableStateOf(MoviesBrowseState.focusKey) }
        var folderTick by remember { mutableStateOf(0) }
        var sort by remember { mutableStateOf(MoviesBrowseState.sort) }

        val allFilms = currentFilms()
        val recentAt = remember(allFilms) { recentThreshold(allFilms) }
        val categoryCounts = remember(allFilms) {
            allFilms.groupingBy { it.category }.eachCount()
        }
        val folders: List<Pair<String, Int>> = listOf(
            "All" to allFilms.size,
            "Recently Added" to allFilms.count { it.addedOrder >= recentAt },
            "Continue Watching" to allFilms.count { it.progress > 0f }
        ) + categoryCounts.entries.map { it.key to it.value }

        val sorted = remember(selectedFolder, sort, allFilms, recentAt) {
            val filtered = when (selectedFolder) {
                "All" -> allFilms
                "Recently Added" -> allFilms.filter { it.addedOrder >= recentAt }
                "Continue Watching" -> allFilms.filter { it.progress > 0f }
                else -> allFilms.filter { it.category == selectedFolder }
            }
            when (sort) {
                MovieSort.PROVIDER -> filtered
                MovieSort.TOP_RATED -> filtered.sortedByDescending { it.rating }
                MovieSort.RECENT -> filtered.sortedByDescending { it.addedOrder }
            }
        }

        LaunchedEffect(Unit) {
            if (MoviesBrowseState.returningFromDetails) {
                MoviesBrowseState.returningFromDetails = false
            } else {
                // Fresh entry to the section: All folder, first item.
                selectedFolder = "All"
                MoviesBrowseState.folder = "All"
                focusKey = allFilms.firstOrNull()
                    ?.let { it.id + it.title } ?: ""
                MoviesBrowseState.focusKey = focusKey
                runCatching { MoviesBrowseState.gridState.scrollToItem(0) }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f), bottom = sc.d(24f))
        ) {
            TopBar(sc, "Movies") { onNavigate(it) }

            Spacer(modifier = Modifier.height(sc.d(18f)))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tr("MOVIES", "الأفلام", "FILMS"),
                    color = Color.White,
                    fontFamily = DisplayFont,
                    fontSize = sc.s(22f)
                )
                Spacer(modifier = Modifier.width(sc.d(12f)))
                Text(
                    text = "Discover your next favorite story",
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${sorted.size} MOVIES",
                    color = NeonCyan,
                    fontSize = sc.s(11f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = sc.s(1.5f)
                )
            }

            Spacer(modifier = Modifier.height(sc.d(16f)))

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(sc.d(16f))
            ) {
                // Folders — vertical, with movie counts.
                Column(modifier = Modifier.width(sc.d(206f))) {
                    Text(
                        text = "CATEGORIES",
                        color = NeonCyan,
                        fontSize = sc.s(11f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = sc.s(2f)
                    )
                    Spacer(modifier = Modifier.height(sc.d(9f)))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(sc.d(7f)),
                        contentPadding = PaddingValues(top = sc.d(5f), bottom = sc.d(8f)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folders, key = { it.first }) { (name, count) ->
                            FolderRow(
                                sc = sc,
                                name = when (name) {
                                    "Connections" -> tr(
                                        "Connections", "الاتصالات", "Connexions"
                                    )
                                    "Language" -> tr(
                                        "Language", "اللغة", "Langue"
                                    )
                                    "Appearance" -> tr(
                                        "Appearance", "المظهر", "Apparence"
                                    )
                                    "Playback" -> tr(
                                        "Playback", "التشغيل", "Lecture"
                                    )
                                    "Subtitles" -> tr(
                                        "Subtitles", "الترجمة", "Sous-titres"
                                    )
                                    "Parental" -> tr(
                                        "Parental", "الرقابة", "Contrôle parental"
                                    )
                                    "App Update" -> tr(
                                        "App Update", "تحديث التطبيق",
                                        "Mise à jour"
                                    )
                                    "About" -> tr(
                                        "About", "حول", "À propos"
                                    )
                                    else -> name
                                },
                                count = count,
                                selected = selectedFolder == name,
                                autoFocus = name == "All" && focusKey.isBlank(),
                                locked = PinGate.refreshTick.let {
                                    PinLock.isLocked(
                                        moviesContext, "movies:$name"
                                    )
                                },
                                onLongClick = {
                                    toggleFolderLock(
                                        moviesContext, "movies:$name"
                                    )
                                },
                                onClick = {
                                    gateFolder(
                                        moviesContext, "movies:$name"
                                    ) {
                                        selectedFolder = name
                                        MoviesBrowseState.folder = name
                                        folderTick++
                                    }
                                }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    // Sort options.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(sc.d(8f))
                    ) {
                        Text(
                            text = "Sort:",
                            color = TextSecondary,
                            fontSize = sc.s(12f),
                            fontWeight = FontWeight.Bold
                        )
                        MovieSort.entries.forEach { option ->
                            SortPill(
                                sc = sc,
                                label = option.label,
                                selected = sort == option,
                                onClick = {
                                    sort = option
                                    MoviesBrowseState.sort = option
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(sc.d(12f)))

                    LaunchedEffect(folderTick) {
                        if (folderTick > 0) {
                            runCatching { MoviesBrowseState.gridState.scrollToItem(0) }
                            focusKey = sorted.firstOrNull()
                                ?.let { it.id + it.title } ?: ""
                            MoviesBrowseState.focusKey = focusKey
                        }
                    }
                    if (sorted.isEmpty()) {
                        Text(
                            text = "No movies in this category yet",
                            color = TextSecondary,
                            fontSize = sc.s(13f)
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(cardColumns()),
                            contentPadding = PaddingValues(
                                top = sc.d(8f), bottom = sc.d(10f),
                                start = sc.d(4f), end = sc.d(4f)
                            ),
                            horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                            verticalArrangement = Arrangement.spacedBy(sc.d(13f)),
                            state = MoviesBrowseState.gridState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            gridItems(sorted, key = { it.id + it.title }) { film ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PosterCard(
                                        sc, film, big = true,
                                        autoFocus = focusKey == film.id + film.title,
                                        onFocused = {
                                            focusKey = film.id + film.title
                                            MoviesBrowseState.focusKey = focusKey
                                        }
                                    ) { details = film }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SortPill(sc: Scale, label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember(label) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .scale(if (focused) 1.06f else 1f)
            .clip(RoundedCornerShape(50))
            .background(
                if (focused) {
                    Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta))
                } else if (selected) {
                    Brush.horizontalGradient(listOf(SurfaceLiveSelected, BgMid))
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.05f))
                    )
                }
            )
            .border(
                width = sc.d(1f),
                brush = Brush.horizontalGradient(
                    if (selected || focused) listOf(NeonCyan, NeonMagenta)
                    else listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))
                ),
                shape = RoundedCornerShape(50)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = sc.d(14f), vertical = sc.d(6f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (focused) TextOnAccent else Color.White,
            fontSize = sc.s(11.5f),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PosterCard(
    sc: Scale,
    film: DemoFilm,
    big: Boolean = false,
    autoFocus: Boolean = false,
    onFocused: () -> Unit = {},
    onClick: () -> Unit = {}
) {
    val cardFocus = remember(film.id, film.title) { FocusRequester() }
    LaunchedEffect(autoFocus, film.id, film.title) {
        if (autoFocus) runCatching { cardFocus.requestFocus() }
    }
    var focused by remember(film.title) { mutableStateOf(false) }
    val cardContext = LocalContext.current
    val cardShape = remember {
        StreamBoxStore.settings(cardContext).cardShape
    }
    // Card size matches MAX-STREAM exactly: 128 wide x 192 high on the
    // 960-wide canvas (Square 128x128, Wide 128x72). The width is capped
    // at 128 and the height follows by aspect ratio, so the card keeps
    // that size whatever column count the grid uses.
    val cardAspect = when {
        !big -> 128f / 192f
        cardShape == "Square" -> 1f
        cardShape == "Wide" -> 128f / 72f
        else -> 128f / 192f
    }
    Column {
        Box(
            modifier = Modifier
                .widthIn(max = sc.d(128f))
                .fillMaxWidth()
                .aspectRatio(cardAspect)
                .scale(if (focused) 1.04f else 1f)
                .clip(RoundedCornerShape(sc.d(11f)))
                .background(SurfaceCard)
                .border(
                    width = sc.d(if (focused) 2f else 1f),
                    brush = Brush.horizontalGradient(
                        if (focused) listOf(NeonCyan, NeonMagenta)
                        else listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))
                    ),
                    shape = RoundedCornerShape(sc.d(11f))
                )
                .focusRequester(cardFocus)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                }
                .clickable(onClick = onClick)
        ) {
            AsyncImage(
                model = film.imageUrl,
                contentDescription = film.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                        )
                    )
            )
            if (big) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(sc.d(9f))
                ) {
                    Text(
                        text = film.title,
                        color = Color.White,
                        fontSize = sc.s(12f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 2
                    )
                    Text(
                        text = "${film.year}  •  ${film.category}",
                        color = TextSecondary,
                        fontSize = sc.s(10f),
                        maxLines = 1
                    )
                }
            }
            if (film.progress > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(sc.d(4f))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(film.progress.coerceIn(0f, 1f))
                            .height(sc.d(4f))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(NeonCyan, NeonMagenta)
                                )
                            )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(sc.d(7f))
                    .clip(RoundedCornerShape(sc.d(6f)))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = sc.d(7f), vertical = sc.d(2.5f))
            ) {
                Text(
                    text = "★ ${film.rating}",
                    color = NeonCyan,
                    fontSize = sc.s(10f),
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (!big) {
        Spacer(modifier = Modifier.height(sc.d(6f)))
        Text(
            text = film.title,
            color = Color.White,
            fontSize = sc.s(11.5f),
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = "${film.year}  •  ${film.category}",
            color = TextSecondary,
            fontSize = sc.s(10f),
            maxLines = 1
        )
        }
    }
}


// ---------------------------------------------------------------------
// Series section: same style as Movies — vertical folders with counts
// (All / Recently Added / Continue Watching / categories), sort
// options, poster grid, and a details view with seasons & episodes.
// Demo data only for visual testing.
// ---------------------------------------------------------------------

private val demoSeries = listOf(
    DemoFilm("Empire Falls", "Drama", "2026", 9.2, 14, 0.55f, "https://images.unsplash.com/photo-1477959858617-67f85cf4f1df?w=600&q=85"),
    DemoFilm("Dark Horizon", "Thriller", "2025", 8.8, 9, 0f, "https://images.unsplash.com/photo-1519608487953-e999c86e7455?w=600&q=85"),
    DemoFilm("Beyond Space", "Sci-Fi", "2026", 9.0, 13, 0.7f, "https://images.unsplash.com/photo-1446776811953-b23d57bd21aa?w=600&q=85"),
    DemoFilm("The Last Journey", "Adventure", "2025", 8.6, 11, 0f, "https://images.unsplash.com/photo-1470770841072-f978cf4d019e?w=600&q=85"),
    DemoFilm("City of Shadows", "Crime", "2025", 8.9, 12, 0.3f, "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=600&q=85"),
    DemoFilm("Silent World", "Drama", "2024", 8.1, 4, 0f, "https://images.unsplash.com/photo-1518837695005-2083093ee35b?w=600&q=85"),
    DemoFilm("Wild Nature", "Documentary", "2024", 9.3, 3, 0f, "https://images.unsplash.com/photo-1472396961693-142e6e269027?w=600&q=85"),
    DemoFilm("Lost Kingdom", "Adventure", "2025", 8.4, 8, 0.45f, "https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?w=600&q=85"),
    DemoFilm("Deep Universe", "Sci-Fi", "2025", 8.7, 10, 0f, "https://images.unsplash.com/photo-1462331940025-496dfbfc7564?w=600&q=85"),
    DemoFilm("Night Escape", "Thriller", "2026", 8.3, 15, 0f, "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=600&q=85"),
    DemoFilm("Frozen Land", "Drama", "2024", 7.9, 2, 0.2f, "https://images.unsplash.com/photo-1517299321609-52687d1bc55a?w=600&q=85"),
    DemoFilm("Magic Forest", "Adventure", "2026", 8.5, 7, 0f, "https://images.unsplash.com/photo-1441974231531-c6227db76b6e?w=600&q=85"),
    DemoFilm("Ocean Deep", "Documentary", "2025", 8.8, 5, 0f, "https://images.unsplash.com/photo-1439405326854-014607f694d7?w=600&q=85"),
    DemoFilm("Final Mission", "Action", "2026", 8.6, 6, 0.65f, "https://images.unsplash.com/photo-1503376780353-7e6692767b70?w=600&q=85"),
    DemoFilm("The Blue Planet", "Documentary", "2025", 9.1, 1, 0f, "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?w=600&q=85")
)

@Composable
private fun SeriesScreen(onNavigate: (String) -> Unit) {
    val seriesContext = LocalContext.current
    var details by remember { mutableStateOf<DemoFilm?>(null) }
    val current = details
    if (current != null) {
        SeriesDetails(series = current, onBack = {
            SeriesBrowseState.returningFromDetails = true
            details = null
        })
        return
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        var selectedFolder by remember { mutableStateOf(SeriesBrowseState.folder) }
        var focusKey by remember { mutableStateOf(SeriesBrowseState.focusKey) }
        var folderTick by remember { mutableStateOf(0) }
        var sort by remember { mutableStateOf(SeriesBrowseState.sort) }

        val allSeries = currentSeries()
        val recentAt = remember(allSeries) { recentThreshold(allSeries) }
        val categoryCounts = remember(allSeries) {
            allSeries.groupingBy { it.category }.eachCount()
        }
        val folders: List<Pair<String, Int>> = listOf(
            "All" to allSeries.size,
            "Recently Added" to allSeries.count { it.addedOrder >= recentAt },
            "Continue Watching" to allSeries.count { it.progress > 0f }
        ) + categoryCounts.entries.map { it.key to it.value }

        val sorted = remember(selectedFolder, sort, allSeries, recentAt) {
            val filtered = when (selectedFolder) {
                "All" -> allSeries
                "Recently Added" -> allSeries.filter { it.addedOrder >= recentAt }
                "Continue Watching" -> allSeries.filter { it.progress > 0f }
                else -> allSeries.filter { it.category == selectedFolder }
            }
            when (sort) {
                MovieSort.PROVIDER -> filtered
                MovieSort.TOP_RATED -> filtered.sortedByDescending { it.rating }
                MovieSort.RECENT -> filtered.sortedByDescending { it.addedOrder }
            }
        }

        LaunchedEffect(Unit) {
            if (SeriesBrowseState.returningFromDetails) {
                SeriesBrowseState.returningFromDetails = false
            } else {
                // Fresh entry to the section: All folder, first item.
                selectedFolder = "All"
                SeriesBrowseState.folder = "All"
                focusKey = allSeries.firstOrNull()
                    ?.let { it.id + it.title } ?: ""
                SeriesBrowseState.focusKey = focusKey
                runCatching { SeriesBrowseState.gridState.scrollToItem(0) }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f), bottom = sc.d(24f))
        ) {
            TopBar(sc, "Series") { onNavigate(it) }

            Spacer(modifier = Modifier.height(sc.d(18f)))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tr("SERIES", "المسلسلات", "SÉRIES"),
                    color = Color.White,
                    fontFamily = DisplayFont,
                    fontSize = sc.s(22f)
                )
                Spacer(modifier = Modifier.width(sc.d(12f)))
                Text(
                    text = "Explore your favorite TV shows",
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${sorted.size} SERIES",
                    color = NeonCyan,
                    fontSize = sc.s(11f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = sc.s(1.5f)
                )
            }

            Spacer(modifier = Modifier.height(sc.d(16f)))

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(sc.d(16f))
            ) {
                Column(modifier = Modifier.width(sc.d(206f))) {
                    Text(
                        text = "CATEGORIES",
                        color = NeonCyan,
                        fontSize = sc.s(11f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = sc.s(2f)
                    )
                    Spacer(modifier = Modifier.height(sc.d(9f)))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(sc.d(7f)),
                        contentPadding = PaddingValues(top = sc.d(5f), bottom = sc.d(8f)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folders, key = { it.first }) { (name, count) ->
                            FolderRow(
                                sc = sc,
                                name = when (name) {
                                    "Connections" -> tr(
                                        "Connections", "الاتصالات", "Connexions"
                                    )
                                    "Language" -> tr(
                                        "Language", "اللغة", "Langue"
                                    )
                                    "Appearance" -> tr(
                                        "Appearance", "المظهر", "Apparence"
                                    )
                                    "Playback" -> tr(
                                        "Playback", "التشغيل", "Lecture"
                                    )
                                    "Subtitles" -> tr(
                                        "Subtitles", "الترجمة", "Sous-titres"
                                    )
                                    "Parental" -> tr(
                                        "Parental", "الرقابة", "Contrôle parental"
                                    )
                                    "App Update" -> tr(
                                        "App Update", "تحديث التطبيق",
                                        "Mise à jour"
                                    )
                                    "About" -> tr(
                                        "About", "حول", "À propos"
                                    )
                                    else -> name
                                },
                                count = count,
                                selected = selectedFolder == name,
                                autoFocus = name == "All" && focusKey.isBlank(),
                                locked = PinGate.refreshTick.let {
                                    PinLock.isLocked(
                                        seriesContext, "series:$name"
                                    )
                                },
                                onLongClick = {
                                    toggleFolderLock(
                                        seriesContext, "series:$name"
                                    )
                                },
                                onClick = {
                                    gateFolder(
                                        seriesContext, "series:$name"
                                    ) {
                                        selectedFolder = name
                                        SeriesBrowseState.folder = name
                                        folderTick++
                                    }
                                }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(sc.d(8f))
                    ) {
                        Text(
                            text = "Sort:",
                            color = TextSecondary,
                            fontSize = sc.s(12f),
                            fontWeight = FontWeight.Bold
                        )
                        MovieSort.entries.forEach { option ->
                            SortPill(
                                sc = sc,
                                label = option.label,
                                selected = sort == option,
                                onClick = {
                                    sort = option
                                    SeriesBrowseState.sort = option
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(sc.d(12f)))

                    LaunchedEffect(folderTick) {
                        if (folderTick > 0) {
                            runCatching { SeriesBrowseState.gridState.scrollToItem(0) }
                            focusKey = sorted.firstOrNull()
                                ?.let { it.id + it.title } ?: ""
                            SeriesBrowseState.focusKey = focusKey
                        }
                    }
                    if (sorted.isEmpty()) {
                        Text(
                            text = "No series in this category yet",
                            color = TextSecondary,
                            fontSize = sc.s(13f)
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(cardColumns()),
                            contentPadding = PaddingValues(
                                top = sc.d(8f), bottom = sc.d(10f),
                                start = sc.d(4f), end = sc.d(4f)
                            ),
                            horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                            verticalArrangement = Arrangement.spacedBy(sc.d(13f)),
                            state = SeriesBrowseState.gridState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            gridItems(sorted, key = { it.id + it.title }) { series ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    PosterCard(
                                        sc, series, big = true,
                                        autoFocus = focusKey == series.id + series.title,
                                        onFocused = {
                                            focusKey = series.id + series.title
                                            SeriesBrowseState.focusKey = focusKey
                                        }
                                    ) { details = series }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesDetails(series: DemoFilm, onBack: () -> Unit) {
    var actor by remember(series.id, series.title) { mutableStateOf<TmdbActor?>(null) }
    var nestedMovie by remember(series.id, series.title) { mutableStateOf<DemoFilm?>(null) }
    var nestedSeries by remember(series.id, series.title) { mutableStateOf<DemoFilm?>(null) }
    val currentNestedMovie = nestedMovie
    if (currentNestedMovie != null) {
        MovieDetails(movie = currentNestedMovie, onBack = { nestedMovie = null })
        return
    }
    val currentNestedSeries = nestedSeries
    if (currentNestedSeries != null) {
        SeriesDetails(series = currentNestedSeries, onBack = { nestedSeries = null })
        return
    }
    val currentActor = actor
    if (currentActor != null) {
        ActorWorksScreen(
            actor = currentActor,
            onBack = { actor = null },
            onOpenMovie = { nestedMovie = it },
            onOpenSeries = { nestedSeries = it }
        )
        return
    }
    var playIndex by remember(series.id, series.title) { mutableStateOf(-1) }
    var realEpisodes by remember(series.id, series.title) {
        mutableStateOf<List<com.streambox.tv.Episode>>(emptyList())
    }
    if (playIndex >= 0 && realEpisodes.isNotEmpty()) {
        VodPlayerScreen(
            items = realEpisodes.map { ep ->
                VodPlaybackItem(
                    id = ep.id,
                    title = ep.title,
                    streamUrl = ep.streamUrl,
                    posterUrl = series.imageUrl,
                    season = ep.season,
                    episode = ep.episode,
                    seriesId = series.id
                )
            },
            initialIndex = playIndex,
            onBack = { playIndex = -1 }
        )
        return
    }
    BackHandler { onBack() }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        val context = LocalContext.current
        var season by remember(series.title) { mutableStateOf(1) }
        var loadingEpisodes by remember(series.id) { mutableStateOf(false) }
        var plot by remember(series.id, series.title) { mutableStateOf(series.plot) }
        var backdrop by remember(series.id, series.title) { mutableStateOf("") }
        var cast by remember(series.id, series.title) {
            mutableStateOf<List<TmdbActor>>(emptyList())
        }
        var trailerKey by remember(series.id, series.title) {
            mutableStateOf("")
        }
        var metaLine by remember(series.id, series.title) {
            mutableStateOf("")
        }
        var inList by remember(series.id, series.title) {
            mutableStateOf(StreamBoxStore.isFavorite(context, series.id))
        }
        LaunchedEffect(series.id) {
            val real = CatalogueState.catalogue?.series
                ?.firstOrNull { it.id == series.id }
            if (real != null) {
                loadingEpisodes = true
                realEpisodes = withContext(Dispatchers.IO) {
                    runCatching { CatalogueLoader.fetchEpisodes(context, real) }
                        .getOrDefault(emptyList())
                }
                loadingEpisodes = false
                realEpisodes.minOfOrNull { it.season }?.let { season = it }
                if (plot.isBlank()) {
                    plot = withContext(Dispatchers.IO) {
                        runCatching {
                            CatalogueLoader.fetchSeriesPlot(context, real)
                        }.getOrDefault("")
                    }
                }
            }
            val apiKey = StreamBoxStore.settings(context).tmdbApiKey
            if (apiKey.isNotBlank()) {
                val info = TmdbClient.titleInfo(apiKey, series.title, series.year, true)
                if (plot.isBlank()) plot = info.overview
                backdrop = info.backdropUrl
                cast = info.cast
                trailerKey = info.trailerKey
                metaLine = buildMetaLine(
                    year = series.year,
                    genres = info.genres,
                    runtimeMin = info.runtimeMin,
                    certification = info.certification,
                    voteAverage = info.voteAverage
                )
            }
        }
        val seasons = if (realEpisodes.isNotEmpty()) {
            realEpisodes.map { it.season }.distinct().sorted()
        } else {
            listOf(1, 2, 3)
        }
        val seasonEpisodes = realEpisodes.filter { it.season == season }
        val episodeContext = LocalContext.current
        val episodeProgress = remember(realEpisodes) {
            StreamBoxStore.progressMap(episodeContext)
        }
        val episodes = if (seasonEpisodes.isNotEmpty()) {
            seasonEpisodes.map {
                Triple(it.episode, it.title, episodeProgress[it.streamUrl] ?: 0f)
            }
        } else {
            (1..8).map { ep ->
                Triple(ep, "Episode $ep", if (season == 1 && ep <= 3) 0.9f else 0f)
            }
        }

        // One scrolling page: header, buttons, description, cast,
        // seasons and episodes are all items of the same list, so
        // Down always reaches the episodes instead of focus getting
        // stuck when the fixed layout overflowed the screen height.
        LazyColumn(modifier = Modifier.fillMaxSize()) {
          item {
            // Header: text on the left, big frameless poster on the
            // right, backdrop faint behind everything.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sc.d(210f))
            ) {
                if (backdrop.isNotBlank()) {
                    AsyncImage(
                        model = backdrop,
                        contentDescription = series.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        alpha = 0.35f
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(BgBase, Color.Transparent)
                                )
                            )
                    )
                }
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(
                                start = sc.d(54f), end = sc.d(24f),
                                top = sc.d(22f)
                            )
                    ) {
                        HeroButton(sc, "‹  BACK TO SERIES", primary = false) {
                            onBack()
                        }
                        Spacer(modifier = Modifier.height(sc.d(16f)))
                        Text(
                            text = series.title.uppercase(),
                            color = Color.White,
                            fontFamily = DisplayFont,
                            fontSize = sc.s(27f),
                            lineHeight = sc.s(32f),
                            maxLines = 2
                        )
                        Spacer(modifier = Modifier.height(sc.d(10f)))
                        Row(horizontalArrangement = Arrangement.spacedBy(sc.d(8f))) {
                            DetailBadge(sc, "★ ${"%.1f".format(series.rating)}")
                            DetailBadge(sc, series.year)
                            DetailBadge(sc, series.category)
                            DetailBadge(sc, "${seasons.size} Seasons")
                        }
                        if (metaLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(sc.d(10f)))
                            Text(
                                text = metaLine,
                                color = Color.White,
                                fontSize = sc.s(13f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(sc.d(216f))
                            .fillMaxHeight()
                    ) {
                        AsyncImage(
                            model = series.imageUrl,
                            contentDescription = series.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(BgBase, Color.Transparent)
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            BgBase.copy(alpha = 0.55f)
                                        )
                                    )
                                )
                        )
                    }
                }
            }
          }
          item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = sc.d(54f), end = sc.d(54f),
                        top = sc.d(6f)
                    )
            ) {
            val plotFocusRequester = remember(series.id) { FocusRequester() }
            Row(horizontalArrangement = Arrangement.spacedBy(sc.d(10f))) {
                HeroButton(
                    sc, "▶  PLAY", primary = true, autoFocus = true,
                    downFocus = plotFocusRequester
                ) {
                    if (realEpisodes.isNotEmpty()) playIndex = 0
                }
                HeroButton(
                    sc,
                    if (inList) "♥ FAVORITE" else "♡ ADD TO FAVORITES",
                    primary = false,
                    downFocus = plotFocusRequester
                ) {
                    if (series.id.isNotBlank()) {
                        inList = StreamBoxStore.toggleFavorite(
                            context,
                            com.streambox.tv.SavedWatchlistEntry(
                                id = series.id,
                                kind = com.streambox.tv.SavedEntryKind.SERIES,
                                title = series.title,
                                category = series.category,
                                imageUrl = series.imageUrl,
                                year = series.year
                            )
                        )
                    }
                }
                if (trailerKey.isNotBlank()) {
                    HeroButton(
                        sc, "▶  TRAILER", primary = false,
                        downFocus = plotFocusRequester
                    ) {
                        openTrailer(context, trailerKey)
                    }
                }
            }
            Spacer(modifier = Modifier.height(sc.d(12f)))
            // Description: focus it with Down from PLAY, scroll it with
            // Up/Down, and Down at its end moves on to cast/episodes.
            // It lives outside the fixed-height header, so a long plot
            // can no longer be clipped or pushed out of sight when the
            // trailer/meta data arrives.
            val plotScroll = rememberScrollState()
            val plotScope = rememberCoroutineScope()
            var plotFocused by remember(series.id) { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(sc.d(104f))
                    .clip(RoundedCornerShape(sc.d(12f)))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(
                        width = sc.d(if (plotFocused) 2f else 1f),
                        color = if (plotFocused) NeonCyan
                        else Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(sc.d(12f))
                    )
                    .onFocusChanged { plotFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) {
                            false
                        } else if (event.key == Key.DirectionDown &&
                            plotScroll.value < plotScroll.maxValue
                        ) {
                            plotScope.launch {
                                plotScroll.animateScrollTo(
                                    (plotScroll.value + 90)
                                        .coerceAtMost(plotScroll.maxValue)
                                )
                            }
                            true
                        } else if (event.key == Key.DirectionUp &&
                            plotScroll.value > 0
                        ) {
                            plotScope.launch {
                                plotScroll.animateScrollTo(
                                    (plotScroll.value - 90).coerceAtLeast(0)
                                )
                            }
                            true
                        } else {
                            false
                        }
                    }
                    .focusRequester(plotFocusRequester)
                    .focusable()
                    .padding(horizontal = sc.d(14f), vertical = sc.d(10f))
            ) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr
                ) {
                    Text(
                        text = plot.ifBlank {
                            if (loadingEpisodes) {
                                "Loading description…"
                            } else {
                                "No description available from the provider."
                            }
                        },
                        color = TextSecondary,
                        fontSize = sc.s(14f),
                        lineHeight = sc.s(20f),
                        textAlign = TextAlign.Start,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(plotScroll)
                    )
                }
            }
            Spacer(modifier = Modifier.height(sc.d(14f)))
            ActorCircles(sc, cast) { actor = it }
            Spacer(modifier = Modifier.height(sc.d(10f)))

            Row(horizontalArrangement = Arrangement.spacedBy(sc.d(8f))) {
                seasons.forEach { s ->
                    SortPill(
                        sc = sc,
                        label = "Season $s",
                        selected = season == s,
                        onClick = { season = s }
                    )
                }
            }
            Spacer(modifier = Modifier.height(sc.d(12f)))
            }
          }
          items(episodes, key = { it.first.toString() + it.second }) {
            (number, title, progress) ->
            Box(
                modifier = Modifier.padding(
                    start = sc.d(54f), end = sc.d(54f), bottom = sc.d(7f)
                )
            ) {
                EpisodeRow(
                    sc, season, number, title, progress,
                    imageUrl = seasonEpisodes
                        .firstOrNull { it.episode == number }?.imageUrl
                        .orEmpty()
                        .ifBlank { series.imageUrl }
                ) {
                    val idx = realEpisodes.indexOfFirst {
                        it.season == season && it.episode == number
                    }
                    if (idx >= 0) playIndex = idx
                }
            }
          }
          item { Spacer(modifier = Modifier.height(sc.d(24f))) }
        }
    }
}

@Composable
private fun DetailBadge(sc: Scale, text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(sc.d(7f)))
            .background(Color.White.copy(alpha = 0.10f))
            .border(
                width = sc.d(1f),
                color = Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(sc.d(7f))
            )
            .padding(horizontal = sc.d(10f), vertical = sc.d(4f))
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = sc.s(11f),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun EpisodeRow(
    sc: Scale,
    season: Int,
    number: Int,
    title: String,
    progress: Float,
    imageUrl: String = "",
    onClick: () -> Unit = {}
) {
    var focused by remember(season, number) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(sc.d(62f))
            .scale(if (focused) 1.02f else 1f)
            .clip(RoundedCornerShape(sc.d(10f)))
            .background(
                if (focused) {
                    Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta))
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.05f))
                    )
                }
            )
            .border(
                width = sc.d(1f),
                brush = Brush.horizontalGradient(
                    if (focused) listOf(NeonCyan, NeonMagenta)
                    else listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))
                ),
                shape = RoundedCornerShape(sc.d(10f))
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = sc.d(14f)),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(sc.d(88f))
                    .height(sc.d(50f))
                    .clip(RoundedCornerShape(sc.d(8f)))
                    .background(SurfaceCard)
            ) {
                if (imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(sc.d(4f))
                            .background(Color.White.copy(alpha = 0.3f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .height(sc.d(4f))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(NeonCyan, NeonMagenta)
                                    )
                                )
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(sc.d(14f)))
            Text(
                text = "S${season} E$number",
                color = if (focused) TextOnAccent else NeonCyan,
                fontSize = sc.s(11.5f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(sc.d(64f))
            )
            Text(
                text = title,
                color = if (focused) TextOnAccent else Color.White,
                fontSize = sc.s(13f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            if (progress > 0f) {
                Text(
                    text = "${(progress * 100).toInt()}% watched",
                    color = if (focused) TextOnAccent else TextSecondary,
                    fontSize = sc.s(11f)
                )
                Spacer(modifier = Modifier.width(sc.d(12f)))
            }
            Text(
                text = "▶",
                color = if (focused) TextOnAccent else NeonCyan,
                fontSize = sc.s(12f)
            )
        }
    }
}


// ---------------------------------------------------------------------
// Search: keyboard opens only when the search box is pressed.
// Results shown separately: Movies / Series / Live TV.
// My List: saved items grouped the same way. Demo data only.
// ---------------------------------------------------------------------

@Composable
private fun SearchScreen(onNavigate: (String) -> Unit) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        var query by remember { mutableStateOf("") }
        var editing by remember { mutableStateOf(false) }
        val focusRequester = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current

        val allFilms = currentFilms()
        val allSeries = currentSeries()
        val allChannels = currentChannels()
        var movieResults by remember { mutableStateOf<List<DemoFilm>>(emptyList()) }
        var seriesResults by remember { mutableStateOf<List<DemoFilm>>(emptyList()) }
        var liveResults by remember {
            mutableStateOf<List<DemoChannel>>(emptyList())
        }
        LaunchedEffect(query, allFilms, allSeries, allChannels) {
            kotlinx.coroutines.delay(250)
            val q = query.trim().lowercase()
            withContext(Dispatchers.Default) {
                movieResults = allFilms.filter {
                    q.isEmpty() || it.title.lowercase().contains(q)
                }.take(60)
                seriesResults = allSeries.filter {
                    q.isEmpty() || it.title.lowercase().contains(q)
                }.take(60)
                liveResults = allChannels.filter {
                    q.isEmpty() || it.name.lowercase().contains(q) ||
                        it.folder.lowercase().contains(q)
                }.take(60)
            }
        }
        val total = movieResults.size + seriesResults.size + liveResults.size
        var openMovie by remember { mutableStateOf<DemoFilm?>(null) }
        var openSeries by remember { mutableStateOf<DemoFilm?>(null) }
        var openChannel by remember { mutableStateOf<DemoChannel?>(null) }
        openMovie?.let { film ->
            MovieDetails(movie = film, onBack = { openMovie = null })
            return@BoxWithConstraints
        }
        openSeries?.let { show ->
            SeriesDetails(series = show, onBack = { openSeries = null })
            return@BoxWithConstraints
        }
        openChannel?.let { channel ->
            com.streambox.tv.player.LivePlayerScreen(
                channel = com.streambox.tv.LiveChannel(
                    id = channel.id,
                    name = channel.name,
                    streamUrl = channel.streamUrl,
                    categoryId = "",
                    groupTitle = channel.folder,
                    tvgId = "",
                    tvgLogo = channel.imageUrl,
                    tvgName = channel.name,
                    sourceId = "",
                    sourceType = com.streambox.tv.IPTVSourceType.XTREAM
                ),
                channels = liveResults.map { other ->
                    com.streambox.tv.LiveChannel(
                        id = other.id,
                        name = other.name,
                        streamUrl = other.streamUrl,
                        categoryId = "",
                        groupTitle = other.folder,
                        tvgId = "",
                        tvgLogo = other.imageUrl,
                        tvgName = other.name,
                        sourceId = "",
                        sourceType = com.streambox.tv.IPTVSourceType.XTREAM
                    )
                },
                onSelectChannel = { selected ->
                    openChannel = liveResults.firstOrNull {
                        it.id == selected.id
                    } ?: openChannel
                },
                onExit = { openChannel = null }
            )
            return@BoxWithConstraints
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f), bottom = sc.d(24f))
        ) {
            TopBar(sc, "Search") { onNavigate(it) }

            Spacer(modifier = Modifier.height(sc.d(18f)))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "SEARCH",
                    color = Color.White,
                    fontFamily = DisplayFont,
                    fontSize = sc.s(22f)
                )
                Spacer(modifier = Modifier.width(sc.d(12f)))
                Text(
                    text = if (query.isBlank()) "ALL ITEMS" else "RESULTS FOR \"${query.trim()}\"",
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "$total RESULTS",
                    color = NeonCyan,
                    fontSize = sc.s(11f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = sc.s(1.5f)
                )
            }

            Spacer(modifier = Modifier.height(sc.d(16f)))

            // Search box: keyboard opens ONLY when pressed.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(sc.d(10f))
            ) {
                var boxFocused by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .width(sc.d(520f))
                        .height(sc.d(46f))
                        .scale(if (boxFocused) 1.02f else 1f)
                        .clip(RoundedCornerShape(sc.d(12f)))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(
                            width = sc.d(if (boxFocused || editing) 2f else 1f),
                            brush = Brush.horizontalGradient(
                                if (boxFocused || editing) listOf(NeonCyan, NeonMagenta)
                                else listOf(
                                    Color.White.copy(alpha = 0.15f),
                                    Color.White.copy(alpha = 0.15f)
                                )
                            ),
                            shape = RoundedCornerShape(sc.d(12f))
                        )
                        .onFocusChanged { boxFocused = it.isFocused }
                        .clickable {
                            editing = true
                            focusRequester.requestFocus()
                            keyboard?.show()
                        }
                        .padding(horizontal = sc.d(16f)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search",
                            tint = NeonCyan,
                            modifier = Modifier.size(sc.d(18f))
                        )
                        Spacer(modifier = Modifier.width(sc.d(12f)))
                        Box(modifier = Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = "Press OK to search movies, series, live TV…",
                                    color = TextSecondary,
                                    fontSize = sc.s(13f)
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                readOnly = !editing,
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = sc.s(14f),
                                    fontWeight = FontWeight.SemiBold
                                ),
                                cursorBrush = SolidColor(NeonCyan),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onFocusChanged {
                                        if (!it.isFocused && editing) {
                                            editing = false
                                            keyboard?.hide()
                                        }
                                    }
                            )
                        }
                    }
                }
                if (query.isNotEmpty()) {
                    SortPill(sc, "Clear", selected = false) {
                        query = ""
                        editing = false
                        keyboard?.hide()
                    }
                }
            }

            Spacer(modifier = Modifier.height(sc.d(20f)))

            if (total == 0) {
                Text(
                    text = "لا توجد نتائج",
                    color = Color.White,
                    fontSize = sc.s(16f),
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(sc.d(6f)))
                Text(
                    text = "No matching movies, series or live TV channels found.",
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(sc.d(20f)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (movieResults.isNotEmpty()) {
                        item {
                            SearchSectionTitle(sc, "Movies", movieResults.size)
                            Spacer(modifier = Modifier.height(sc.d(10f)))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                                contentPadding = PaddingValues(
                                    top = sc.d(8f), bottom = sc.d(8f),
                                    start = sc.d(4f), end = sc.d(4f)
                                )
                            ) {
                                items(movieResults, key = { "m-" + it.title }) { film ->
                                    Box(modifier = Modifier.width(sc.d(132f))) {
                                        PosterCard(sc, film, big = true) { openMovie = film }
                                    }
                                }
                            }
                        }
                    }
                    if (seriesResults.isNotEmpty()) {
                        item {
                            SearchSectionTitle(sc, "Series", seriesResults.size)
                            Spacer(modifier = Modifier.height(sc.d(10f)))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                                contentPadding = PaddingValues(
                                    top = sc.d(8f), bottom = sc.d(8f),
                                    start = sc.d(4f), end = sc.d(4f)
                                )
                            ) {
                                items(seriesResults, key = { "s-" + it.title }) { series ->
                                    Box(modifier = Modifier.width(sc.d(132f))) {
                                        PosterCard(sc, series, big = true) { openSeries = series }
                                    }
                                }
                            }
                        }
                    }
                    if (liveResults.isNotEmpty()) {
                        item {
                            SearchSectionTitle(sc, "Live TV", liveResults.size)
                            Spacer(modifier = Modifier.height(sc.d(10f)))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                                contentPadding = PaddingValues(
                                    top = sc.d(8f), bottom = sc.d(8f),
                                    start = sc.d(4f), end = sc.d(4f)
                                )
                            ) {
                                items(liveResults, key = { "l-" + it.name }) { channel ->
                                    LiveResultCard(sc, channel) { openChannel = channel }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionTitle(sc: Scale, title: String, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            color = Color.White,
            fontSize = sc.s(15.5f),
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.width(sc.d(9f)))
        Text(
            text = count.toString(),
            color = NeonCyan,
            fontSize = sc.s(12f),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun LiveResultCard(sc: Scale, channel: DemoChannel, onClick: () -> Unit = {}) {
    var focused by remember(channel.name) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(sc.d(196f))
            .height(sc.d(96f))
            .scale(if (focused) 1.04f else 1f)
            .clip(RoundedCornerShape(sc.d(11f)))
            .background(SurfaceCard)
            .border(
                width = sc.d(if (focused) 2f else 1f),
                brush = Brush.horizontalGradient(
                    if (focused) listOf(NeonCyan, NeonMagenta)
                    else listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))
                ),
                shape = RoundedCornerShape(sc.d(11f))
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
    ) {
        AsyncImage(
            model = channel.imageUrl,
            contentDescription = channel.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(sc.d(8f))
                .clip(RoundedCornerShape(sc.d(6f)))
                .background(LiveRed)
                .padding(horizontal = sc.d(8f), vertical = sc.d(2.5f))
        ) {
            Text(
                text = "● LIVE",
                color = Color.White,
                fontSize = sc.s(9.5f),
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(sc.d(10f))
        ) {
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = sc.s(12f),
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = channel.program,
                color = TextSecondary,
                fontSize = sc.s(10.5f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MyListScreen(onNavigate: (String) -> Unit) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        var removed by remember { mutableStateOf<Set<String>>(emptySet()) }
        val allFilms = currentFilms()
        val allSeries = currentSeries()
        val allChannels = currentChannels()
        // My List shows ONLY what Walid added manually (favorites),
        // never watched/progress items.
        val myContext = LocalContext.current
        var favorites by remember {
            mutableStateOf(
                StreamBoxStore.activeProfile(myContext).favorites
            )
        }
        fun removeFavorite(id: String, title: String) {
            favorites.firstOrNull { it.id == id }?.let { entry ->
                StreamBoxStore.toggleFavorite(myContext, entry)
            }
            favorites = favorites.filter { it.id != id }
            removed = removed + title
        }
        val movieIds = favorites
            .filter { it.kind == com.streambox.tv.SavedEntryKind.MOVIE }
            .map { it.id }.toSet()
        val seriesIds = favorites
            .filter { it.kind == com.streambox.tv.SavedEntryKind.SERIES }
            .map { it.id }.toSet()
        val channelIds = favorites
            .filter { it.kind == com.streambox.tv.SavedEntryKind.CHANNEL }
            .map { it.id }.toSet()
        val movies = allFilms.filter {
            it.id in movieIds && it.title !in removed
        }.take(60)
        val series = allSeries.filter {
            it.id in seriesIds && it.title !in removed
        }.take(60)
        val channels = allChannels.filter {
            it.id in channelIds && it.name !in removed
        }
        val total = movies.size + series.size + channels.size
        var openMovie by remember { mutableStateOf<DemoFilm?>(null) }
        var openSeries by remember { mutableStateOf<DemoFilm?>(null) }
        var openChannel by remember { mutableStateOf<DemoChannel?>(null) }
        openMovie?.let { film ->
            MovieDetails(movie = film, onBack = { openMovie = null })
            return@BoxWithConstraints
        }
        openSeries?.let { show ->
            SeriesDetails(series = show, onBack = { openSeries = null })
            return@BoxWithConstraints
        }
        openChannel?.let { channel ->
            com.streambox.tv.player.LivePlayerScreen(
                channel = com.streambox.tv.LiveChannel(
                    id = channel.id,
                    name = channel.name,
                    streamUrl = channel.streamUrl,
                    categoryId = "",
                    groupTitle = channel.folder,
                    tvgId = "",
                    tvgLogo = channel.imageUrl,
                    tvgName = channel.name,
                    sourceId = "",
                    sourceType = com.streambox.tv.IPTVSourceType.XTREAM
                ),
                channels = channels.map { other ->
                    com.streambox.tv.LiveChannel(
                        id = other.id,
                        name = other.name,
                        streamUrl = other.streamUrl,
                        categoryId = "",
                        groupTitle = other.folder,
                        tvgId = "",
                        tvgLogo = other.imageUrl,
                        tvgName = other.name,
                        sourceId = "",
                        sourceType = com.streambox.tv.IPTVSourceType.XTREAM
                    )
                },
                onSelectChannel = { selected ->
                    openChannel = channels.firstOrNull { it.id == selected.id }
                        ?: openChannel
                },
                onExit = { openChannel = null }
            )
            return@BoxWithConstraints
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f), bottom = sc.d(24f))
        ) {
            TopBar(sc, "My List") { onNavigate(it) }

            Spacer(modifier = Modifier.height(sc.d(18f)))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tr("MY LIST", "قائمتي", "MA LISTE"),
                    color = Color.White,
                    fontFamily = DisplayFont,
                    fontSize = sc.s(22f)
                )
                Spacer(modifier = Modifier.width(sc.d(12f)))
                Text(
                    text = "Your saved movies, series and channels",
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "$total SAVED",
                    color = NeonCyan,
                    fontSize = sc.s(11f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = sc.s(1.5f)
                )
            }

            Spacer(modifier = Modifier.height(sc.d(20f)))

            if (total == 0) {
                Text(
                    text = "Your list is empty",
                    color = Color.White,
                    fontSize = sc.s(16f),
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(sc.d(6f)))
                Text(
                    text = "Add movies, series and channels with + MY LIST.",
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(sc.d(20f)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (movies.isNotEmpty()) {
                        item {
                            SearchSectionTitle(sc, "Movies", movies.size)
                            Spacer(modifier = Modifier.height(sc.d(10f)))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                                contentPadding = PaddingValues(
                                    top = sc.d(8f), bottom = sc.d(8f),
                                    start = sc.d(4f), end = sc.d(4f)
                                )
                            ) {
                                items(movies, key = { "m-" + it.title }) { film ->
                                    Column(modifier = Modifier.width(sc.d(128f))) {
                                        PosterCard(sc, film, big = true) { openMovie = film }
                                        Spacer(modifier = Modifier.height(sc.d(7f)))
                                        RemovePill(sc) { removeFavorite(film.id, film.title) }
                                    }
                                }
                            }
                        }
                    }
                    if (series.isNotEmpty()) {
                        item {
                            SearchSectionTitle(sc, "Series", series.size)
                            Spacer(modifier = Modifier.height(sc.d(10f)))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                                contentPadding = PaddingValues(
                                    top = sc.d(8f), bottom = sc.d(8f),
                                    start = sc.d(4f), end = sc.d(4f)
                                )
                            ) {
                                items(series, key = { "s-" + it.title }) { item ->
                                    Column(modifier = Modifier.width(sc.d(128f))) {
                                        PosterCard(sc, item, big = true) { openSeries = item }
                                        Spacer(modifier = Modifier.height(sc.d(7f)))
                                        RemovePill(sc) { removeFavorite(item.id, item.title) }
                                    }
                                }
                            }
                        }
                    }
                    if (channels.isNotEmpty()) {
                        item {
                            SearchSectionTitle(sc, "Live TV", channels.size)
                            Spacer(modifier = Modifier.height(sc.d(10f)))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                                contentPadding = PaddingValues(
                                    top = sc.d(8f), bottom = sc.d(8f),
                                    start = sc.d(4f), end = sc.d(4f)
                                )
                            ) {
                                items(channels, key = { "l-" + it.name }) { channel ->
                                    Column {
                                        LiveResultCard(sc, channel) { openChannel = channel }
                                        Spacer(modifier = Modifier.height(sc.d(7f)))
                                        RemovePill(sc) { removeFavorite(channel.id, channel.name) }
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

@Composable
private fun RemovePill(sc: Scale, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .scale(if (focused) 1.06f else 1f)
            .clip(RoundedCornerShape(50))
            .background(
                if (focused) {
                    Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta))
                } else {
                    Brush.horizontalGradient(
                        listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.05f))
                    )
                }
            )
            .border(
                width = sc.d(1f),
                brush = Brush.horizontalGradient(
                    if (focused) listOf(NeonCyan, NeonMagenta)
                    else listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))
                ),
                shape = RoundedCornerShape(50)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = sc.d(13f), vertical = sc.d(5f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "✕ Remove",
            color = if (focused) TextOnAccent else TextSecondary,
            fontSize = sc.s(10.5f),
            fontWeight = FontWeight.Bold
        )
    }
}


// ---------------------------------------------------------------------
// Settings: vertical sections menu + options pane.
// Includes API keys (OpenSubtitles / TMDB) and GitHub app update.
// Profile: profile picker. Demo state only for visual testing.
// ---------------------------------------------------------------------

private val settingsSections = listOf(
    "Connections",
    "Language",
    "Appearance",
    "Playback",
    "Subtitles",
    "API Keys",
    "Parental",
    "Screensaver",
    "App Update",
    "About"
)

@Composable
private fun SettingsScreen(onNavigate: (String) -> Unit) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        var section by remember { mutableStateOf("Connections") }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f), bottom = sc.d(24f))
        ) {
            TopBar(sc, "Settings") { onNavigate(it) }

            Spacer(modifier = Modifier.height(sc.d(18f)))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tr("SETTINGS", "الضبط", "RÉGLAGES"),
                    color = Color.White,
                    fontFamily = DisplayFont,
                    fontSize = sc.s(22f)
                )
                Spacer(modifier = Modifier.width(sc.d(12f)))
                Text(
                    text = section,
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
            }

            Spacer(modifier = Modifier.height(sc.d(16f)))

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(sc.d(20f))
            ) {
                Column(modifier = Modifier.width(sc.d(206f))) {
                    Text(
                        text = "SECTIONS",
                        color = NeonCyan,
                        fontSize = sc.s(11f),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = sc.s(2f)
                    )
                    Spacer(modifier = Modifier.height(sc.d(9f)))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(sc.d(7f)),
                        contentPadding = PaddingValues(top = sc.d(5f), bottom = sc.d(8f)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(settingsSections, key = { it }) { name ->
                            FolderRow(
                                sc = sc,
                                name = when (name) {
                                    "Connections" -> tr(
                                        "Connections", "الاتصالات", "Connexions"
                                    )
                                    "Language" -> tr(
                                        "Language", "اللغة", "Langue"
                                    )
                                    "Appearance" -> tr(
                                        "Appearance", "المظهر", "Apparence"
                                    )
                                    "Playback" -> tr(
                                        "Playback", "التشغيل", "Lecture"
                                    )
                                    "Subtitles" -> tr(
                                        "Subtitles", "الترجمة", "Sous-titres"
                                    )
                                    "Parental" -> tr(
                                        "Parental", "الرقابة", "Contrôle parental"
                                    )
                                    "App Update" -> tr(
                                        "App Update", "تحديث التطبيق",
                                        "Mise à jour"
                                    )
                                    "About" -> tr(
                                        "About", "حول", "À propos"
                                    )
                                    else -> name
                                },
                                count = -1,
                                selected = section == name,
                                autoFocus = name == "Connections",
                                onClick = { section = name }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = sc.d(16f))
                ) {
                    when (section) {
                        "Connections" -> ConnectionsPane(sc)
                        "Language" -> LanguagePane(sc)
                        "Appearance" -> AppearancePane(sc)
                        "Playback" -> PlaybackPane(sc)
                        "Subtitles" -> SubtitlesPane(sc)
                        "API Keys" -> ApiKeysPane(sc)
                        "Parental" -> ParentalPane(sc)
                        "Screensaver" -> ScreensaverPane(sc)
                        "App Update" -> AppUpdatePane(sc)
                        else -> AboutPane(sc)
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneTitle(sc: Scale, title: String, subtitle: String) {
    Text(
        text = title,
        color = Color.White,
        fontSize = sc.s(16f),
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(sc.d(4f)))
    Text(
        text = subtitle,
        color = TextSecondary,
        fontSize = sc.s(12f)
    )
    Spacer(modifier = Modifier.height(sc.d(16f)))
}

@Composable
private fun SettingToggleRow(
    sc: Scale,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    var focused by remember(title) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(sc.d(52f))
            .scale(if (focused) 1.015f else 1f)
            .clip(RoundedCornerShape(sc.d(11f)))
            .background(Color.White.copy(alpha = 0.05f))
            .border(
                width = sc.d(if (focused) 2f else 1f),
                brush = Brush.horizontalGradient(
                    if (focused) listOf(NeonCyan, NeonMagenta)
                    else listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.12f))
                ),
                shape = RoundedCornerShape(sc.d(11f))
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onToggle)
            .padding(horizontal = sc.d(16f)),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = sc.s(13.5f),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = sc.s(11f),
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .width(sc.d(46f))
                    .height(sc.d(24f))
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (checked) {
                            Brush.horizontalGradient(listOf(NeonCyan, NeonBlue))
                        } else {
                            Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.14f),
                                    Color.White.copy(alpha = 0.14f)
                                )
                            )
                        }
                    )
                    .padding(sc.d(3f)),
                contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .size(sc.d(18f))
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                )
            }
        }
    }
}

@Composable
private fun SettingOptionRow(
    sc: Scale,
    title: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Column {
        Text(
            text = title,
            color = Color.White,
            fontSize = sc.s(13.5f),
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(sc.d(8f)))
        Row(horizontalArrangement = Arrangement.spacedBy(sc.d(8f))) {
            options.forEach { option ->
                SortPill(
                    sc = sc,
                    label = option,
                    selected = selected == option,
                    onClick = { onSelect(option) }
                )
            }
        }
    }
}

@Composable
private fun QrPairingDialog(
    sc: Scale,
    onDismiss: () -> Unit,
    onReceived: (QrSubscription) -> Unit
) {
    var url by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val server = QrPairingServer { sub ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                onReceived(sub)
            }
        }
        url = server.start()
        failed = url == null
        onDispose { server.stop() }
    }
    BackHandler { onDismiss() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(sc.d(18f)))
                .background(SurfaceCard)
                .border(
                    sc.d(1.5f),
                    Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta)),
                    RoundedCornerShape(sc.d(18f))
                )
                .padding(sc.d(28f))
        ) {
            Text(
                text = tr(
                    "Add via phone",
                    "الإضافة عبر الجوال",
                    "Ajouter via le téléphone"
                ),
                color = Color.White,
                fontFamily = DisplayFont,
                fontSize = sc.s(18f)
            )
            Spacer(modifier = Modifier.height(sc.d(16f)))
            val pairingUrl = url
            if (pairingUrl != null) {
                val bitmap = remember(pairingUrl) { qrBitmap(pairingUrl) }
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "QR code",
                    modifier = Modifier
                        .size(sc.d(220f))
                        .clip(RoundedCornerShape(sc.d(12f)))
                )
                Spacer(modifier = Modifier.height(sc.d(14f)))
                Text(
                    text = tr(
                        "Scan with your phone camera, fill the form, " +
                            "and send. Phone and TV must be on the " +
                            "same Wi-Fi.",
                        "امسح بكاميرا الجوال، عبّي النموذج وابعته. " +
                            "لازم الجوال والتلفزيون على نفس الواي فاي.",
                        "Scannez avec le téléphone, remplissez et " +
                            "envoyez. Même Wi-Fi requis."
                    ),
                    color = TextSecondary,
                    fontSize = sc.s(12f)
                )
                Spacer(modifier = Modifier.height(sc.d(6f)))
                Text(
                    text = pairingUrl,
                    color = NeonCyan,
                    fontSize = sc.s(11.5f),
                    fontWeight = FontWeight.Bold
                )
            } else if (failed) {
                Text(
                    text = tr(
                        "Could not start pairing. Check TV Wi-Fi.",
                        "تعذّر بدء الاقتران. تأكد من واي فاي التلفزيون.",
                        "Impossible de démarrer. Vérifiez le Wi-Fi."
                    ),
                    color = LiveRed,
                    fontSize = sc.s(12.5f)
                )
            }
            Spacer(modifier = Modifier.height(sc.d(18f)))
            HeroButton(
                sc,
                tr("CANCEL", "إلغاء", "ANNULER"),
                primary = false,
                autoFocus = true
            ) { onDismiss() }
        }
    }
    }
}


@Composable
private fun FirstRunSetupScreen() {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(30f))
        ) {
            Text(
                text = "KING BOX",
                color = Color.White,
                fontFamily = DisplayFont,
                fontSize = sc.s(30f)
            )
            Spacer(modifier = Modifier.height(sc.d(10f)))
            Text(
                text = tr(
                    "Welcome! Add your subscription to get started.",
                    "أهلاً بك! أضف اشتراكك للبدء.",
                    "Bienvenue ! Ajoutez votre abonnement."
                ),
                color = TextSecondary,
                fontSize = sc.s(16f)
            )
            Spacer(modifier = Modifier.height(sc.d(20f)))
            ConnectionsPane(sc)
        }
    }
}

@Composable
private fun ConnectionsPane(sc: Scale) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sources by remember { mutableStateOf(StreamBoxStore.sources(context)) }
    var activeId by remember { mutableStateOf(StreamBoxStore.activeSourceId(context)) }
    var formType by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun refresh() {
        sources = StreamBoxStore.sources(context)
        activeId = StreamBoxStore.activeSourceId(context)
    }

    Column {
        PaneTitle(sc, "Connections", "Manage your IPTV subscriptions")
        if (CatalogueState.loading) {
            Text(
                text = CatalogueState.progress.ifBlank { "Loading your catalogue…" },
                color = NeonCyan,
                fontSize = sc.s(12.5f),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(sc.d(10f)))
        }
        CatalogueState.error?.let { error ->
            Text(
                text = error,
                color = LiveRed,
                fontSize = sc.s(12f),
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(sc.d(10f)))
        }
        if (sources.isEmpty()) {
            Text(
                text = "No subscription yet. Add your Xtream or M3U below.",
                color = TextSecondary,
                fontSize = sc.s(12.5f)
            )
            Spacer(modifier = Modifier.height(sc.d(12f)))
        } else {
            sources.forEach { source ->
                val isActive = source.id == activeId
                SettingToggleRow(
                    sc,
                    source.name,
                    (if (source.type == IPTVSourceType.XTREAM) "Xtream Codes" else "M3U") +
                        if (isActive) " • Active" else "",
                    isActive
                ) {
                    StreamBoxStore.setActiveSourceId(context, source.id)
                    refresh()
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            CatalogueLoader.loadActive(context, force = true)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(sc.d(6f)))
                Row(horizontalArrangement = Arrangement.spacedBy(sc.d(8f))) {
                    SortPill(sc, "Reload", selected = false) {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                CatalogueLoader.loadActive(context, force = true)
                            }
                        }
                    }
                    SortPill(sc, "Delete", selected = false) {
                        StreamBoxStore.deleteSource(context, source.id)
                        refresh()
                    }
                }
                Spacer(modifier = Modifier.height(sc.d(12f)))
            }
        }
        var showQr by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(sc.d(10f))) {
            HeroButton(sc, "+ ADD XTREAM", primary = true) { formType = "xtream" }
            HeroButton(sc, "+ ADD M3U", primary = false) { formType = "m3u" }
            HeroButton(
                sc,
                tr("+ ADD VIA QR", "+ إضافة عبر QR", "+ AJOUTER VIA QR"),
                primary = false
            ) { showQr = true }
        }
        if (showQr) {
            QrPairingDialog(
                sc = sc,
                onDismiss = { showQr = false },
                onReceived = { sub ->
                    showQr = false
                    busy = true
                    status = "Received from phone. Testing connection…"
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                if (sub.type == "m3u") {
                                    val url = sub.playlistUrl.trim().let {
                                        if (it.startsWith("http://", true) ||
                                            it.startsWith("https://", true)
                                        ) it else "http://$it"
                                    }
                                    testM3u(url)
                                    val source = IPTVSource(
                                        id = UUID.randomUUID().toString(),
                                        name = sub.name,
                                        type = IPTVSourceType.M3U,
                                        playlistUrl = url
                                    )
                                    StreamBoxStore.saveSource(
                                        context, source, ""
                                    )
                                    StreamBoxStore.setActiveSourceId(
                                        context, source.id
                                    )
                                } else {
                                    val account = testXtream(
                                        sub.serverUrl, sub.username,
                                        sub.password
                                    )
                                    val source = IPTVSource(
                                        id = UUID.randomUUID().toString(),
                                        name = sub.name,
                                        type = IPTVSourceType.XTREAM,
                                        serverUrl = sub.serverUrl.trim(),
                                        username = sub.username.trim(),
                                        accountInfo = account
                                    )
                                    StreamBoxStore.saveSource(
                                        context, source, sub.password
                                    )
                                    StreamBoxStore.setActiveSourceId(
                                        context, source.id
                                    )
                                }
                            }
                        }.onSuccess {
                            refresh()
                            status = "Connected. Loading catalogue…"
                            withContext(Dispatchers.IO) {
                                CatalogueLoader.loadActive(
                                    context, force = true
                                )
                            }
                            status = if (CatalogueState.catalogue != null) {
                                "Subscription loaded: " +
                                    "${CatalogueState.catalogue?.channels?.size ?: 0} channels, " +
                                    "${CatalogueState.catalogue?.movies?.size ?: 0} movies, " +
                                    "${CatalogueState.catalogue?.series?.size ?: 0} series"
                            } else {
                                CatalogueState.error
                                    ?: "Could not load catalogue"
                            }
                        }.onFailure { error ->
                            status = "Connection failed: " +
                                (error.message ?: "check details")
                        }
                        busy = false
                    }
                }
            )
        }
        if (status.isNotBlank()) {
            Spacer(modifier = Modifier.height(sc.d(12f)))
            Text(
                text = status,
                color = NeonCyan,
                fontSize = sc.s(12f),
                fontWeight = FontWeight.SemiBold
            )
        }
        when (formType) {
            "xtream" -> XtreamForm(sc, busy) { name, server, username, password ->
                busy = true
                status = "Testing connection…"
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            testXtream(server, username, password)
                        }
                    }.onSuccess { account ->
                        val source = IPTVSource(
                            id = UUID.randomUUID().toString(),
                            name = name.ifBlank { "My Subscription" },
                            type = IPTVSourceType.XTREAM,
                            serverUrl = server.trim(),
                            username = username.trim(),
                            accountInfo = account
                        )
                        StreamBoxStore.saveSource(context, source, password)
                        StreamBoxStore.setActiveSourceId(context, source.id)
                        refresh()
                        formType = null
                        status = "Connected. Loading catalogue…"
                        withContext(Dispatchers.IO) {
                            CatalogueLoader.loadActive(context, force = true)
                        }
                        status = if (CatalogueState.catalogue != null) {
                            "Subscription loaded: " +
                                "${CatalogueState.catalogue?.channels?.size ?: 0} channels, " +
                                "${CatalogueState.catalogue?.movies?.size ?: 0} movies, " +
                                "${CatalogueState.catalogue?.series?.size ?: 0} series"
                        } else {
                            CatalogueState.error ?: "Could not load catalogue"
                        }
                    }.onFailure { error ->
                        status = "Connection failed: ${error.message ?: "check details"}"
                    }
                    busy = false
                }
            }
            "m3u" -> M3uForm(sc, busy) { name, url ->
                busy = true
                status = "Testing playlist…"
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            testM3u(
                                url.trim().let {
                                    if (it.startsWith("http://", true) ||
                                        it.startsWith("https://", true)
                                    ) it else "http://$it"
                                }
                            )
                        }
                    }.onSuccess {
                        val source = IPTVSource(
                            id = UUID.randomUUID().toString(),
                            name = name.ifBlank { "My Playlist" },
                            type = IPTVSourceType.M3U,
                            playlistUrl = url.trim()
                        )
                        StreamBoxStore.saveSource(context, source)
                        StreamBoxStore.setActiveSourceId(context, source.id)
                        refresh()
                        formType = null
                        status = "Playlist OK. Loading catalogue…"
                        withContext(Dispatchers.IO) {
                            CatalogueLoader.loadActive(context, force = true)
                        }
                        status = if (CatalogueState.catalogue != null) {
                            "Playlist loaded: " +
                                "${CatalogueState.catalogue?.channels?.size ?: 0} channels"
                        } else {
                            CatalogueState.error ?: "Could not load catalogue"
                        }
                    }.onFailure { error ->
                        status = "Playlist failed: ${error.message ?: "check URL"}"
                    }
                    busy = false
                }
            }
        }
    }
}

@Composable
private fun FormField(
    sc: Scale,
    label: String,
    value: String,
    placeholder: String,
    onValue: (String) -> Unit
) {
    var editing by remember(label) { mutableStateOf(false) }
    var boxFocused by remember(label) { mutableStateOf(false) }
    val focusRequester = remember(label) { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Column {
        Text(
            text = label,
            color = Color.White,
            fontSize = sc.s(12f),
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(sc.d(5f)))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(sc.d(42f))
                .scale(if (boxFocused) 1.01f else 1f)
                .clip(RoundedCornerShape(sc.d(11f)))
                .background(Color.White.copy(alpha = 0.06f))
                .border(
                    width = sc.d(if (boxFocused || editing) 2f else 1f),
                    brush = Brush.horizontalGradient(
                        if (boxFocused || editing) listOf(NeonCyan, NeonMagenta)
                        else listOf(
                            Color.White.copy(alpha = 0.15f),
                            Color.White.copy(alpha = 0.15f)
                        )
                    ),
                    shape = RoundedCornerShape(sc.d(11f))
                )
                .onFocusChanged { boxFocused = it.isFocused }
                .clickable {
                    editing = true
                    focusRequester.requestFocus()
                    keyboard?.show()
                }
                .padding(horizontal = sc.d(14f)),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValue,
                singleLine = true,
                readOnly = !editing,
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = sc.s(13f),
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(NeonCyan),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged {
                        if (!it.isFocused && editing) {
                            editing = false
                            keyboard?.hide()
                        }
                    }
            )
        }
    }
}

@Composable
private fun XtreamForm(
    sc: Scale,
    busy: Boolean,
    onSubmit: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("My Subscription") }
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Spacer(modifier = Modifier.height(sc.d(16f)))
    Column(verticalArrangement = Arrangement.spacedBy(sc.d(11f))) {
        FormField(sc, "Name", name, "My Subscription") { name = it }
        FormField(sc, "Server URL", server, "http://server:port") { server = it }
        FormField(sc, "Username", username, "Username") { username = it }
        FormField(sc, "Password", password, "Password") { password = it }
        HeroButton(
            sc,
            if (busy) "CONNECTING…" else "TEST & SAVE",
            primary = true
        ) {
            if (!busy && server.isNotBlank() && username.isNotBlank()) {
                onSubmit(name, server, username, password)
            }
        }
    }
}

@Composable
private fun M3uForm(
    sc: Scale,
    busy: Boolean,
    onSubmit: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("My Playlist") }
    var url by remember { mutableStateOf("") }
    Spacer(modifier = Modifier.height(sc.d(16f)))
    Column(verticalArrangement = Arrangement.spacedBy(sc.d(11f))) {
        FormField(sc, "Name", name, "My Playlist") { name = it }
        FormField(sc, "Playlist URL", url, "http://…/playlist.m3u") { url = it }
        HeroButton(
            sc,
            if (busy) "LOADING…" else "TEST & SAVE",
            primary = true
        ) {
            if (!busy && url.isNotBlank()) onSubmit(name, url)
        }
    }
}

@Composable
private fun LanguagePane(sc: Scale) {
    val context = LocalContext.current
    var language by remember {
        mutableStateOf(StreamBoxStore.settings(context).language)
    }
    Column {
        PaneTitle(
            sc,
            tr("Language", "اللغة", "Langue"),
            tr("Interface language", "لغة الواجهة", "Langue de l'interface")
        )
        SettingOptionRow(
            sc, tr("Language", "اللغة", "Langue"),
            listOf("English", "العربية", "Français"),
            language
        ) {
            language = it
            AppLang.current = it
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(language = it)
            )
        }
    }
}

@Composable
private fun AppearancePane(sc: Scale) {
    val context = LocalContext.current
    val initial = remember { StreamBoxStore.settings(context) }
    var cardSize by remember { mutableStateOf(initial.cardSize) }
    var cardShape by remember { mutableStateOf(initial.cardShape) }
    Column(verticalArrangement = Arrangement.spacedBy(sc.d(18f))) {
        PaneTitle(
            sc,
            tr("Appearance", "المظهر", "Apparence"),
            tr("Cards and interface", "البطاقات والواجهة", "Cartes et interface")
        )
        SettingOptionRow(
            sc, tr("Card size", "حجم البطاقات", "Taille des cartes"),
            listOf("Compact", "Normal", "Large"),
            cardSize
        ) {
            cardSize = it
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(cardSize = it)
            )
        }
        SettingOptionRow(
            sc, tr("Card shape", "شكل البطاقات", "Forme des cartes"),
            listOf("Poster", "Square", "Wide"),
            cardShape
        ) {
            cardShape = it
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(cardShape = it)
            )
        }
    }
}

@Composable
private fun PlaybackPane(sc: Scale) {
    val context = LocalContext.current
    val initial = remember { StreamBoxStore.settings(context) }
    var autoNext by remember { mutableStateOf(initial.autoPlayNext) }
    var resume by remember { mutableStateOf(initial.resumePlayback) }
    var hardware by remember { mutableStateOf(initial.hardwareDecoding) }
    Column(verticalArrangement = Arrangement.spacedBy(sc.d(10f))) {
        PaneTitle(sc, "Playback", "Player behaviour")
        SettingToggleRow(sc, "Auto-play next episode", "Play the next episode automatically", autoNext) {
            autoNext = !autoNext
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(autoPlayNext = autoNext)
            )
        }
        SettingToggleRow(sc, "Resume playback", "Continue from where you stopped", resume) {
            resume = !resume
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(resumePlayback = resume)
            )
        }
        SettingToggleRow(sc, "Hardware decoding", "Use the device decoder when possible", hardware) {
            hardware = !hardware
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(hardwareDecoding = hardware)
            )
        }
    }
}

@Composable
private fun SubtitlesPane(sc: Scale) {
    val context = LocalContext.current
    val initial = remember { StreamBoxStore.settings(context) }
    var enabled by remember { mutableStateOf(initial.subtitlesEnabled) }
    var language by remember {
        mutableStateOf(
            when (initial.subtitleLanguage) {
                "Arabic" -> "العربية"
                "French" -> "Français"
                else -> "English"
            }
        )
    }
    var size by remember { mutableStateOf(initial.subtitleFontSize) }
    Column(verticalArrangement = Arrangement.spacedBy(sc.d(14f))) {
        PaneTitle(sc, "Subtitles", "Online subtitles and appearance")
        SettingToggleRow(sc, "Subtitles", "Show subtitles when available", enabled) {
            enabled = !enabled
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(subtitlesEnabled = enabled)
            )
        }
        SettingOptionRow(
            sc, "Preferred language",
            listOf("العربية", "English", "Français"),
            language
        ) {
            language = it
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(
                    subtitleLanguage = when (it) {
                        "العربية" -> "Arabic"
                        "Français" -> "French"
                        else -> "English"
                    }
                )
            )
        }
        SettingOptionRow(
            sc, "Text size",
            listOf("Small", "Medium", "Large", "Extra Large"),
            size
        ) {
            size = it
            StreamBoxStore.saveSettings(
                context,
                StreamBoxStore.settings(context).copy(subtitleFontSize = it)
            )
        }
    }
}

@Composable
private fun ApiKeyField(
    sc: Scale,
    title: String,
    subtitle: String,
    placeholder: String
) {
    val context = LocalContext.current
    var value by remember(title) {
        val settings = StreamBoxStore.settings(context)
        mutableStateOf(
            if (title.contains("TMDB")) settings.tmdbApiKey
            else settings.openSubtitlesApiKey
        )
    }
    var editing by remember(title) { mutableStateOf(false) }
    var saved by remember(title) { mutableStateOf(value.isNotBlank()) }
    val focusRequester = remember(title) { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                color = Color.White,
                fontSize = sc.s(13.5f),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(sc.d(10f)))
            Text(
                text = if (saved) "Saved ••••${value.takeLast(4)}" else "Not set",
                color = if (saved) NeonCyan else TextSecondary,
                fontSize = sc.s(11f),
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(sc.d(3f)))
        Text(
            text = subtitle,
            color = TextSecondary,
            fontSize = sc.s(11f)
        )
        Spacer(modifier = Modifier.height(sc.d(9f)))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(sc.d(10f))
        ) {
            var boxFocused by remember(title) { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(sc.d(44f))
                    .scale(if (boxFocused) 1.015f else 1f)
                    .clip(RoundedCornerShape(sc.d(11f)))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(
                        width = sc.d(if (boxFocused || editing) 2f else 1f),
                        brush = Brush.horizontalGradient(
                            if (boxFocused || editing) listOf(NeonCyan, NeonMagenta)
                            else listOf(
                                Color.White.copy(alpha = 0.15f),
                                Color.White.copy(alpha = 0.15f)
                            )
                        ),
                        shape = RoundedCornerShape(sc.d(11f))
                    )
                    .onFocusChanged { boxFocused = it.isFocused }
                    .clickable {
                        editing = true
                        focusRequester.requestFocus()
                        keyboard?.show()
                    }
                    .padding(horizontal = sc.d(14f)),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = TextSecondary,
                        fontSize = sc.s(12.5f)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        saved = false
                    },
                    singleLine = true,
                    readOnly = !editing,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = sc.s(13f),
                        fontWeight = FontWeight.SemiBold
                    ),
                    cursorBrush = SolidColor(NeonCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged {
                            if (!it.isFocused && editing) {
                                editing = false
                                keyboard?.hide()
                            }
                        }
                )
            }
            SortPill(sc, "Save", selected = saved) {
                if (value.isNotBlank()) {
                    val settings = StreamBoxStore.settings(context)
                    StreamBoxStore.saveSettings(
                        context,
                        if (title.contains("TMDB")) {
                            settings.copy(tmdbApiKey = value.trim())
                        } else {
                            settings.copy(openSubtitlesApiKey = value.trim())
                        }
                    )
                    saved = true
                    editing = false
                    keyboard?.hide()
                }
            }
            if (saved) {
                SortPill(sc, "Test", selected = false) { }
            }
        }
    }
}

@Composable
private fun ApiKeysPane(sc: Scale) {
    Column(verticalArrangement = Arrangement.spacedBy(sc.d(22f))) {
        PaneTitle(sc, "API Keys", "Keys for online subtitles and movie info")
        ApiKeyField(
            sc,
            title = "OpenSubtitles API Key",
            subtitle = "Used to search and download subtitles (Arabic first)",
            placeholder = "Press OK to enter your OpenSubtitles key…"
        )
        ApiKeyField(
            sc,
            title = "TMDB API Key",
            subtitle = "Used to match movies and series for better subtitle results",
            placeholder = "Press OK to enter your TMDB key…"
        )
    }
}

@Composable
private fun ParentalPane(sc: Scale) {
    val context = LocalContext.current
    var hasPin by remember { mutableStateOf(PinLock.hasPin(context)) }
    var mode by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(sc.d(14f))) {
        PaneTitle(
            sc,
            tr("Parental", "الرقابة", "Contrôle parental"),
            tr(
                "Long-press a folder in Live, Movies or Series to lock it",
                "اضغط طويلاً على مجلد بالمباشر أو الأفلام أو المسلسلات لقفلِه",
                "Appui long sur un dossier pour le verrouiller"
            )
        )
        Text(
            text = if (hasPin) {
                tr(
                    "PIN is set. Locked folders ask for it once per session.",
                    "الرقم السري معيّن. المجلدات المقفلة تطلبه مرة بكل جلسة.",
                    "PIN défini."
                )
            } else {
                tr(
                    "No PIN set yet.",
                    "ما في رقم سري معيّن بعد.",
                    "Aucun PIN défini."
                )
            },
            color = TextSecondary,
            fontSize = sc.s(12.5f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(sc.d(10f))) {
            HeroButton(
                sc,
                if (hasPin) {
                    tr("CHANGE PIN", "تغيير الرقم السري", "CHANGER LE PIN")
                } else {
                    tr("SET PIN", "تعيين الرقم السري", "DÉFINIR LE PIN")
                },
                primary = true
            ) { mode = "set" }
            if (hasPin) {
                HeroButton(
                    sc,
                    tr("REMOVE PIN", "إزالة الرقم السري", "RETIRER LE PIN"),
                    primary = false
                ) { mode = "remove" }
            }
        }
        if (status.isNotBlank()) {
            Text(
                text = status,
                color = NeonCyan,
                fontSize = sc.s(12f),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    when (mode) {
        "set" -> PinPadDialog(
            sc = sc,
            title = tr(
                "Set a 4-digit PIN",
                "عيّن رقماً سرياً من 4 أرقام",
                "Définir un PIN à 4 chiffres"
            ),
            onDismiss = { mode = null },
            onPin = { pin ->
                PinLock.setPin(context, pin)
                hasPin = true
                mode = null
                status = tr("PIN saved.", "تم حفظ الرقم السري.", "PIN enregistré.")
            }
        )
        "remove" -> PinPadDialog(
            sc = sc,
            title = tr(
                "Enter current PIN",
                "أدخل الرقم السري الحالي",
                "PIN actuel"
            ),
            onDismiss = { mode = null },
            onPin = { pin ->
                if (PinLock.verify(context, pin)) {
                    PinLock.clearPin(context)
                    PinSession.unlocked.clear()
                    hasPin = false
                    mode = null
                    PinGate.refreshTick++
                    status = tr(
                        "PIN and folder locks removed.",
                        "تمت إزالة الرقم السري وأقفال المجلدات.",
                        "PIN retiré."
                    )
                }
            }
        )
    }
}

@Composable
private fun AppUpdatePane(sc: Scale) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember {
        mutableStateOf(
            tr(
                "Last checked: never",
                "آخر فحص: أبداً",
                "Dernière vérification : jamais"
            )
        )
    }
    var checking by remember { mutableStateOf(false) }
    var release by remember {
        mutableStateOf<UpdateChecker.Release?>(null)
    }
    var downloading by remember { mutableStateOf(false) }
    Column {
        PaneTitle(
            sc,
            tr("App Update", "تحديث التطبيق", "Mise à jour"),
            tr(
                "Updates are published on GitHub Releases",
                "التحديثات تنشر على GitHub Releases",
                "Mises à jour publiées sur GitHub Releases"
            )
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr(
                        "Current version", "الإصدار الحالي", "Version actuelle"
                    ),
                    color = Color.White,
                    fontSize = sc.s(13.5f),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = BuildConfig.VERSION_NAME,
                    color = TextSecondary,
                    fontSize = sc.s(11.5f)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "GitHub repository",
                    color = Color.White,
                    fontSize = sc.s(13.5f),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "wledm11-ai / stream-box",
                    color = TextSecondary,
                    fontSize = sc.s(11.5f)
                )
            }
        }
        Spacer(modifier = Modifier.height(sc.d(18f)))
        if (release == null) {
            HeroButton(
                sc,
                if (checking) {
                    tr("CHECKING…", "جارٍ الفحص…", "VÉRIFICATION…")
                } else {
                    tr(
                        "CHECK FOR UPDATES",
                        "فحص التحديثات",
                        "VÉRIFIER LES MISES À JOUR"
                    )
                },
                primary = true
            ) {
                if (!checking) {
                    checking = true
                    status = tr(
                        "Checking GitHub for the latest release…",
                        "جارٍ فحص GitHub عن آخر إصدار…",
                        "Vérification de la dernière version sur GitHub…"
                    )
                    scope.launch {
                        val found = UpdateChecker.check(
                            BuildConfig.VERSION_NAME
                        )
                        checking = false
                        if (found != null) {
                            release = found
                            status = tr(
                                "Update available: v",
                                "يتوفر تحديث: v",
                                "Mise à jour disponible : v"
                            ) + found.version
                        } else {
                            status = tr(
                                "You are on the latest version.",
                                "أنت على آخر إصدار.",
                                "Vous avez la dernière version."
                            )
                        }
                    }
                }
            }
        } else {
            HeroButton(
                sc,
                if (downloading) {
                    status
                } else {
                    tr(
                        "DOWNLOAD & INSTALL v",
                        "تنزيل وتثبيت v",
                        "TÉLÉCHARGER ET INSTALLER v"
                    ) + release!!.version
                },
                primary = true
            ) {
                if (!downloading) {
                    downloading = true
                    val target = release!!
                    scope.launch {
                        val file = UpdateChecker.download(
                            context, target
                        ) { percent ->
                            status = tr(
                                "Downloading… ",
                                "جارٍ التنزيل… ",
                                "Téléchargement… "
                            ) + percent + "%"
                        }
                        downloading = false
                        if (file != null) {
                            status = tr(
                                "Opening installer…",
                                "جارٍ فتح المثبّت…",
                                "Ouverture de l'installateur…"
                            )
                            UpdateChecker.install(context, file)
                        } else {
                            status = tr(
                                "Download failed. Try again.",
                                "فشل التنزيل. حاول مرة أخرى.",
                                "Échec du téléchargement. Réessayez."
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(sc.d(12f)))
        Text(
            text = status,
            color = NeonCyan,
            fontSize = sc.s(12f),
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(sc.d(8f)))
        Text(
            text = tr(
                "When a new version is published, the app downloads it " +
                    "and opens the installer — one OK press to install.",
                "عند نشر إصدار جديد، ينزّله التطبيق ويفتح المثبّت — " +
                    "ضغطة OK واحدة للتثبيت.",
                "Quand une nouvelle version est publiée, l'app la " +
                    "télécharge et ouvre l'installateur — un appui OK."
            ),
            color = TextSecondary,
            fontSize = sc.s(11.5f)
        )
    }
}

@Composable
private fun AboutPane(sc: Scale) {
    Column {
        PaneTitle(sc, "About", "KING BOX")
        Text(
            text = "KING BOX",
            color = Color.White,
            fontFamily = DisplayFont,
            fontSize = sc.s(20f)
        )
        Spacer(modifier = Modifier.height(sc.d(8f)))
        Text(
            text = "Version " + BuildConfig.VERSION_NAME +
                "\nLive TV • Movies • Series" +
                "\n\nDevelopment by: WALID ALMUSTAFA",
            color = TextSecondary,
            fontSize = sc.s(12.5f),
            lineHeight = sc.s(19f)
        )
    }
}

@Composable
private fun ProfileScreen(onNavigate: (String) -> Unit) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        var active by remember { mutableStateOf("Main Profile") }
        var deleted by remember { mutableStateOf<Set<String>>(emptySet()) }
        val allProfiles = listOf(
            Triple("Main Profile", "M", NeonCyan),
            Triple("Brother", "B", NeonMagenta),
            Triple("Family", "F", NeonBlue)
        )
        val profiles = allProfiles.filter { it.first !in deleted }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f), bottom = sc.d(24f))
        ) {
            TopBar(sc, "Profile") { onNavigate(it) }

            Spacer(modifier = Modifier.height(sc.d(18f)))

            Text(
                text = "PROFILES",
                color = Color.White,
                fontFamily = DisplayFont,
                fontSize = sc.s(22f)
            )
            Spacer(modifier = Modifier.height(sc.d(6f)))
            Text(
                text = "Who is watching?",
                color = TextSecondary,
                fontSize = sc.s(12.5f)
            )

            Spacer(modifier = Modifier.height(sc.d(28f)))

            Row(horizontalArrangement = Arrangement.spacedBy(sc.d(18f))) {
                profiles.forEach { (name, letter, color) ->
                    ProfileCard(
                        sc = sc,
                        name = name,
                        letter = letter,
                        color = color,
                        active = active == name,
                        onClick = { active = name },
                        onDelete = {
                            deleted = deleted + name
                            if (active == name) {
                                active = allProfiles
                                    .firstOrNull { it.first !in deleted && it.first != name }
                                    ?.first ?: ""
                            }
                        }
                    )
                }
                AddProfileCard(sc)
            }

            Spacer(modifier = Modifier.height(sc.d(24f)))
            Text(
                text = "Active profile: $active",
                color = NeonCyan,
                fontSize = sc.s(12.5f),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(sc.d(6f)))
            Text(
                text = "Each profile keeps its own My List and watch progress.",
                color = TextSecondary,
                fontSize = sc.s(11.5f)
            )
        }
    }
}

@Composable
private fun ProfileCard(
    sc: Scale,
    name: String,
    letter: String,
    color: Color,
    active: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit = {}
) {
    var focused by remember(name) { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(sc.d(104f))
                .scale(if (focused) 1.06f else 1f)
                .clip(RoundedCornerShape(sc.d(20f)))
                .background(
                    Brush.verticalGradient(listOf(SurfaceCard, BgMid))
                )
                .border(
                    width = sc.d(if (focused || active) 2f else 1f),
                    brush = Brush.horizontalGradient(
                        if (focused) listOf(NeonCyan, NeonMagenta)
                        else if (active) listOf(color, color)
                        else listOf(
                            Color.White.copy(alpha = 0.14f),
                            Color.White.copy(alpha = 0.14f)
                        )
                    ),
                    shape = RoundedCornerShape(sc.d(20f))
                )
                .onFocusChanged { focused = it.isFocused }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = letter,
                color = color,
                fontFamily = DisplayFont,
                fontSize = sc.s(40f)
            )
        }
        Spacer(modifier = Modifier.height(sc.d(10f)))
        Text(
            text = name,
            color = if (active) Color.White else TextSecondary,
            fontSize = sc.s(13f),
            fontWeight = FontWeight.Bold
        )
        if (active) {
            Spacer(modifier = Modifier.height(sc.d(3f)))
            Text(
                text = "● Active",
                color = NeonCyan,
                fontSize = sc.s(10.5f),
                fontWeight = FontWeight.Bold
            )
        }
        if (name != "Main Profile") {
            Spacer(modifier = Modifier.height(sc.d(9f)))
            RemovePill(sc, onDelete)
        }
    }
}

@Composable
private fun AddProfileCard(sc: Scale) {
    var focused by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(sc.d(104f))
                .scale(if (focused) 1.06f else 1f)
                .clip(RoundedCornerShape(sc.d(20f)))
                .background(Color.White.copy(alpha = 0.04f))
                .border(
                    width = sc.d(if (focused) 2f else 1f),
                    brush = Brush.horizontalGradient(
                        if (focused) listOf(NeonCyan, NeonMagenta)
                        else listOf(
                            Color.White.copy(alpha = 0.14f),
                            Color.White.copy(alpha = 0.14f)
                        )
                    ),
                    shape = RoundedCornerShape(sc.d(20f))
                )
                .onFocusChanged { focused = it.isFocused }
                .clickable { },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+",
                color = TextSecondary,
                fontSize = sc.s(40f),
                fontWeight = FontWeight.Light
            )
        }
        Spacer(modifier = Modifier.height(sc.d(10f)))
        Text(
            text = "Add Profile",
            color = TextSecondary,
            fontSize = sc.s(13f),
            fontWeight = FontWeight.Bold
        )
    }
}


@Composable
private fun PinPadDialog(
    sc: Scale,
    title: String,
    onDismiss: () -> Unit,
    onPin: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    BackHandler { onDismiss() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .focusGroup()
                .clip(RoundedCornerShape(sc.d(18f)))
                .background(SurfaceCard)
                .border(
                    sc.d(1.5f),
                    Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta)),
                    RoundedCornerShape(sc.d(18f))
                )
                .padding(sc.d(26f))
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = sc.s(16f),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(sc.d(14f)))
            Text(
                text = "● ".repeat(pin.length) +
                    "○ ".repeat((4 - pin.length).coerceAtLeast(0)),
                color = NeonCyan,
                fontSize = sc.s(20f)
            )
            Spacer(modifier = Modifier.height(sc.d(16f)))
            val keys = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("C", "0", "⌫")
            )
            keys.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(sc.d(10f))
                ) {
                    row.forEach { key ->
                        HeroButton(
                            sc, key, primary = false,
                            autoFocus = key == "1"
                        ) {
                            when (key) {
                                "C" -> pin = ""
                                "⌫" -> pin = pin.dropLast(1)
                                else -> if (pin.length < 4) {
                                    pin += key
                                    if (pin.length == 4) onPin(pin)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(sc.d(10f)))
            }
            HeroButton(
                sc,
                tr("CANCEL", "إلغاء", "ANNULER"),
                primary = false
            ) { onDismiss() }
        }
    }
}

@Composable
private fun ExitDialog(onExit: () -> Unit, onCancel: () -> Unit) {
    BackHandler { onCancel() }
    var focusedButton by remember { mutableStateOf("CANCEL") }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        val sc = Scale(maxWidth.value / 960f)
        Column(
            modifier = Modifier
                .focusGroup()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) {
                        false
                    } else {
                        when (event.key) {
                            // Focus stays inside the dialog: up/down
                            // never leave, left/right stop at edges.
                            Key.DirectionUp, Key.DirectionDown -> true
                            Key.DirectionLeft ->
                                focusedButton == "EXIT"
                            Key.DirectionRight ->
                                focusedButton == "CANCEL"
                            else -> false
                        }
                    }
                }
                .width(sc.d(380f))
                .clip(RoundedCornerShape(sc.d(18f)))
                .background(
                    Brush.verticalGradient(listOf(SurfaceCard, BgMid))
                )
                .border(
                    width = sc.d(1.5f),
                    brush = Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta)),
                    shape = RoundedCornerShape(sc.d(18f))
                )
                .padding(sc.d(28f)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "KING BOX",
                color = Color.White,
                fontFamily = DisplayFont,
                fontSize = sc.s(17f)
            )
            Spacer(modifier = Modifier.height(sc.d(14f)))
            Text(
                text = "Exit the app?",
                color = Color.White,
                fontSize = sc.s(16f),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(sc.d(6f)))
            Text(
                text = "هل تريد الخروج من التطبيق؟",
                color = TextSecondary,
                fontSize = sc.s(12.5f)
            )
            Spacer(modifier = Modifier.height(sc.d(22f)))
            Row(horizontalArrangement = Arrangement.spacedBy(sc.d(12f))) {
                HeroButton(
                    sc, "EXIT", primary = true,
                    onFocused = { focusedButton = "EXIT" }
                ) { onExit() }
                HeroButton(
                    sc, "CANCEL", primary = false, autoFocus = true,
                    onFocused = { focusedButton = "CANCEL" }
                ) { onCancel() }
            }
        }
    }
}


// ---------------------------------------------------------------------
// Real catalogue adapters: when a subscription is loaded its data is
// used everywhere; demo data is only the no-subscription fallback.
// ---------------------------------------------------------------------

private object CatalogueCache {
    var channelsFor: Any? = null
    var channels: List<DemoChannel> = emptyList()
    var filmsFor: Any? = null
    var films: List<DemoFilm> = emptyList()
    var seriesFor: Any? = null
    var series: List<DemoFilm> = emptyList()
}

private fun currentChannels(): List<DemoChannel> {
    val catalogue = CatalogueState.catalogue ?: return demoChannels
    if (catalogue.channels.isEmpty()) return demoChannels
    if (CatalogueCache.channelsFor === catalogue) return CatalogueCache.channels
    val folderNames = catalogue.liveCategories.associate { it.id to it.name }
    val mapped = catalogue.channels.map { channel ->
            DemoChannel(
                name = channel.name,
                folder = folderNames[channel.categoryId]
                    ?: channel.groupTitle.ifBlank { "Other" },
                program = channel.folderProgram(),
                imageUrl = channel.tvgLogo,
                id = channel.id,
                streamUrl = channel.streamUrl
            )
    }
    CatalogueCache.channelsFor = catalogue
    CatalogueCache.channels = mapped
    return mapped
}

private fun LiveChannel.folderProgram(): String = groupTitle

@Composable
private fun currentFilms(): List<DemoFilm> = filmsWith(LocalContext.current)

private fun filmsWith(context: android.content.Context): List<DemoFilm> {
    val catalogue = CatalogueState.catalogue ?: return demoFilms
    if (catalogue.movies.isEmpty()) return demoFilms
    if (CatalogueCache.filmsFor === catalogue) return CatalogueCache.films
    val folderNames = catalogue.movieCategories.associate { it.id to it.name }
    val progress = StreamBoxStore.progressMap(context)
    val mapped = catalogue.movies.map { movie ->
            DemoFilm(
                title = movie.title,
                category = folderNames[movie.categoryId]
                    ?: movie.groupTitle.ifBlank { "Other" },
                year = movie.year,
                rating = movie.rating.toDoubleOrNull() ?: 0.0,
                addedOrder = movie.addedEpochSec.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
                progress = progress[movie.streamUrl] ?: 0f,
                imageUrl = movie.posterUrl,
                id = movie.id,
                streamUrl = movie.streamUrl
            )
    }
    CatalogueCache.filmsFor = catalogue
    CatalogueCache.films = mapped
    return mapped
}

@Composable
private fun currentSeries(): List<DemoFilm> = seriesWith(LocalContext.current)

private fun seriesWith(context: android.content.Context): List<DemoFilm> {
    val catalogue = CatalogueState.catalogue ?: return demoSeries
    if (catalogue.series.isEmpty()) return demoSeries
    if (CatalogueCache.seriesFor === catalogue) return CatalogueCache.series
    val folderNames = catalogue.seriesCategories.associate { it.id to it.name }
    val progress = StreamBoxStore.progressMap(context)
    val mapped = catalogue.series.map { series ->
            DemoFilm(
                title = series.title,
                category = folderNames[series.categoryId]
                    ?: series.groupTitle.ifBlank { "Other" },
                year = series.releaseDate.take(4),
                rating = series.rating.toDoubleOrNull() ?: 0.0,
                addedOrder = series.addedEpochSec.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(),
                progress = progress[series.id] ?: 0f,
                imageUrl = series.posterUrl,
                id = series.id,
                streamUrl = series.streamUrl,
                plot = series.plot
            )
    }
    CatalogueCache.seriesFor = catalogue
    CatalogueCache.series = mapped
    return mapped
}

private fun recentThreshold(items: List<DemoFilm>): Int {
    if (items.size <= 100) return items.minOfOrNull { it.addedOrder } ?: 0
    return items.map { it.addedOrder }.sortedDescending()[99]
}

@Composable
private fun LivePreviewVideo(
    channel: DemoChannel,
    player: androidx.media3.exoplayer.ExoPlayer,
    modifier: Modifier = Modifier
) {
    com.streambox.tv.player.PauseOnBackground(player)
    LaunchedEffect(channel.streamUrl) {
        if (channel.streamUrl.isNotBlank() &&
            player.currentMediaItem?.mediaId != channel.streamUrl.trim()
        ) {
            player.setMediaItem(
                Media3PlayerFactory.buildMediaItem(
                    channel.streamUrl, channel.name, isLive = true
                )
            )
            player.prepare()
            player.playWhenReady = true
        }
    }
    VideoSurface(player = player, modifier = modifier)
}




private fun buildMetaLine(
    year: String,
    genres: String,
    runtimeMin: Int,
    certification: String,
    voteAverage: Double
): String {
    if (genres.isBlank() && runtimeMin <= 0 &&
        certification.isBlank() && voteAverage <= 0
    ) {
        return ""
    }
    val parts = ArrayList<String>()
    if (year.isNotBlank()) parts.add(year)
    if (genres.isNotBlank()) parts.add(genres)
    if (runtimeMin > 0) {
        val h = runtimeMin / 60
        val min = runtimeMin % 60
        parts.add(if (h > 0) "${h}h ${min}min" else "${min}min")
    }
    if (certification.isNotBlank()) parts.add(certification)
    if (voteAverage > 0) {
        parts.add("TMDB ${"%.1f".format(voteAverage)}  🍅 ${(voteAverage * 10).toInt()}%")
    }
    return parts.joinToString("  |  ")
}

private fun openTrailer(context: android.content.Context, key: String) {
    if (key.isBlank()) return
    val url = "https://www.youtube.com/watch?v=$key"
    val packages = listOf(
        "com.google.android.youtube.tv",
        "com.google.android.youtube"
    )
    for (pkg in packages) {
        val intent = android.content.Intent(
            android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse(url)
        ).setPackage(pkg)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
    runCatching {
        context.startActivity(
            android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(url)
            )
        )
    }
}

private fun openExternalPlayer(context: android.content.Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(
            android.content.Intent(
                android.content.Intent.ACTION_VIEW
            ).apply {
                setDataAndType(android.net.Uri.parse(url), "video/*")
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}

@Composable
private fun MovieDetails(movie: DemoFilm, onBack: () -> Unit) {
    var playing by remember(movie.id, movie.title) { mutableStateOf(false) }
    var playFromStart by remember(movie.id, movie.title) { mutableStateOf(false) }
    var actor by remember(movie.id, movie.title) { mutableStateOf<TmdbActor?>(null) }
    var nestedMovie by remember(movie.id, movie.title) { mutableStateOf<DemoFilm?>(null) }
    var nestedSeries by remember(movie.id, movie.title) { mutableStateOf<DemoFilm?>(null) }
    val currentNestedMovie = nestedMovie
    if (currentNestedMovie != null) {
        MovieDetails(movie = currentNestedMovie, onBack = { nestedMovie = null })
        return
    }
    val currentNestedSeries = nestedSeries
    if (currentNestedSeries != null) {
        SeriesDetails(series = currentNestedSeries, onBack = { nestedSeries = null })
        return
    }
    val currentActor = actor
    if (currentActor != null) {
        ActorWorksScreen(
            actor = currentActor,
            onBack = { actor = null },
            onOpenMovie = { nestedMovie = it },
            onOpenSeries = { nestedSeries = it }
        )
        return
    }
    if (playing && movie.streamUrl.isNotBlank()) {
        VodPlayerScreen(
            items = listOf(
                VodPlaybackItem(
                    id = movie.id,
                    title = movie.title,
                    streamUrl = movie.streamUrl,
                    posterUrl = movie.imageUrl
                )
            ),
            initialIndex = 0,
            startFromBeginning = playFromStart,
            onBack = { playing = false }
        )
        return
    }
    BackHandler { onBack() }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        val context = LocalContext.current
        var plot by remember(movie.id, movie.title) { mutableStateOf(movie.plot) }
        var backdrop by remember(movie.id, movie.title) { mutableStateOf("") }
        var cast by remember(movie.id, movie.title) {
            mutableStateOf<List<TmdbActor>>(emptyList())
        }
        var trailerKey by remember(movie.id, movie.title) { mutableStateOf("") }
        var metaLine by remember(movie.id, movie.title) { mutableStateOf("") }
        var inList by remember(movie.id, movie.title) {
            mutableStateOf(StreamBoxStore.isFavorite(context, movie.id))
        }
        val resumeMs = remember(movie.id, movie.title, playing) {
            StreamBoxStore.progressPositionMs(context, movie.streamUrl)
        }
        LaunchedEffect(movie.id) {
            val real = CatalogueState.catalogue?.movies
                ?.firstOrNull { it.id == movie.id }
            if (real != null && plot.isBlank()) {
                plot = withContext(Dispatchers.IO) {
                    runCatching { CatalogueLoader.fetchMoviePlot(context, real) }
                        .getOrDefault("")
                }
            }
            val apiKey = StreamBoxStore.settings(context).tmdbApiKey
            if (apiKey.isNotBlank()) {
                val info = TmdbClient.titleInfo(apiKey, movie.title, movie.year, false)
                if (plot.isBlank()) plot = info.overview
                backdrop = info.backdropUrl
                cast = info.cast
                trailerKey = info.trailerKey
                metaLine = buildMetaLine(
                    year = movie.year,
                    genres = info.genres,
                    runtimeMin = info.runtimeMin,
                    certification = info.certification,
                    voteAverage = info.voteAverage
                )
            }
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Box {
                WideBackdrop(
                    sc,
                    backdrop.ifBlank { movie.imageUrl },
                    movie.title,
                    isBackdrop = backdrop.isNotBlank()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = sc.d(54f), top = sc.d(24f))
                ) {
                    HeroButton(sc, "‹  BACK TO MOVIES", primary = false) { onBack() }
                }
                Text(
                    text = movie.title.uppercase(),
                    color = Color.White,
                    fontFamily = DisplayFont,
                    fontSize = sc.s(28f),
                    lineHeight = sc.s(34f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = sc.d(54f), end = sc.d(54f), bottom = sc.d(14f))
                        .width(sc.d(540f))
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = sc.d(54f), end = sc.d(54f),
                        top = sc.d(8f), bottom = sc.d(24f)
                    )
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(sc.d(8f))) {
                    if (movie.rating > 0) DetailBadge(sc, "★ ${"%.1f".format(movie.rating)}")
                    if (movie.year.isNotBlank()) DetailBadge(sc, movie.year)
                    DetailBadge(sc, movie.category)
                }
                if (metaLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(sc.d(10f)))
                    Text(
                        text = metaLine,
                        color = Color.White,
                        fontSize = sc.s(13f),
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(sc.d(14f)))
                Row(horizontalArrangement = Arrangement.spacedBy(sc.d(10f))) {
                    HeroButton(sc, "▶  PLAY", primary = true, autoFocus = true) {
                        if (movie.streamUrl.isNotBlank()) {
                            playFromStart = true
                            playing = true
                        }
                    }
                    if (resumeMs > 10_000) {
                        HeroButton(
                            sc,
                            "▶  RESUME ${formatPosition(resumeMs)}",
                            primary = false
                        ) {
                            if (movie.streamUrl.isNotBlank()) {
                                playFromStart = false
                                playing = true
                            }
                        }
                    }
                    HeroButton(
                        sc,
                        if (inList) "♥ FAVORITE" else "♡ ADD TO FAVORITES",
                        primary = false
                    ) {
                        if (movie.id.isNotBlank()) {
                            inList = StreamBoxStore.toggleFavorite(
                                context,
                                com.streambox.tv.SavedWatchlistEntry(
                                    id = movie.id,
                                    kind = com.streambox.tv.SavedEntryKind.MOVIE,
                                    title = movie.title,
                                    category = movie.category,
                                    imageUrl = movie.imageUrl,
                                    year = movie.year
                                )
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(sc.d(10f)))
                Row(horizontalArrangement = Arrangement.spacedBy(sc.d(10f))) {
                    if (trailerKey.isNotBlank()) {
                        HeroButton(sc, "▶  TRAILER", primary = false) {
                            openTrailer(context, trailerKey)
                        }
                    }
                    if (movie.streamUrl.isNotBlank()) {
                        HeroButton(sc, "⧉  EXTERNAL", primary = false) {
                            openExternalPlayer(context, movie.streamUrl)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(sc.d(16f)))
                Text(
                    text = plot.ifBlank { "Loading description…" },
                    color = TextSecondary,
                    fontSize = sc.s(12.5f),
                    lineHeight = sc.s(18f),
                    modifier = Modifier.width(sc.d(760f))
                )
                if (movie.streamUrl.isBlank()) {
                    Spacer(modifier = Modifier.height(sc.d(12f)))
                    Text(
                        text = "Add your subscription in Settings → Connections to play.",
                        color = NeonCyan,
                        fontSize = sc.s(12f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(sc.d(20f)))
                ActorCircles(sc, cast) { actor = it }
                if (cast.isEmpty() &&
                    StreamBoxStore.settings(context).tmdbApiKey.isBlank()
                ) {
                    Text(
                        text = "Add your TMDB API key in Settings → API Keys " +
                            "to see cast and actor works.",
                        color = TextSecondary,
                        fontSize = sc.s(11.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WideBackdrop(
    sc: Scale,
    imageUrl: String,
    title: String,
    isBackdrop: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(sc.d(260f))
            // Same flat colour as the rest of the screen, so the picture
            // panel melts into it instead of showing a visible edge.
            .background(BgBase)
    ) {
        if (isBackdrop) {
            // The backdrop is a 16:9 picture. Stretching it across the
            // whole 960-wide header cropped away most of its height —
            // only a middle slice showed, with heads cut off. Instead it
            // sits in a right-hand panel at its own 16:9 ratio
            // (462x260), so the whole picture shows, fading into the
            // background on its left and bottom edges.
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(sc.d(462f))
                    .height(sc.d(260f))
            )
            // Only the edges fade, and only a little: the left edge
            // blends into the background over the first quarter, the
            // bottom over the last quarter. The picture itself stays
            // clear, with no shading over it.
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(sc.d(462f))
                    .height(sc.d(260f))
                    .background(
                        Brush.horizontalGradient(
                            0f to BgBase,
                            0.28f to Color.Transparent
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(sc.d(462f))
                    .height(sc.d(260f))
                    .background(
                        Brush.verticalGradient(
                            0.74f to Color.Transparent,
                            1f to BgBase
                        )
                    )
            )
        } else {
            // Poster only: show it whole on the right, never stretched.
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(sc.d(260f))
                    .padding(end = sc.d(54f), top = sc.d(10f), bottom = sc.d(10f))
            )
        }
        if (!isBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.74f to Color.Transparent,
                            1f to BgBase
                        )
                    )
            )
        }
    }
}

@Composable
private fun ActorCircles(
    sc: Scale,
    cast: List<TmdbActor>,
    onActor: (TmdbActor) -> Unit
) {
    if (cast.isEmpty()) return
    Text(
        text = "Cast",
        color = Color.White,
        fontSize = sc.s(15.5f),
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(sc.d(10f)))
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(sc.d(14f)),
        contentPadding = PaddingValues(
            top = sc.d(6f), bottom = sc.d(6f),
            start = sc.d(4f), end = sc.d(4f)
        )
    ) {
        items(cast, key = { it.id }) { actor ->
            var focused by remember(actor.id) { mutableStateOf(false) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(sc.d(76f))
            ) {
                Box(
                    modifier = Modifier
                        .size(sc.d(62f))
                        .scale(if (focused) 1.1f else 1f)
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(
                            width = sc.d(if (focused) 2.5f else 1f),
                            brush = Brush.horizontalGradient(
                                if (focused) listOf(NeonCyan, NeonMagenta)
                                else listOf(
                                    Color.White.copy(alpha = 0.18f),
                                    Color.White.copy(alpha = 0.18f)
                                )
                            ),
                            shape = CircleShape
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .clickable { onActor(actor) },
                    contentAlignment = Alignment.Center
                ) {
                    if (actor.profileUrl.isNotBlank()) {
                        AsyncImage(
                            model = actor.profileUrl,
                            contentDescription = actor.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = actor.name.take(1),
                            color = NeonCyan,
                            fontFamily = DisplayFont,
                            fontSize = sc.s(20f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(sc.d(6f)))
                Text(
                    text = actor.name,
                    color = Color.White,
                    fontSize = sc.s(10.5f),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2
                )
                if (actor.character.isNotBlank()) {
                    Text(
                        text = actor.character,
                        color = TextSecondary,
                        fontSize = sc.s(9.5f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// Hoisted: compiling these per title over a huge catalogue froze the UI.
private val titlePrefixRegex = Regex(
    "^[a-z0-9]{1,5}([-_ ][a-z0-9]{1,5}){0,3}\\s*:\\s*"
)
private val titleCountryRegex = Regex(
    "\\s*\\((kr|tr|ar|en|fr|es|in|pk|eg|sa|ae|us|gb|de|it|jp|cn|hi|ur)\\)\\s*$"
)
private val titleYearRegex = Regex("""\((19|20)\d{2}\)""")
private val titleNoiseRegex = Regex("""[^a-z0-9\u0600-\u06FF]+""")
private val titleSpaceRegex = Regex("""\s+""")
private val trailingYearRegex = Regex("""\s(19|20)\d{2}$""")

private fun normalizeTitle(title: String): String = title
    .lowercase()
    .replace(titlePrefixRegex, "")
    .replace(titleCountryRegex, "")
    .replace(titleYearRegex, " ")
    .replace(titleNoiseRegex, " ")
    .replace(titleSpaceRegex, " ")
    .trim()


/**
 * Precomputed normalized-title index over the whole catalogue, built
 * once in the background after load. Actor pages then resolve with
 * map lookups instead of scanning tens of thousands of titles.
 */
private object TitleIndex {
    @Volatile private var builtFor: Any? = null
    @Volatile private var map: Map<String, List<Pair<DemoFilm, Boolean>>> =
        emptyMap()

    fun warmUp(context: android.content.Context) {
        val catalogue = CatalogueState.catalogue ?: return
        if (builtFor === catalogue) return
        val films = filmsWith(context)
        val series = seriesWith(context)
        val built = HashMap<String, MutableList<Pair<DemoFilm, Boolean>>>()
        fun add(film: DemoFilm, isSeries: Boolean) {
            val normalized = normalizeTitle(film.title)
            if (normalized.length < 3) return
            built.getOrPut(normalized) { ArrayList() }.add(film to isSeries)
            val withoutYear = normalized.replace(trailingYearRegex, "")
            if (withoutYear.length >= 3 && withoutYear != normalized) {
                built.getOrPut(withoutYear) { ArrayList() }
                    .add(film to isSeries)
            }
        }
        films.forEach { add(it, false) }
        series.forEach { add(it, true) }
        map = built
        builtFor = catalogue
    }

    fun lookup(
        context: android.content.Context,
        credits: List<TmdbCredit>
    ): List<Pair<DemoFilm, Boolean>> {
        warmUp(context)
        val result = ArrayList<Pair<DemoFilm, Boolean>>()
        val seen = HashSet<String>()
        for (credit in credits) {
            val normalized = normalizeTitle(credit.title)
            if (normalized.length < 3) continue
            val hits = map[normalized] ?: continue
            for (hit in hits) {
                // Same title is not enough: a Korean series and an
                // American film can share a name. The media type must
                // match, and the year must agree (within one year,
                // providers are sloppy) when both years are known.
                if (hit.second != credit.isSeries) continue
                val hitYear = hit.first.year.toIntOrNull() ?: 0
                if (credit.year > 0 && hitYear > 0 &&
                    kotlin.math.abs(hitYear - credit.year) > 1
                ) {
                    continue
                }
                if (seen.add(hit.first.id + "|" + hit.second)) {
                    result.add(hit)
                    if (result.size >= 120) return result
                }
            }
        }
        return result
    }
}

@Composable
private fun ActorWorksScreen(
    actor: TmdbActor,
    onBack: () -> Unit,
    onOpenMovie: (DemoFilm) -> Unit,
    onOpenSeries: (DemoFilm) -> Unit
) {
    BackHandler { onBack() }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        val context = LocalContext.current
        val allFilms = currentFilms()
        val allSeries = currentSeries()
        var loading by remember(actor.id) { mutableStateOf(true) }
        var works by remember(actor.id) {
            mutableStateOf<List<Pair<DemoFilm, Boolean>>>(emptyList())
        }
        LaunchedEffect(actor.id) {
            try {
                val apiKey = StreamBoxStore.settings(context).tmdbApiKey
                val credits = TmdbClient.personTitles(apiKey, actor.id)
                // Exact title + year + media-type match only, off the
                // main thread: title-only matching pulled in unrelated
                // same-named films, and scanning a big catalogue on the
                // UI thread froze/closed the app.
                works = withContext(Dispatchers.Default) {
                    TitleIndex.lookup(context, credits)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                works = emptyList()
            } finally {
                loading = false
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = sc.d(54f), end = sc.d(54f), top = sc.d(24f), bottom = sc.d(24f))
        ) {
            HeroButton(sc, "‹  BACK", primary = false, autoFocus = true) { onBack() }
            Spacer(modifier = Modifier.height(sc.d(18f)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(sc.d(62f))
                        .clip(CircleShape)
                        .background(SurfaceCard)
                        .border(
                            width = sc.d(2f),
                            brush = Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta)),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (actor.profileUrl.isNotBlank()) {
                        AsyncImage(
                            model = actor.profileUrl,
                            contentDescription = actor.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = actor.name.take(1),
                            color = NeonCyan,
                            fontFamily = DisplayFont,
                            fontSize = sc.s(20f)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(sc.d(16f)))
                Column {
                    Text(
                        text = actor.name.uppercase(),
                        color = Color.White,
                        fontFamily = DisplayFont,
                        fontSize = sc.s(22f)
                    )
                    Text(
                        text = if (loading) {
                            "Searching your subscription…"
                        } else {
                            "${works.size} titles in your subscription"
                        },
                        color = TextSecondary,
                        fontSize = sc.s(12.5f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(sc.d(20f)))
            if (!loading && works.isEmpty()) {
                Text(
                    text = "No matching titles found in your subscription.",
                    color = TextSecondary,
                    fontSize = sc.s(13f)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    horizontalArrangement = Arrangement.spacedBy(sc.d(11f)),
                    verticalArrangement = Arrangement.spacedBy(sc.d(13f)),
                    contentPadding = PaddingValues(
                        top = sc.d(8f), bottom = sc.d(10f),
                        start = sc.d(4f), end = sc.d(4f)
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    gridItems(works, key = { it.first.id + it.first.title }) { (film, isSeries) ->
                        PosterCard(sc, film, big = true) {
                            if (isSeries) onOpenSeries(film) else onOpenMovie(film)
                        }
                    }
                }
            }
        }
    }
}

private fun formatPosition(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

// ---------------------------------------------------------------------
// Screensaver: rotating family-safe posters/backdrops from the
// subscription and TMDB trending, plus the user's own photos, with
// clock, local weather and the developer credit. Any remote key
// dismisses it back to exactly where the user was.
// ---------------------------------------------------------------------


private fun weatherIcon(code: Int) = when (code) {
    0 -> Icons.Filled.WbSunny
    1, 2 -> Icons.Filled.WbCloudy
    3 -> Icons.Filled.Cloud
    45, 48 -> Icons.Filled.Cloud
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 ->
        Icons.Filled.Umbrella
    71, 73, 75, 77, 85, 86 -> Icons.Filled.AcUnit
    95, 96, 99 -> Icons.Filled.Thunderstorm
    else -> Icons.Filled.Cloud
}

object ScreensaverCache {
    @Volatile var slides: List<ScreensaverSlide> = emptyList()
    @Volatile private var building = false

    fun warmUp(context: android.content.Context) {
        if (building) return
        building = true
        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.Dispatchers.Default
        ).launch {
            runCatching { slides = buildSlides(context) }
            building = false
        }
    }

    suspend fun buildSlides(
        context: android.content.Context
    ): List<ScreensaverSlide> {
        val list = mutableListOf<ScreensaverSlide>()
        // Best movies + series on TMDB right now: most popular and
        // daily trending, interleaved so films and series alternate.
        // Not the Home Top 10, and nothing from the subscription.
        val apiKey = StreamBoxStore.settings(context).tmdbApiKey
        if (apiKey.isNotBlank()) {
            val movies = TmdbClient.popularItems(apiKey, "movie")
                .filter {
                    !it.adult && it.backdropUrl.isNotBlank() &&
                        isFamilySafe(it.title)
                }
            val series = TmdbClient.popularItems(apiKey, "tv")
                .filter {
                    !it.adult && it.backdropUrl.isNotBlank() &&
                        isFamilySafe(it.title)
                }
            val mixed = mutableListOf<TmdbTrendingItem>()
            var i = 0
            while (i < movies.size || i < series.size) {
                if (i < movies.size) mixed.add(movies[i])
                if (i < series.size) mixed.add(series[i])
                i++
            }
            mixed.take(40).forEach {
                list.add(
                    ScreensaverSlide(
                        imageUrl = it.backdropUrl,
                        title = it.title,
                        rating = it.rating,
                        year = it.year
                    )
                )
            }
        }
        if (ScreensaverPrefs.showCustomPhotos(context)) {
            customPhotoFiles(context).forEach { file ->
                list.add(
                    ScreensaverSlide(
                        imageUrl = file.absolutePath,
                        title = "",
                        rating = 0.0,
                        year = ""
                    )
                )
            }
        }
        if (list.isNotEmpty()) saveToDisk(context, list)
        return list
    }

    private fun saveToDisk(
        context: android.content.Context,
        list: List<ScreensaverSlide>
    ) {
        runCatching {
            val array = org.json.JSONArray()
            list.forEach { slide ->
                array.put(
                    org.json.JSONObject()
                        .put("u", slide.imageUrl)
                        .put("t", slide.title)
                        .put("r", slide.rating)
                        .put("y", slide.year)
                )
            }
            context.getSharedPreferences(
                "streambox_screensaver_cache",
                android.content.Context.MODE_PRIVATE
            ).edit().putString("slides", array.toString()).apply()
        }
    }

    fun loadFromDisk(
        context: android.content.Context
    ): List<ScreensaverSlide> = runCatching {
        val raw = context.getSharedPreferences(
            "streambox_screensaver_cache",
            android.content.Context.MODE_PRIVATE
        ).getString("slides", null) ?: return emptyList()
        val array = org.json.JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    ScreensaverSlide(
                        imageUrl = obj.optString("u"),
                        title = obj.optString("t"),
                        rating = obj.optDouble("r"),
                        year = obj.optString("y")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

@Composable
private fun ScreensaverOverlay() {
    val context = LocalContext.current
    var slides by remember {
        mutableStateOf(
            ScreensaverCache.slides.ifEmpty {
                ScreensaverCache.loadFromDisk(context)
            }
        )
    }
    var weather by remember { mutableStateOf<WeatherInfo?>(null) }
    var clock by remember { mutableStateOf("") }
    var dateLine by remember { mutableStateOf("") }
    var index by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        // Show cached slides instantly; refresh quietly behind them.
        val fresh = withContext(Dispatchers.Default) {
            runCatching { ScreensaverCache.buildSlides(context) }
                .getOrDefault(emptyList())
        }
        if (fresh.isNotEmpty()) {
            ScreensaverCache.slides = fresh
            if (slides.isEmpty()) slides = fresh
        }
    }
    LaunchedEffect(Unit) {
        if (ScreensaverPrefs.showWeather(context)) {
            weather = fetchWeather()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            val now = java.util.Date()
            clock = java.text.SimpleDateFormat(
                "h:mm a", java.util.Locale.US
            ).format(now)
            dateLine = java.text.SimpleDateFormat(
                "EEEE, MMMM d", java.util.Locale.US
            ).format(now)
            delay(10_000)
        }
    }
    LaunchedEffect(slides.size) {
        while (slides.size > 1) {
            delay(10_000)
            index = (index + 1) % slides.size
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val sc = Scale(maxWidth.value / 960f)
        val slide = slides.getOrNull(index % slides.size.coerceAtLeast(1))
        if (slide != null) {
            val zoom = remember(slide.imageUrl) { Animatable(1f) }
            LaunchedEffect(slide.imageUrl) {
                zoom.snapTo(1f)
                zoom.animateTo(1.07f, tween(10_000))
            }
            Crossfade(
                targetState = slide,
                animationSpec = tween(900),
                label = "screensaver"
            ) { current ->
                AsyncImage(
                    model = current.imageUrl,
                    contentDescription = current.title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom.value
                            scaleY = zoom.value
                        }
                )
            }
            // Soft bottom melt so the title stays readable.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.62f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.78f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = sc.d(54f), bottom = sc.d(44f))
            ) {
                if (slide.title.isNotBlank()) {
                    Text(
                        text = slide.title,
                        color = Color.White,
                        fontFamily = DisplayFont,
                        fontSize = sc.s(24f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 2
                    )
                    Spacer(modifier = Modifier.height(sc.d(6f)))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(sc.d(10f))
                    ) {
                        if (slide.rating > 0) {
                            DetailBadge(
                                sc,
                                "★ " + String.format(
                                    java.util.Locale.US, "%.1f", slide.rating
                                )
                            )
                        }
                        if (slide.year.isNotBlank()) {
                            DetailBadge(sc, slide.year)
                        }
                    }
                }
            }
        } else {
            Text(
                text = "KING BOX",
                color = Color.White,
                fontFamily = DisplayFont,
                fontSize = sc.s(30f),
                modifier = Modifier.align(Alignment.Center)
            )
        }
        // Clock and weather, top right.
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = sc.d(44f), top = sc.d(30f))
                .clip(RoundedCornerShape(sc.d(14f)))
                .background(Color.Black.copy(alpha = 0.38f))
                .padding(horizontal = sc.d(16f), vertical = sc.d(10f))
        ) {
            if (ScreensaverPrefs.showClock(context)) {
                Text(
                    text = clock,
                    color = Color.White,
                    fontFamily = DisplayFont,
                    fontSize = sc.s(26f),
                    fontWeight = FontWeight.Bold
                )
            }
            if (dateLine.isNotBlank()) {
                Text(
                    text = dateLine,
                    color = TextSecondary,
                    fontSize = sc.s(13f)
                )
            }
            weather?.let { info ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = weatherIcon(info.code),
                        contentDescription = weatherLabel(info.code),
                        tint = NeonCyan,
                        modifier = Modifier.size(sc.d(20f))
                    )
                    Spacer(Modifier.width(sc.d(6f)))
                    Text(
                        text = "${info.city}  ${info.tempC.toInt()}°C",
                        color = TextSecondary,
                        fontSize = sc.s(13f)
                    )
                }
            }
        }
        Text(
            text = "Developed by: Walid Almustafa",
            color = Color.White.copy(alpha = 0.75f),
            fontSize = sc.s(10.5f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = sc.d(36f), bottom = sc.d(24f))
        )
    }
}

@Composable
private fun ScreensaverPane(sc: Scale) {
    val context = LocalContext.current
    var delayMin by remember {
        mutableIntStateOf(ScreensaverPrefs.delayMinutes(context))
    }
    var showSub by remember {
        mutableStateOf(ScreensaverPrefs.showSubscription(context))
    }
    var showTmdb by remember {
        mutableStateOf(ScreensaverPrefs.showTmdb(context))
    }
    var showCustom by remember {
        mutableStateOf(ScreensaverPrefs.showCustomPhotos(context))
    }
    var showWeather by remember {
        mutableStateOf(ScreensaverPrefs.showWeather(context))
    }
    var showClock by remember {
        mutableStateOf(ScreensaverPrefs.showClock(context))
    }
    var photoCount by remember {
        mutableIntStateOf(customPhotoFiles(context).size)
    }
    var showUpload by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(sc.d(12f))) {
        PaneTitle(
            sc,
            tr("Screensaver", "شاشة التوقف", "Écran de veille"),
            tr(
                "Family-safe posters, weather and clock when idle",
                "صور آمنة للعائلة والطقس والساعة وقت الخمول",
                "Images familiales, météo et horloge"
            )
        )
        SettingOptionRow(
            sc = sc,
            title = tr(
                "Start after (minutes)",
                "تبدأ بعد (دقائق)",
                "Démarrer après (minutes)"
            ),
            options = listOf("5", "10", "15", "20", "30", "Never"),
            selected = if (delayMin == 0) "Never" else delayMin.toString(),
            onSelect = { option ->
                delayMin = if (option == "Never") 0 else option.toInt()
                ScreensaverPrefs.setDelayMinutes(context, delayMin)
                ScreensaverState.touch()
            }
        )
        SettingToggleRow(
            sc = sc,
            title = tr(
                "Posters from my subscription",
                "بوسترات من اشتراكي",
                "Affiches de mon abonnement"
            ),
            subtitle = tr(
                "Most watched, family filter always on",
                "الأكثر مشاهدة، فلتر العائلة دائماً يعمل",
                "Filtre familial toujours actif"
            ),
            checked = showSub,
            onToggle = {
                showSub = !showSub
                ScreensaverPrefs.setShowSubscription(context, showSub)
            }
        )
        SettingToggleRow(
            sc = sc,
            title = tr(
                "Trending on TMDB",
                "الأكثر رواجاً على TMDB",
                "Tendances TMDB"
            ),
            subtitle = tr(
                "This week's trending, adult titles excluded",
                "رواج هذا الأسبوع، بدون محتوى للبالغين",
                "Sans contenu adulte"
            ),
            checked = showTmdb,
            onToggle = {
                showTmdb = !showTmdb
                ScreensaverPrefs.setShowTmdb(context, showTmdb)
            }
        )
        SettingToggleRow(
            sc = sc,
            title = tr(
                "My own photos",
                "صوري الخاصة",
                "Mes photos"
            ),
            subtitle = tr(
                "$photoCount photos on this box",
                "$photoCount صورة على هذا الجهاز",
                "$photoCount photos"
            ),
            checked = showCustom,
            onToggle = {
                showCustom = !showCustom
                ScreensaverPrefs.setShowCustomPhotos(context, showCustom)
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(sc.d(10f))) {
            HeroButton(
                sc = sc,
                label = tr(
                    "ADD PHOTOS VIA QR",
                    "إضافة صور عبر QR",
                    "AJOUTER VIA QR"
                ),
                primary = true,
                onClick = { showUpload = true }
            )
            if (photoCount > 0) {
                HeroButton(
                    sc = sc,
                    label = tr(
                        "DELETE MY PHOTOS",
                        "حذف صوري",
                        "SUPPRIMER MES PHOTOS"
                    ),
                    primary = false,
                    onClick = {
                        customPhotoFiles(context).forEach { it.delete() }
                        photoCount = 0
                    }
                )
            }
            HeroButton(
                sc = sc,
                label = tr("PREVIEW", "معاينة", "APERÇU"),
                primary = false,
                onClick = { ScreensaverState.visible = true }
            )
        }
        SettingToggleRow(
            sc = sc,
            title = tr("Weather", "حالة الجو", "Météo"),
            subtitle = tr(
                "Your area is detected automatically",
                "يتم جلب منطقتك تلقائياً",
                "Région détectée automatiquement"
            ),
            checked = showWeather,
            onToggle = {
                showWeather = !showWeather
                ScreensaverPrefs.setShowWeather(context, showWeather)
            }
        )
        SettingToggleRow(
            sc = sc,
            title = tr("Clock", "الساعة", "Horloge"),
            subtitle = tr(
                "Shown in the top corner",
                "تظهر في الزاوية العلوية",
                "Affichée en haut"
            ),
            checked = showClock,
            onToggle = {
                showClock = !showClock
                ScreensaverPrefs.setShowClock(context, showClock)
            }
        )
    }
    if (showUpload) {
        PhotoUploadDialog(
            sc = sc,
            onDismiss = {
                showUpload = false
                photoCount = customPhotoFiles(context).size
            },
            onSaved = {
                photoCount = customPhotoFiles(context).size
            }
        )
    }
}

@Composable
private fun PhotoUploadDialog(
    sc: Scale,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    var url by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var savedCount by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val server = PhotoUploadServer(context) {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                savedCount++
                onSaved()
            }
        }
        url = server.start()
        failed = url == null
        onDispose { server.stop() }
    }
    BackHandler { onDismiss() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(sc.d(18f)))
                .background(SurfaceCard)
                .border(
                    sc.d(1.5f),
                    Brush.horizontalGradient(listOf(NeonCyan, NeonMagenta)),
                    RoundedCornerShape(sc.d(18f))
                )
                .padding(sc.d(28f))
        ) {
            Text(
                text = tr(
                    "Add your photos",
                    "أضف صورك",
                    "Ajoutez vos photos"
                ),
                color = Color.White,
                fontFamily = DisplayFont,
                fontSize = sc.s(18f)
            )
            Spacer(modifier = Modifier.height(sc.d(8f)))
            Text(
                text = tr(
                    "Scan with your phone and choose photos",
                    "امسح بجوالك واختر الصور",
                    "Scannez avec votre téléphone"
                ),
                color = TextSecondary,
                fontSize = sc.s(12f)
            )
            Spacer(modifier = Modifier.height(sc.d(16f)))
            val uploadUrl = url
            if (uploadUrl != null) {
                val bitmap = remember(uploadUrl) { qrBitmap(uploadUrl) }
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "QR",
                    modifier = Modifier
                        .size(sc.d(190f))
                        .clip(RoundedCornerShape(sc.d(10f)))
                        .background(Color.White)
                        .padding(sc.d(8f))
                )
                Spacer(modifier = Modifier.height(sc.d(12f)))
                Text(
                    text = uploadUrl,
                    color = NeonCyan,
                    fontSize = sc.s(12f)
                )
            } else if (failed) {
                Text(
                    text = tr(
                        "No local network found",
                        "لا توجد شبكة محلية",
                        "Aucun réseau local"
                    ),
                    color = TextSecondary,
                    fontSize = sc.s(12.5f)
                )
            }
            if (savedCount > 0) {
                Spacer(modifier = Modifier.height(sc.d(10f)))
                Text(
                    text = tr(
                        "$savedCount photos received ✓",
                        "تم استلام $savedCount صورة ✓",
                        "$savedCount photos reçues ✓"
                    ),
                    color = NeonCyan,
                    fontSize = sc.s(13f),
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(sc.d(16f)))
            HeroButton(
                sc = sc,
                label = tr("DONE", "تم", "TERMINÉ"),
                primary = true,
                autoFocus = true,
                onClick = onDismiss
            )
        }
    }
}
