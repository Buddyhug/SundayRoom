package com.sundayroom.app

import com.sundayroom.app.data.RedZoneFeed
import com.sundayroom.app.data.Commissioner
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.TextUtils
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.Cue
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import com.sundayroom.app.data.CaptionCue
import com.sundayroom.app.data.CaptionCueTimeline
import com.sundayroom.app.data.CachedSubtitleProvider
import com.sundayroom.app.data.ConsentAwareSubtitleProvider
import com.sundayroom.app.data.HttpOpenSubtitlesApiTransport
import com.sundayroom.app.data.HttpOpenSubtitlesDownloadLinkTransport
import com.sundayroom.app.data.HttpSubtitleFileDownloadTransport
import com.sundayroom.app.data.HttpGeminiCaptionTranslationTransport
import com.sundayroom.app.data.GeminiCaptionTranslator
import com.sundayroom.app.data.SessionCaptionBudget
import com.sundayroom.app.data.OpenSubtitlesCandidateDownloadService
import com.sundayroom.app.data.OpenSubtitlesProvider
import com.sundayroom.app.data.SubtitleConsent
import com.sundayroom.app.data.SubtitleCandidate
import com.sundayroom.app.data.SubtitleCandidateRanking
import com.sundayroom.app.data.SubtitleFileParser
import com.sundayroom.app.data.SubtitleFileParseOutcome
import com.sundayroom.app.data.SubtitleFileFormat
import com.sundayroom.app.data.SubtitleLanguage
import com.sundayroom.app.data.SubtitleLookup
import com.sundayroom.app.data.SubtitleTranslationInput
import com.sundayroom.app.data.SubtitleTranslationOutcome
import com.sundayroom.app.data.SubtitleTranslationProvider
import com.sundayroom.app.data.CachedCatalogMetadataProvider
import com.sundayroom.app.data.CatalogMetadata
import com.sundayroom.app.data.catalogSubtitleWithMetadata
import com.sundayroom.app.data.HttpTvmazeApiTransport
import com.sundayroom.app.data.M3uParser
import com.sundayroom.app.data.ChannelFilter
import com.sundayroom.app.data.ChannelOrdering
import com.sundayroom.app.data.CompanionClient
import com.sundayroom.app.data.CompanionDeviceGrant
import com.sundayroom.app.data.CompanionEndpoint
import com.sundayroom.app.data.CompanionEndpointParser
import com.sundayroom.app.data.CompanionPlaybackState
import com.sundayroom.app.data.FantasyDataSource
import com.sundayroom.app.data.FantasyIslandSettings
import com.sundayroom.app.data.IslandCorner
import com.sundayroom.app.data.IslandSize
import com.sundayroom.app.data.MiniIslandLabels
import com.sundayroom.app.data.FantasyScoreAlertMode
import com.sundayroom.app.data.FantasyScoreChange
import com.sundayroom.app.data.YahooAuthorizationAttempt
import com.sundayroom.app.data.YahooTokenExchange
import com.sundayroom.app.data.YahooTokenResult
import com.sundayroom.app.data.YahooTokens
import com.sundayroom.app.data.YahooMatchupSnapshot
import com.sundayroom.app.data.FantasyDataStatus
import com.sundayroom.app.data.FantasyMatchup
import com.sundayroom.app.data.FantasyTeam
import com.sundayroom.app.data.FantasyInsights
import com.sundayroom.app.data.MatchupState
import com.sundayroom.app.data.MatchupStateResolver
import com.sundayroom.app.data.FantasyProvider
import com.sundayroom.app.data.FantasyRecapFilter
import com.sundayroom.app.data.FantasyRecapMode
import com.sundayroom.app.data.FantasyWatchNextSelector
import com.sundayroom.app.data.FantasyWatchTarget
import com.sundayroom.app.data.FantasyWatchTargetBuilder
import com.sundayroom.app.data.GameDayTab
import com.sundayroom.app.data.FixtureFantasyDataSource
import com.sundayroom.app.data.GuideMatchCodec
import com.sundayroom.app.data.MediaCard
import com.sundayroom.app.data.MediaEpisode
import com.sundayroom.app.data.MediaFixtures
import com.sundayroom.app.data.MediaLibraryFilter
import com.sundayroom.app.data.MediaLibraryStore
import com.sundayroom.app.data.MediaKind
import com.sundayroom.app.data.PlaylistChannel
import com.sundayroom.app.data.PlaylistStore
import com.sundayroom.app.data.PlaybackBufferProfile
import com.sundayroom.app.data.PlaybackResilience
import com.sundayroom.app.data.PlaybackTimelineRecorder
import com.sundayroom.app.data.PlaybackTimelineEventType
import com.sundayroom.app.data.PlaybackTimelineSessionKind
import com.sundayroom.app.data.PlaybackHealthAnalyzer
import com.sundayroom.app.data.PlaybackTrackPreferences
import com.sundayroom.app.data.RecordingPlanner
import com.sundayroom.app.data.MetadataLookup
import com.sundayroom.app.data.MetadataQuery
import com.sundayroom.app.data.RepositoryMetadataCache
import com.sundayroom.app.data.RepositorySubtitleCache
import com.sundayroom.app.data.RequestGate
import com.sundayroom.app.data.XmlTvGuide
import com.sundayroom.app.data.XmlTvParser
import com.sundayroom.app.data.XmlTvProgram
import com.sundayroom.app.data.MediaWatchState
import com.sundayroom.app.data.LocalStateDatabase
import com.sundayroom.app.data.LocalStateAccess
import com.sundayroom.app.data.LocalStateWriteResult
import com.sundayroom.app.data.LocalMetadataBackupCodec
import com.sundayroom.app.data.LocalMetadataBackupRecord
import com.sundayroom.app.data.LocalWatchStateBackupCodec
import com.sundayroom.app.data.LocalStateRecovery
import com.sundayroom.app.data.LocalStateSource
import com.sundayroom.app.data.SqliteStringRepository
import com.sundayroom.app.data.HouseholdDevice
import com.sundayroom.app.data.HouseholdDeviceStatus
import com.sundayroom.app.data.HouseholdDirectorySnapshot
import com.sundayroom.app.data.HouseholdProfile
import com.sundayroom.app.data.HouseholdProfileKind
import com.sundayroom.app.data.AndroidBackupKeyProvider
import com.sundayroom.app.data.EncryptedHouseholdDirectoryStore
import com.sundayroom.app.data.EncryptedBackupArtifact
import com.sundayroom.app.data.HouseholdBackupFileCodec
import com.sundayroom.app.data.LocalHouseholdDirectory
import com.sundayroom.app.data.LocalHouseholdDirectoryStore
import com.sundayroom.app.data.SundayRoomPlatform
import com.sundayroom.app.data.WatchStateCodec
import com.sundayroom.app.data.WatchNextItem
import com.sundayroom.app.data.WatchNextSelector
import com.sundayroom.app.data.XtreamClient
import com.sundayroom.app.data.XtreamConnectionDecision
import com.sundayroom.app.data.XtreamConnectionPolicy
import com.sundayroom.app.data.XtreamConnectionStatus
import com.sundayroom.app.data.XtreamCredentialStore
import com.sundayroom.app.data.XtreamCredentials
import com.sundayroom.app.data.XtreamLibrary
import com.sundayroom.app.data.XtreamParser
import com.sundayroom.app.data.XtreamServerAddress
import com.sundayroom.app.data.ProviderSourceKind
import com.sundayroom.app.data.SourceFailoverAction
import com.sundayroom.app.data.SourceFailoverCandidate
import com.sundayroom.app.data.SourceFailoverPlanner
import com.sundayroom.app.data.SourceFailoverRequest
import com.sundayroom.app.data.StableContentIds
import com.sundayroom.app.data.SleeperFantasyDataSource
import com.sundayroom.app.data.TvmazeMetadataProvider
import com.sundayroom.app.data.TmdbMetadataProvider
import com.sundayroom.app.data.HttpTmdbApiTransport
import com.sundayroom.app.data.RoomTheme
import com.sundayroom.app.data.RoomThemes
import com.sundayroom.app.data.WatchAuthority
import com.sundayroom.app.data.WatchAuthoritySelection
import com.sundayroom.app.data.WatchAuthoritySelectionStore
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class MainActivity : Activity() {
    private enum class Screen { GAME_DAY, GUIDE, MOVIES, SERIES, SETTINGS, EXPANDED, CINEMA, ISLAND, MEDIA_PLAYER }

    private val preferences by lazy { getSharedPreferences("sunday_room", Context.MODE_PRIVATE) }
    private val localStateDatabase by lazy { LocalStateDatabase(this) }
    private val localWatchStateRepository by lazy { SqliteStringRepository(localStateDatabase, "watch_state") }
    private val localPreferenceRepository by lazy { SqliteStringRepository(localStateDatabase, "user_preferences") }
    private val watchAuthorityStore by lazy { WatchAuthoritySelectionStore(localPreferenceRepository) }
    private val localProviderLibraryCacheRepository by lazy {
        SqliteStringRepository(localStateDatabase, "provider_library_cache")
    }
    private val localPlaylistRepository by lazy {
        SqliteStringRepository(localStateDatabase, "playlist_cache")
    }
    private val localGuideRepository by lazy {
        SqliteStringRepository(localStateDatabase, "guide_cache")
    }
    private val localCatalogMetadataRepository by lazy {
        SqliteStringRepository(localStateDatabase, "catalog_metadata")
    }
    private val localSubtitleCacheRepository by lazy {
        SqliteStringRepository(localStateDatabase, "subtitle_cache")
    }
    private val localHouseholdRepository by lazy {
        SqliteStringRepository(localStateDatabase, "household_directory")
    }
    private val legacyLocalHouseholdStore by lazy {
        LocalHouseholdDirectoryStore(localHouseholdRepository)
    }
    private val localHouseholdStore by lazy {
        EncryptedHouseholdDirectoryStore(localHouseholdRepository, AndroidBackupKeyProvider())
    }
    private val catalogMetadataProvider by lazy {
        CachedCatalogMetadataProvider(
            upstream = TvmazeMetadataProvider(HttpTvmazeApiTransport()),
            cache = RepositoryMetadataCache(localCatalogMetadataRepository, localCatalogMetadataRepository)
        )
    }
    private var tmdbMetadataProvider: CachedCatalogMetadataProvider? = null
    private var tmdbSessionConfigured = false
    private var screen = Screen.GAME_DAY
    private var guideReturnScreen = Screen.GAME_DAY
    private val roomThemes by lazy {
        assets.open("room-themes.json").bufferedReader().use { RoomThemes.decode(it.readText()) }
    }
    private lateinit var activeRoom: RoomTheme
    private lateinit var roomWordmark: TextView
    private var watchAuthority = WatchAuthority.LOCAL
    private lateinit var householdDirectory: LocalHouseholdDirectory
    private lateinit var watchAuthorityButton: Button
    private var playlistChannels = emptyList<PlaylistChannel>()
    private var guide = XmlTvGuide(emptyMap(), emptyList())
    private var guideMappings = emptyMap<String, String>()
    private var guideFocusedChannelUrl: String? = null
    private var guideFocusedProgramTitle: String? = null
    private var currentChannel: PlaylistChannel? = null
    private var favoriteUrls = emptySet<String>()
    private var mediaWatchStates = emptyMap<String, MediaWatchState>()
    private var lastPlaybackError: String? = null
    private var xtreamSessionActive = false
    private var activeXtreamCredentials: XtreamCredentials? = null
    private var xtreamConnectionStatus = XtreamConnectionStatus.UNKNOWN
    private var currentPlaybackChannel: PlaylistChannel? = null
    private var currentPlaybackUsesXtream = false
    private var libraryMovies = MediaFixtures.movies
    private var librarySeries = MediaFixtures.series
    private var catalogMetadata = emptyMap<String, CatalogMetadata>()
    private var metadataLoadingCardId: String? = null
    private var metadataBatchLoading = false
    private var metadataRequestId = 0L
    private var providerLibraryLoaded = false
    private var providerLibraryLoading = false
    private var providerLibraryCacheLoading = false
    private var providerLibraryCacheAvailable = false
    private var providerLibraryCacheSavedAtMs = 0L
    @Volatile
    private var providerLibraryRequestId = 0L
    private val providerLibraryCacheLock = Any()
    private var providerLibraryStatus = "Provider library is not loaded"
    private var movieLibraryQuery = ""
    private var seriesLibraryQuery = ""
    private var movieLibraryCategory = MediaLibraryFilter.ALL_CATEGORIES
    private var seriesLibraryCategory = MediaLibraryFilter.ALL_CATEGORIES
    private var movieLibraryVisibleCount = 100
    private var seriesLibraryVisibleCount = 100
    private var mediaPlayerReturnScreen = Screen.MOVIES
    private var mediaPlayerReturnCardId: String? = null
    private var mediaDetailsDialog: AlertDialog? = null
    private var currentMediaTitle: String? = null
    private var currentMediaId: String? = null
    private var currentMediaKind: MediaKind? = null
    private var preferredAudioLanguage: String? = null
    private var preferredCaptionLanguage: String? = null
    private var subtitleConsent = SubtitleConsent()
    private val openSubtitlesCache by lazy {
        RepositorySubtitleCache(localSubtitleCacheRepository, localSubtitleCacheRepository)
    }
    private var openSubtitlesSessionKey: CharArray? = null
    private var geminiSessionKey: CharArray? = null
    private val geminiCaptionBudget = SessionCaptionBudget()
    private var subtitleRequestId = 0L
    private var subtitleSearchLoading = false
    private var companionEndpoint: CompanionEndpoint? = null
    private var companionDeviceGrant: CompanionDeviceGrant? = null
    private var bufferProfile = PlaybackBufferProfile.BALANCED
    private var activeBufferProfile = PlaybackBufferProfile.BALANCED
    private lateinit var gameMatchupHeading: TextView
    private lateinit var gameMatchupSidebar: LinearLayout
    private var fantasyDataSource: FantasyDataSource = FixtureFantasyDataSource()
    private var fantasySourceLabel = "Sample fixtures"
    private var fantasySourceStatus = "Sample fantasy data active"
    private var recapFilter = FantasyRecapFilter.ALL
    private var recapMode = FantasyRecapMode.LIVE
    private var expandedTab = GameDayTab.MATCHUP
    private val expandedTabControls = mutableMapOf<GameDayTab, Button>()

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var externalSubtitleView: SubtitleView
    private lateinit var root: LinearLayout
    private lateinit var content: FrameLayout
    private lateinit var nav: LinearLayout
    private val navDestinations = mutableMapOf<Screen, Button>()
    private lateinit var gameScreen: View
    private lateinit var guideScreen: View
    private lateinit var moviesScreen: View
    private lateinit var seriesScreen: View
    private lateinit var settingsScreen: View
    private lateinit var expandedScreen: View
    private lateinit var cinemaScreen: FrameLayout
    private lateinit var islandOverlay: LinearLayout
    private var islandSettings = FantasyIslandSettings()
    private var scoreAlertMode = FantasyScoreAlertMode.FANTASY_ONLY
    private var scoreAlertView: View? = null
    private lateinit var scoreAlertButton: Button
    private val dismissScoreAlert = Runnable { clearScoreAlert() }
    private lateinit var expandedPlaybackStatus: TextView
    private lateinit var expandedRetryButton: Button
    private lateinit var mediaPlayerScreen: View
    private lateinit var playerHost: FrameLayout
    private lateinit var cardVideoSlot: FrameLayout
    private lateinit var guideVideoSlot: FrameLayout
    private lateinit var expandedVideoSlot: FrameLayout
    private lateinit var expandedGuideButton: Button
    private lateinit var expandedSidebarContent: LinearLayout
    private lateinit var openSubtitlesSessionStatus: TextView
    private lateinit var openSubtitlesSessionButton: Button
    private lateinit var clearOpenSubtitlesSessionButton: Button
    private lateinit var geminiSessionStatus: TextView
    private lateinit var geminiSessionButton: Button
    private lateinit var clearGeminiSessionButton: Button
    private lateinit var tmdbSessionStatus: TextView
    private lateinit var tmdbSessionButton: Button
    private lateinit var clearTmdbSessionButton: Button
    private var expandedFocusView: View? = null
    private lateinit var mediaPlayerSlot: FrameLayout
    private lateinit var mediaPlayerTitle: TextView
    private lateinit var mediaPlayerStatus: TextView
    private lateinit var mediaPlayerRetryButton: Button
    private lateinit var broadcastFocus: BroadcastFocusFrame
    private lateinit var watchNextList: LinearLayout
    private lateinit var gameStatus: TextView
    private lateinit var guideStatus: TextView
    private lateinit var settingsStatus: TextView
    private lateinit var channelList: LinearLayout
    private lateinit var channelSearchInput: EditText
    private lateinit var channelGroupButton: Button
    private lateinit var guideRows: LinearLayout
    private lateinit var retryButton: Button
    private lateinit var themeButton: Button
    private lateinit var householdStatus: TextView
    private lateinit var householdProfileList: LinearLayout
    private lateinit var householdDeviceList: LinearLayout
    private lateinit var bufferProfileButton: Button
    private lateinit var companionUrlInput: EditText
    private lateinit var companionStatus: TextView
    private lateinit var xtreamServerInput: EditText
    private lateinit var xtreamUsernameInput: EditText
    private lateinit var xtreamPasswordInput: EditText
    private lateinit var xtreamRememberInput: CheckBox
    private lateinit var xtreamLoginButton: Button
    private lateinit var refreshXtreamButton: Button
    private lateinit var xtreamStatus: TextView
    private lateinit var sleeperLeagueInput: EditText
    private lateinit var sleeperRosterInput: EditText
    private lateinit var fantasyConnectButton: Button
    private lateinit var fantasyStatusLabel: TextView
    private var yahooClientId: String? = null
    private lateinit var yahooAuthStatus: TextView
    private var yahooAuthMessage = "Not signed in"
    private var yahooAttempt: YahooAuthorizationAttempt? = null
    private var yahooPendingClientId: String? = null
    private var yahooSession: YahooTokens? = null
    private val yahooAuthGate = RequestGate()
    private var selectedChannelGroup = ChannelFilter.ALL_GROUP
    private var excludeAdultChannels = true
    private var playerHostTarget: FrameLayout? = null
    private val externalCaptionTimeline = CaptionCueTimeline()
    private var externalCaptionLanguage: SubtitleLanguage? = null
    private var externalCaptionTickerScheduled = false
    private var pendingImport: ImportType? = null
    private var pendingTextExport: PendingTextExport? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var networkExecutor = Executors.newSingleThreadExecutor()
    @Volatile
    private var activityDestroyed = false
    private val sourceRequestGate = RequestGate()
    private val guideRequestGate = RequestGate()
    private val connectionCheckGate = RequestGate()
    private val companionRequestGate = RequestGate()
    private val fantasyRequestGate = RequestGate()
    private val automaticFailoverUrls = mutableSetOf<String>()
    private val playbackTimeline = PlaybackTimelineRecorder()
    private var bufferingStartedAtMs = 0L
    private var lastBufferingDurationMs = 0L
    private var bufferingStallChecks = 0
    private var playbackAttemptWasReady = false
    private var bufferWarningShown = false
    private val bufferingWatchdog = Runnable { handleBufferingStall() }
    private val mediaWatchTicker = object : Runnable {
        override fun run() {
            if (screen == Screen.MEDIA_PLAYER && currentMediaId != null) {
                saveCurrentMediaWatchState(refreshUi = false)
                mainHandler.postDelayed(this, MEDIA_WATCH_SAVE_INTERVAL_MS)
            }
        }
    }

    private val externalCaptionTicker = object : Runnable {
        override fun run() {
            externalCaptionTickerScheduled = false
            if (activityDestroyed) return
            renderExternalCaptionCues()
            if (externalCaptionTimeline.hasCues && playerHost.visibility == View.VISIBLE) {
                externalCaptionTickerScheduled = true
                mainHandler.postDelayed(this, EXTERNAL_CAPTION_TICK_MS)
            }
        }
    }

    private enum class ImportType { YAHOO_SNAPSHOT, COMMISSIONER, M3U, XMLTV, EXTERNAL_CAPTIONS, LOCAL_WATCH_STATE, LOCAL_METADATA, HOUSEHOLD_BACKUP }

    private data class PendingTextExport(
        val fileName: String,
        val text: String,
        val successMessage: String
    )

    private data class TrackChoice(
        val label: String,
        val language: String?
    )

    private data class ProviderCachePersistence(
        val local: Boolean,
        val external: Boolean
    ) {
        val persisted: Boolean
            get() = local || external
    }

    private val backgroundColor get() = activeRoom.background
    private val surfaceColor get() = activeRoom.surface
    private val surfaceAltColor get() = activeRoom.raised
    private val textColor = { color("#F4F5ED") }
    private val mutedColor = { color(if (activeRoom.id == "league") "#C5B8CF" else "#B6BDB4") }
    private val accentColor = { activeRoom.accent }
    private val myTeamColor = { color(if (activeRoom.id == "league") "#F5C56B" else "#BFF65B") }
    private val opponentColor = { color(if (activeRoom.id == "league") "#D7B77C" else "#C9B9FF") }
    private val warmColor = { color(if (activeRoom.id == "league") "#F3A9FF" else "#FFD36B") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityDestroyed = false
        activeRoom = roomThemes.resolve(readLocalPreference(LOCAL_THEME, KEY_THEME))
        islandSettings = FantasyIslandSettings.decode(readLocalPreference(LOCAL_ISLAND_SETTINGS, KEY_ISLAND_SETTINGS))
        scoreAlertMode = FantasyScoreAlertMode.decode(readLocalPreference(LOCAL_SCORE_ALERT_MODE, KEY_SCORE_ALERT_MODE))
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        val encryptedHouseholdSnapshot = runCatching { localHouseholdStore.load() }.getOrNull()
        val legacyHouseholdSnapshot = encryptedHouseholdSnapshot ?: runCatching {
            legacyLocalHouseholdStore.load()
        }.getOrNull()
        householdDirectory = LocalHouseholdDirectory(
            legacyHouseholdSnapshot ?: defaultHouseholdSnapshot()
        )
        ensureCurrentHouseholdDevice()
        persistHouseholdDirectory()
        watchAuthority = runCatching {
            watchAuthorityStore.load(activeHouseholdProfileId())?.authority
        }.getOrNull() ?: runCatching {
            WatchAuthority.valueOf(readLocalOptional(LOCAL_WATCH_AUTHORITY, KEY_WATCH_AUTHORITY).orEmpty())
        }.getOrDefault(WatchAuthority.LOCAL)
        excludeAdultChannels = readLocalBoolean(LOCAL_EXCLUDE_ADULT, KEY_EXCLUDE_ADULT, true)
        subtitleConsent = SubtitleConsent(
            allowOpenSubtitles = readLocalBoolean(LOCAL_ALLOW_OPEN_SUBTITLES, KEY_ALLOW_OPEN_SUBTITLES, false),
            allowAiTranslation = readLocalBoolean(LOCAL_ALLOW_AI_TRANSLATION, KEY_ALLOW_AI_TRANSLATION, false),
            allowRemoteAi = readLocalBoolean(LOCAL_ALLOW_REMOTE_AI, KEY_ALLOW_REMOTE_AI, false)
        )
        val savedWatchState = LocalStateAccess.read(
            canonical = { localWatchStateRepository.get(LOCAL_WATCH_STATE_ID) },
            fallback = { preferences.getString(KEY_MEDIA_WATCH_STATE, "") }
        ).orEmpty()
        mediaWatchStates = WatchStateCodec.decode(savedWatchState)
        if (savedWatchState.isNotBlank()) {
            LocalStateAccess.write(
                canonical = {
                    localWatchStateRepository.put(
                        LOCAL_WATCH_STATE_ID,
                        savedWatchState,
                        System.currentTimeMillis()
                    )
                },
                fallback = {}
            )
        }
        guideMappings = GuideMatchCodec.decode(
            readLocalPreference(LOCAL_GUIDE_MATCHES_ID, KEY_GUIDE_MATCHES).orEmpty()
        )
        val savedTrackPreferences = PlaybackTrackPreferences.fromStored(
            readLocalOptional(LOCAL_PREFERRED_AUDIO_LANGUAGE, KEY_PREFERRED_AUDIO_LANGUAGE),
            readLocalOptional(LOCAL_PREFERRED_CAPTION_LANGUAGE, KEY_PREFERRED_CAPTION_LANGUAGE)
        )
        preferredAudioLanguage = savedTrackPreferences.audioLanguage
        preferredCaptionLanguage = savedTrackPreferences.captionLanguage
        companionEndpoint = readLocalOptional(LOCAL_COMPANION_URL, KEY_COMPANION_URL)
            ?.let { CompanionEndpointParser.parse(it) }
        bufferProfile = PlaybackBufferProfile.fromKey(
            readLocalOptional(LOCAL_BUFFER_PROFILE, KEY_BUFFER_PROFILE)
        )
        playbackTimeline.setProfileKey(bufferProfile.key)
        loadPlaylistAndGuide()
        createPlayer()
        stylePlaybackControls()
        restoreYahooSnapshot()
        buildUi()
        showScreen(Screen.GAME_DAY)
        restoreXtreamSession()
        restoreSleeperConnection()
        handleAutomationIntent(intent)
        handleYahooCallback(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutomationIntent(intent)
        handleYahooCallback(intent)
    }

    private fun createPlayer() {
        activeBufferProfile = bufferProfile
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setUserAgent("SundayRoom/0.1")
        val dataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                bufferProfile.minBufferMs,
                bufferProfile.maxBufferMs,
                bufferProfile.bufferForPlaybackMs,
                bufferProfile.bufferForPlaybackAfterRebufferMs
            )
            .build()
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(5))
        player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .build().apply {
            playWhenReady = false
            val trackParameters = trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguage(preferredAudioLanguage)
                .setPreferredTextLanguage(preferredCaptionLanguage)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, preferredCaptionLanguage == null)
                .build()
            trackSelectionParameters = trackParameters
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    val wasBuffering = bufferingStartedAtMs != 0L
                    val wasReadyBeforeState = playbackAttemptWasReady
                    recordPlaybackTimelineState(playbackState)
                    when (playbackState) {
                        Player.STATE_BUFFERING -> {
                            if (bufferingStartedAtMs == 0L) {
                                bufferingStartedAtMs = SystemClock.elapsedRealtime()
                                bufferWarningShown = false
                            }
                            setPlaybackStatus(if (wasReadyBeforeState) "Rebuffering · ${playbackTargetName()}" else "Connecting to ${playbackTargetName()}…")
                            scheduleBufferingWatchdog()
                        }
                        Player.STATE_READY -> {
                            if (wasBuffering && wasReadyBeforeState) recordPlaybackTimelineRecovery()
                            playbackAttemptWasReady = true
                            syncCompanionPlaybackState()
                            if (bufferingStartedAtMs != 0L) {
                                lastBufferingDurationMs = SystemClock.elapsedRealtime() - bufferingStartedAtMs
                                bufferingStartedAtMs = 0L
                            }
                            cancelBufferingWatchdog()
                            hidePlaybackRetry()
                            setPlaybackStatus("${playbackTargetName()} · playing")
                        }
                        Player.STATE_ENDED -> {
                            saveCurrentMediaWatchState(forceWatched = true)
                        }
                        Player.STATE_IDLE -> {
                            bufferingStartedAtMs = 0L
                            cancelBufferingWatchdog()
                            if (lastPlaybackError == null) setPlaybackStatus("Ready to play")
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    cancelBufferingWatchdog()
                    if (bufferingStartedAtMs != 0L) {
                        lastBufferingDurationMs = SystemClock.elapsedRealtime() - bufferingStartedAtMs
                        bufferingStartedAtMs = 0L
                    }
                    lastPlaybackError = error.errorCodeName
                    playbackTimeline.recordError(error.errorCodeName)
                    syncCompanionPlaybackState()
                    if (currentMediaId == null && tryAutomaticFailover("Feed unavailable")) return
                    setPlaybackStatus("Unavailable · check the URL or try another feed")
                    showPlaybackRetry()
                }

                override fun onRenderedFirstFrame() {
                    recordPlaybackTimelineFirstFrame()
                }
            })
        }
        playerView = PlayerView(this).apply {
            player = this@MainActivity.player
            useController = false
            controllerShowTimeoutMs = 3_000
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            resizeMode = savedResizeMode()
            setShutterBackgroundColor(backgroundColor)
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        externalSubtitleView = SubtitleView(this).apply {
            setCues(emptyList())
            setApplyEmbeddedStyles(false)
            setFractionalTextSize(0.045f)
            setBottomPaddingFraction(0.08f)
            visibility = View.GONE
            isFocusable = false
            isClickable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    private fun loadPlaylistAndGuide() {
        favoriteUrls = readLocalPreference(LOCAL_FAVORITE_URLS_ID, KEY_FAVORITE_URLS)
            .orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .toSet()
        val playlistSelection = LocalStateRecovery.firstValid(
            listOfNotNull(
                runCatching { localPlaylistRepository.get(LOCAL_PLAYLIST_CACHE_ID) }.getOrNull()
                    ?.let { text -> LocalStateSource.SQLITE to PlaylistStore.decode(text).takeIf { it.isNotEmpty() } },
                readExternalText(PLAYLIST_CACHE_FILE)
                    ?.let { text -> LocalStateSource.EXTERNAL_FALLBACK to PlaylistStore.decode(text).takeIf { it.isNotEmpty() } },
                preferences.getString(KEY_PLAYLIST, null)
                    ?.let { text -> LocalStateSource.LEGACY_PREFERENCES to PlaylistStore.decode(text).takeIf { it.isNotEmpty() } },
                LocalStateSource.ASSET to M3uParser.parse(readAsset("sample.m3u"))
            )
        )
        val loadedPlaylist = playlistSelection?.value.orEmpty()
        if (playlistSelection?.isCanonical == true) retirePlaylistFallbacks()
        playlistChannels = ChannelOrdering.prioritize(
            loadedPlaylist,
            favoriteUrls,
            M3uParser.DEFAULT_MAX_CHANNELS
        )
        if (playlistSelection?.source != LocalStateSource.SQLITE && loadedPlaylist.isNotEmpty() ||
            playlistChannels.size < loadedPlaylist.size
        ) {
            persistPlaylistAsync(playlistChannels)
        }
        val localGuide = runCatching { localGuideRepository.get(LOCAL_GUIDE_CACHE_ID) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
        val externalGuide = readExternalText(GUIDE_CACHE_FILE)?.takeIf { it.isNotBlank() }
        val parsedGuide = LocalStateRecovery.firstValid(
            listOfNotNull(
                localGuide?.let { text ->
                    LocalStateSource.SQLITE to runCatching { XmlTvParser.parse(text) }.getOrNull()
                },
                externalGuide?.let { text ->
                    LocalStateSource.EXTERNAL_FALLBACK to runCatching { XmlTvParser.parse(text) }.getOrNull()
                },
                LocalStateSource.ASSET to runCatching { XmlTvParser.parse(readAsset("sample.xmltv")) }.getOrNull()
            )
        )
        guide = parsedGuide?.value ?: XmlTvGuide(emptyMap(), emptyList())
        if (parsedGuide?.isCanonical == true) {
            deleteExternalFile(GUIDE_CACHE_FILE)
        } else if (parsedGuide?.source == LocalStateSource.EXTERNAL_FALLBACK && externalGuide != null) {
            persistGuideAsync(externalGuide)
        }
        val favoriteUrl = readLocalPreference(LOCAL_FAVORITE_URL_ID, KEY_FAVORITE_URL)
            currentChannel = playlistChannels.firstOrNull { it.url == favoriteUrl }
            ?: playlistChannels.firstOrNull { it.name.contains("RedZone", ignoreCase = true) }
            ?: playlistChannels.firstOrNull()
    }

    private fun externalDataDirectory(): File? = getExternalFilesDirs(null)
        .filterNotNull()
        .onEach { it.mkdirs() }
        .maxByOrNull { it.usableSpace }

    private fun externalDataFile(name: String): File? = externalDataDirectory()?.resolve(name)

    private fun readExternalText(name: String): String? = runCatching {
        externalDataFile(name)?.takeIf { it.isFile }?.readText()
    }.getOrNull()

    private fun writeExternalText(name: String, text: String): Boolean = runCatching {
        val file = externalDataFile(name) ?: return@runCatching false
        file.parentFile?.mkdirs()
        file.writeText(text)
        true
    }.getOrDefault(false)

    private fun deleteExternalFile(name: String) {
        runCatching { externalDataFile(name)?.delete() }
    }

    private fun persistPlaylistAsync(channels: List<PlaylistChannel>) {
        executeNetwork {
            val encoded = PlaylistStore.encode(channels)
            val localSaved = runCatching {
                localPlaylistRepository.put(LOCAL_PLAYLIST_CACHE_ID, encoded, System.currentTimeMillis())
                true
            }.getOrDefault(false)
            val externalSaved = if (localSaved) {
                retirePlaylistFallbacks()
                false
            } else {
                writeExternalText(PLAYLIST_CACHE_FILE, encoded)
            }
            if (localSaved || externalSaved) {
                preferences.edit().remove(KEY_PLAYLIST).apply()
            } else {
                preferences.edit().putString(KEY_PLAYLIST, encoded).apply()
            }
        }
    }

    private fun persistGuideAsync(text: String) {
        executeNetwork {
            val localSaved = runCatching {
                localGuideRepository.put(LOCAL_GUIDE_CACHE_ID, text, System.currentTimeMillis())
                true
            }.getOrDefault(false)
            if (localSaved) {
                deleteExternalFile(GUIDE_CACHE_FILE)
            } else {
                writeExternalText(GUIDE_CACHE_FILE, text)
            }
        }
    }

    private fun retirePlaylistFallbacks() {
        preferences.edit().remove(KEY_PLAYLIST).apply()
        deleteExternalFile(PLAYLIST_CACHE_FILE)
    }

    private fun readLocalPreference(entityId: String, legacyKey: String): String? {
        runCatching { localPreferenceRepository.get(entityId) }
            .getOrNull()
            ?.let { return it }
        val legacyValue = preferences.all[legacyKey]?.toString() ?: return null
        LocalStateAccess.write(
            canonical = {
                localPreferenceRepository.put(entityId, legacyValue, System.currentTimeMillis())
            },
            fallback = {}
        )
        return legacyValue
    }

    private fun readLocalOptional(entityId: String, legacyKey: String): String? =
        readLocalPreference(entityId, legacyKey)?.takeIf { it.isNotBlank() }

    private fun readLocalBoolean(entityId: String, legacyKey: String, default: Boolean): Boolean =
        when (readLocalOptional(entityId, legacyKey)?.lowercase()) {
            "true" -> true
            "false" -> false
            else -> default
        }

    private fun readLocalInt(entityId: String, legacyKey: String, default: Int): Int =
        readLocalOptional(entityId, legacyKey)?.toIntOrNull() ?: default

    private fun saveLocalBoolean(entityId: String, legacyKey: String, value: Boolean) {
        saveLocalPreference(entityId, legacyKey, value.toString())
    }

    private fun saveLocalInt(entityId: String, legacyKey: String, value: Int) {
        saveLocalPreference(entityId, legacyKey, value.toString())
    }

    private fun saveLocalPreference(entityId: String, legacyKey: String, value: String) {
        preferences.edit().putString(legacyKey, value).apply()
        if (LocalStateAccess.write(
                canonical = {
                    localPreferenceRepository.put(entityId, value, System.currentTimeMillis())
                },
                fallback = {}
            ) == LocalStateWriteResult.CANONICAL
        ) {
            preferences.edit().remove(legacyKey).apply()
        }
    }

    private fun clearLocalPreference(entityId: String, legacyKey: String) {
        val saved = LocalStateAccess.write(
            canonical = {
                localPreferenceRepository.put(entityId, "", System.currentTimeMillis())
            },
            fallback = {}
        )
        if (saved == LocalStateWriteResult.CANONICAL) {
            preferences.edit().remove(legacyKey).apply()
        } else {
            preferences.edit().putString(legacyKey, "").apply()
        }
    }

    private fun storageStatus(): String = if (externalDataDirectory() != null) {
        "SQLite local state is canonical · external Shield storage is fallback only"
    } else {
        "SQLite local state is canonical · internal Shield storage"
    }

    private fun executeNetwork(task: () -> Unit) {
        if (activityDestroyed) return
        try {
            networkExecutor.execute(task)
        } catch (_: RejectedExecutionException) {
            if (activityDestroyed) return
            networkExecutor = Executors.newSingleThreadExecutor()
            networkExecutor.execute(task)
        }
    }

    private fun exportLocalWatchState() {
        launchTextExport(
            fileName = "sunday-room-local-state.backup",
            text = LocalWatchStateBackupCodec.encode(mediaWatchStates),
            successMessage = "Saved local watch state backup"
        )
    }

    private fun exportLocalMetadata() {
        val records = runCatching {
            localWatchStateRepository.snapshot() + localPreferenceRepository.snapshot()
        }.getOrElse {
            toast("Local metadata is temporarily unavailable")
            return
        }
        launchTextExport(
            fileName = "sunday-room-local-metadata.backup",
            text = LocalMetadataBackupCodec.encode(records),
            successMessage = "Saved safe local metadata backup"
        )
    }

    private fun exportHouseholdBackup() {
        val createdAtMs = System.currentTimeMillis().coerceAtLeast(0L)
        val artifact = runCatching {
            localHouseholdStore.exportArtifact("local-$createdAtMs", createdAtMs)
        }.getOrNull()
        if (artifact == null) {
            toast("The encrypted household backup is not available")
            return
        }
        launchTextExport(
            fileName = "sunday-room-household.backup",
            text = HouseholdBackupFileCodec.encode(artifact),
            successMessage = "Saved encrypted household backup"
        )
    }

    private fun launchTextExport(fileName: String, text: String, successMessage: String) {
        pendingTextExport = PendingTextExport(fileName, text, successMessage)
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
        startActivityForResult(intent, REQUEST_EXPORT)
    }

    private fun importLocalWatchState(uri: Uri) {
        settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "Reading local watch state backup…"
        executeNetwork {
            val result = runCatching {
                val text = contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var totalBytes = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        if (totalBytes > MAX_LOCAL_BACKUP_BYTES) {
                            throw IllegalArgumentException("backup is too large")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray().toString(Charsets.UTF_8)
                } ?: throw IllegalArgumentException("empty backup file")
                LocalWatchStateBackupCodec.decode(text)
            }
            mainHandler.post {
                if (activityDestroyed) return@post
                result.onSuccess { restored ->
                    confirmLocalRestore(
                        title = "Restore watch state?",
                        message = "This will replace the current local watch progress with ${restored.size} saved record${if (restored.size == 1) "" else "s"}.",
                        confirmLabel = "Restore"
                    ) {
                        mediaWatchStates = restored
                        val encoded = WatchStateCodec.encode(restored)
                        preferences.edit().putString(KEY_MEDIA_WATCH_STATE, encoded).apply()
                        LocalStateAccess.write(
                            canonical = {
                                localWatchStateRepository.put(
                                    LOCAL_WATCH_STATE_ID,
                                    encoded,
                                    System.currentTimeMillis()
                                )
                            },
                            fallback = {}
                        )
                        renderWatchNext()
                        refreshLibraryScreens()
                        settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "${restored.size} local watch states restored"
                        toast("Imported local watch state backup")
                    }
                }.onFailure { error ->
                    settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "Backup failed: ${error.message ?: "invalid file"}"
                    toast("Could not import that local watch state backup")
                }
            }
        }
    }

    private fun importLocalMetadata(uri: Uri) {
        settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "Reading safe local metadata backup…"
        executeNetwork {
            val result = runCatching {
                val text = contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var totalBytes = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        if (totalBytes > MAX_LOCAL_BACKUP_BYTES) {
                            throw IllegalArgumentException("backup is too large")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray().toString(Charsets.UTF_8)
                } ?: throw IllegalArgumentException("empty backup file")
                LocalMetadataBackupCodec.decode(text)
            }
            mainHandler.post {
                if (activityDestroyed) return@post
                result.onSuccess { records ->
                    confirmLocalRestore(
                        title = "Restore safe metadata?",
                        message = "This will merge ${records.size} safe local metadata record${if (records.size == 1) "" else "s"}. Provider credentials, stream URLs, and playback state are excluded.",
                        confirmLabel = "Restore"
                    ) {
                        restoreLocalMetadata(records)
                        settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text =
                            "${records.size} safe local metadata records restored · restart to apply display preferences"
                        toast("Imported safe local metadata backup")
                    }
                }.onFailure { error ->
                    settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text =
                        "Metadata backup failed: ${error.message ?: "invalid file"}"
                    toast("Could not import that local metadata backup")
                }
            }
        }
    }

    private fun importHouseholdBackup(uri: Uri) {
        householdStatus.takeIf { ::householdStatus.isInitialized }?.text = "Reading encrypted household backup…"
        executeNetwork {
            val result = runCatching {
                val text = contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var totalBytes = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        if (totalBytes > MAX_LOCAL_BACKUP_BYTES) {
                            throw IllegalArgumentException("backup is too large")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray().toString(Charsets.UTF_8)
                } ?: throw IllegalArgumentException("empty household backup")
                val artifact = HouseholdBackupFileCodec.decode(text)
                    ?: throw IllegalArgumentException("invalid encrypted household backup")
                val preview = localHouseholdStore.previewArtifact(artifact)
                    ?: throw IllegalArgumentException("backup could not be decrypted on this device")
                artifact to preview
            }
            mainHandler.post {
                if (activityDestroyed) return@post
                result.onSuccess { (artifact, preview) ->
                    showHouseholdRestoreDialog(artifact, preview)
                }.onFailure { error ->
                    renderHouseholdPanel()
                    toast("Could not import that household backup: ${error.message ?: "invalid file"}")
                }
            }
        }
    }

    private fun showHouseholdRestoreDialog(
        artifact: EncryptedBackupArtifact,
        preview: com.sundayroom.app.data.HouseholdDirectoryRestorePreview
    ) {
        if (preview.householdId != householdDirectory.snapshot().householdId) {
            toast("That backup belongs to a different household")
            return
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(4), dp(22), 0)
        }
        form.addView(label("Choose what to merge. Existing local playback and provider data are not touched.", 13f, mutedColor, false))
        form.addView(space(8))
        val profileChecks = preview.profileIds.map { profileId ->
            CheckBox(this).apply {
                text = "Profile: $profileId"
                setTextColor(textColor())
                setTextSize(14f)
                isChecked = true
            }.also { check -> form.addView(check, LinearLayout.LayoutParams(-1, dp(48))) }
        }
        val deviceChecks = preview.deviceIds.map { deviceId ->
            CheckBox(this).apply {
                text = "Device: $deviceId"
                setTextColor(textColor())
                setTextSize(14f)
                isChecked = true
            }.also { check -> form.addView(check, LinearLayout.LayoutParams(-1, dp(48))) }
        }
        AlertDialog.Builder(this)
            .setTitle("Restore household backup")
            .setMessage("Encrypted backup · ${preview.profileIds.size} profiles · ${preview.deviceIds.size} devices")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restore selected") { _, _ ->
                val selection = com.sundayroom.app.data.HouseholdDirectoryRestoreSelection(
                    profileIds = profileChecks.filter { it.isChecked }.map { it.text.toString().removePrefix("Profile: ") }.toSet(),
                    deviceIds = deviceChecks.filter { it.isChecked }.map { it.text.toString().removePrefix("Device: ") }.toSet()
                )
                val restored = runCatching {
                    localHouseholdStore.restoreArtifact(
                        artifact = artifact,
                        current = householdDirectory.snapshot(),
                        selection = selection,
                        changedAtMs = System.currentTimeMillis().coerceAtLeast(0L)
                    )
                }
                restored.onSuccess { snapshot ->
                    if (snapshot == null) {
                        toast("The household backup is no longer available")
                    } else {
                        householdDirectory = LocalHouseholdDirectory(snapshot)
                        watchAuthority = runCatching { watchAuthorityStore.load(activeHouseholdProfileId())?.authority }
                            .getOrNull() ?: WatchAuthority.LOCAL
                        if (::watchAuthorityButton.isInitialized) watchAuthorityButton.text = watchAuthorityLabel()
                        renderHouseholdPanel()
                        toast("Household backup restored")
                    }
                }.onFailure { error ->
                    toast("Could not restore household backup: ${error.message ?: "invalid file"}")
                }
            }
            .show()
    }

    private fun confirmLocalRestore(
        title: String,
        message: String,
        confirmLabel: String,
        onConfirm: () -> Unit
    ) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(confirmLabel) { _, _ -> onConfirm() }
            .show()
    }

    private fun restoreLocalMetadata(records: List<LocalMetadataBackupRecord>) {
        records.forEach { record ->
            when (record.entityType) {
                "watch_state" -> LocalStateAccess.write(
                    canonical = {
                        localWatchStateRepository.put(record.entityId, record.payload, record.changedAtMs)
                    },
                    fallback = {
                        preferences.edit().putString(KEY_MEDIA_WATCH_STATE, record.payload).apply()
                    }
                )
                "user_preferences" -> LocalStateAccess.write(
                    canonical = {
                        localPreferenceRepository.put(record.entityId, record.payload, record.changedAtMs)
                    },
                    fallback = {
                        preferences.edit()
                            .putString(legacyPreferenceKey(record.entityId), record.payload)
                            .apply()
                    }
                )
            }
        }
        runCatching { localWatchStateRepository.get(LOCAL_WATCH_STATE_ID) }
            .getOrNull()
            ?.let { encoded ->
            mediaWatchStates = WatchStateCodec.decode(encoded)
            renderWatchNext()
            refreshLibraryScreens()
        }
    }

    private fun legacyPreferenceKey(entityId: String): String = when (entityId) {
        LOCAL_THEME -> KEY_THEME
        else -> entityId
    }

    private fun buildUi() {
        clearScoreAlert()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            themed { setBackgroundColor(backgroundColor) }
        }
        nav = buildNavigation()
        root.addView(nav, LinearLayout.LayoutParams(-1, dp(54)))
        content = FrameLayout(this).apply {
            themed { setBackgroundColor(backgroundColor) }
        }
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        gameScreen = buildGameScreen()
        guideScreen = buildGuideScreen()
        moviesScreen = buildLibraryScreen(MediaKind.MOVIE)
        seriesScreen = buildLibraryScreen(MediaKind.SERIES)
        settingsScreen = buildSettingsScreen()
        expandedScreen = buildExpandedScreen()
        cinemaScreen = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            contentDescription = "Cinema view"
        }
        mediaPlayerScreen = buildMediaPlayerScreen()
        listOf(gameScreen, guideScreen, moviesScreen, seriesScreen, settingsScreen, expandedScreen, cinemaScreen, mediaPlayerScreen).forEach { view ->
            content.addView(view, FrameLayout.LayoutParams(-1, -1))
        }
        if (::playerHost.isInitialized) {
            (playerHost.parent as? ViewGroup)?.removeView(playerHost)
        } else {
            playerHost = FrameLayout(this).apply {
                setBackgroundColor(Color.TRANSPARENT)
                isFocusable = false
                isFocusableInTouchMode = false
                isClickable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                addView(playerView, FrameLayout.LayoutParams(-1, -1))
                addView(externalSubtitleView, FrameLayout.LayoutParams(-1, -1))
                islandOverlay = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    isFocusable = true
                    isFocusableInTouchMode = true
                    isClickable = true
                    visibility = View.GONE
                    setOnClickListener { showIslandMenu() }
                }
                addView(islandOverlay, FrameLayout.LayoutParams(-2, -2))
            }
        }
        content.addView(playerHost, FrameLayout.LayoutParams(1, 1))
    }

    private fun buildNavigation(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val wide = isWideGameDay()
        setPadding(dp(if (wide) 24 else 8), dp(7), dp(if (wide) 24 else 8), dp(7))
        themed { background = roomPanel(backgroundColor, 0) }
        navDestinations.clear()
        roomWordmark = label(roomTitle(), 19f, accentColor, true).apply {
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        if (wide) addView(roomWordmark, LinearLayout.LayoutParams(0, -1, 1f))
        // Keep the brand available for theme updates when the small screen has
        // only enough horizontal space for navigation.
        listOf(
            Triple(Screen.GAME_DAY, "Game Day", { showScreen(Screen.GAME_DAY) }),
            Triple(Screen.GUIDE, "Live Guide", { openGuide() }),
            Triple(Screen.MOVIES, "Movies", { showScreen(Screen.MOVIES) }),
            Triple(Screen.SERIES, "Series", { showScreen(Screen.SERIES) }),
            Triple(Screen.SETTINGS, "Settings", { showScreen(Screen.SETTINGS) })
        ).forEach { (destination, title, action) ->
            val control = navButton(title, action)
            navDestinations[destination] = control
            val params = if (wide) navButtonParams() else LinearLayout.LayoutParams(0, -1, 1f)
            addView(control, params)
        }
    }

    private fun buildGameScreen(): View {
        val matchup = fantasyDataSource.currentMatchup()
        val scroll = ScrollView(this).apply { isFillViewport = true }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> schedulePlayerHostLayout() }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (isWideGameDay()) 24 else 12), dp(12), dp(if (isWideGameDay()) 24 else 12), dp(28))
        }
        scroll.addView(column)

        val wide = isWideGameDay()
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val headingText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (!wide) headingText.addView(label("Game Day", 24f, textColor, true))
        gameMatchupHeading = label("${matchup.weekLabel} · ${matchup.leagueName}", 13f, mutedColor, false).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        headingText.addView(gameMatchupHeading)
        heading.addView(headingText, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button("Open Live Guide", R.id.shield_open_live_guide) { openGuide() }, LinearLayout.LayoutParams(-2, dp(46)))
        column.addView(heading)
        column.addView(space(10))

        val dashboard = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.TOP
        }
        val broadcastColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        broadcastFocus = BroadcastFocusFrame(this).apply {
            id = R.id.shield_broadcast_surface
            setPadding(dp(3), dp(3), dp(3), dp(3))
            onSelect = { enterExpanded() }
            contentDescription = "RedZone broadcast. Press Select to expand."
            themed {
                background = roomPanel(surfaceColor, 12)
                focusStrokeColor = accentColor()
            }
        }
        cardVideoSlot = BroadcastVideoSlot(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(progressOverlay(), FrameLayout.LayoutParams(-1, -1))
        }
        broadcastFocus.addView(cardVideoSlot, FrameLayout.LayoutParams(-1, -2))
        broadcastColumn.addView(broadcastFocus, LinearLayout.LayoutParams(-1, -2))

        val sourceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(4), dp(5), dp(4))
        }
        val sourceText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sourceText.addView(label("RedZone", 17f, textColor, true))
        gameStatus = label("Ready to play", 12f, mutedColor, false).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        sourceText.addView(gameStatus)
        sourceRow.addView(sourceText, LinearLayout.LayoutParams(0, -2, 1f))
        if (wide) sourceRow.addView(label("Select to expand", 12f, accentColor, true))
        retryButton = button("Retry feed") { retryCurrentOrNextFeed() }.apply { visibility = View.GONE }
        sourceRow.addView(retryButton, LinearLayout.LayoutParams(-2, dp(48)))
        broadcastColumn.addView(sourceRow)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        actions.addView(primaryButton("▶  Play RedZone") { playRedZone() }, LinearLayout.LayoutParams(0, dp(48), 1.25f))
        actions.addView(space(8))
        actions.addView(button("Import M3U") { launchImport(ImportType.M3U) }, LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(space(8))
        actions.addView(button("Settings") { showScreen(Screen.SETTINGS) }, LinearLayout.LayoutParams(0, dp(48), 0.9f))
        broadcastColumn.addView(actions)
        dashboard.addView(broadcastColumn, if (wide) LinearLayout.LayoutParams(0, -2, 0.66f) else LinearLayout.LayoutParams(-1, -2))

        val matchupSidebar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
            themed { background = roomPanel(surfaceColor, 14) }
        }
        gameMatchupSidebar = matchupSidebar
        renderGameMatchupSidebar()
        dashboard.addView(matchupSidebar, if (wide) LinearLayout.LayoutParams(0, -2, 0.34f).apply {
            marginStart = dp(14)
        } else LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })

        column.addView(dashboard)
        column.addView(space(10))
        val matchupActions = LinearLayout(this).apply { orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
        listOf(
            "What do I need?" to { showWhatDoINeed() },
            "Recap relevant plays" to { showFantasyRecap() },
            "Commissioner boards" to { showCommissionerBoard() }
        ).forEachIndexed { index, (title, action) ->
            val params = if (wide) LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                if (index > 0) marginStart = dp(8)
            } else LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(4) }
            matchupActions.addView(button(title, action = action), params)
        }
        column.addView(matchupActions)
        column.addView(space(14))

        val watchNextPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        watchNextPanel.addView(label("Watch next", 24f, textColor, true))
        watchNextPanel.addView(space(6))
        watchNextList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        watchNextPanel.addView(watchNextList)
        column.addView(watchNextPanel)
        column.addView(space(20))

        val playlistPanel = panel()
        playlistPanel.addView(label("REDZONE FEED", 11f, mutedColor, true))
        playlistPanel.addView(label("Select a feed from your playlist", 21f, textColor, true))
        playlistPanel.addView(label("Star channels to keep them at the top of this list. Favorites are restored after restart.", 13f, mutedColor, false))
        playlistPanel.addView(space(8))
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        channelSearchInput = inputField("Search channel or group").apply {
            inputType = InputType.TYPE_CLASS_TEXT
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                    renderChannelList()
                }
                override fun afterTextChanged(editable: Editable?) = Unit
            })
        }
        filterRow.addView(channelSearchInput, LinearLayout.LayoutParams(0, dp(56), 1f))
        filterRow.addView(space(8))
        channelGroupButton = button(selectedChannelGroup) { showGroupPicker() }.apply {
            contentDescription = "Filter channels by group"
            setTextSize(12f)
        }
        filterRow.addView(channelGroupButton, LinearLayout.LayoutParams(dp(180), dp(56)))
        playlistPanel.addView(filterRow)
        playlistPanel.addView(space(8))
        channelList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        playlistPanel.addView(channelList)
        column.addView(playlistPanel)
        column.addView(space(20))

        renderChannelList()
        renderWatchNext()
        return scroll
    }

    private fun buildGuideScreen(): View {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> schedulePlayerHostLayout() }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val side = dp(if (isWideGameDay()) 36 else 16)
            setPadding(side, dp(26), side, dp(42))
        }
        scroll.addView(column)
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val headingText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headingText.addView(label("Live Guide", if (isWideGameDay()) 34f else 26f, textColor, true))
        heading.addView(headingText, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button("Import XMLTV") { launchImport(ImportType.XMLTV) }, LinearLayout.LayoutParams(-2, dp(52)))
        column.addView(heading)
        column.addView(space(14))

        val wide = isWideGameDay()
        val preview = panel().apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        guideVideoSlot = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val previewHeight = if (wide) 144 else 190
        preview.addView(guideVideoSlot, LinearLayout.LayoutParams(if (wide) dp(256) else -1, dp(previewHeight)))
        preview.addView(space(16))
        val previewCopy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        previewCopy.addView(label("GUIDE PREVIEW", 11f, accentColor, true))
        guideStatus = label("Browsing the guide will not retune the current channel.", 20f, textColor, true)
        previewCopy.addView(guideStatus)
        previewCopy.addView(label("Move focus to browse. Press Select to tune.", 13f, mutedColor, false))
        preview.addView(previewCopy, if (wide) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-1, -2))
        column.addView(preview)
        column.addView(space(16))

        val guidePanel = panel()
        guidePanel.addView(label("CHANNEL-BY-TIME", 11f, mutedColor, true))
        val guideHeading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        guideHeading.addView(label("Programme schedule", 24f, textColor, true), LinearLayout.LayoutParams(0, -2, 1f))
        guideHeading.addView(label("←  Browse  →", 12f, mutedColor, false))
        guidePanel.addView(guideHeading)
        guidePanel.addView(space(8))
        guideRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        guidePanel.addView(guideRows)
        column.addView(guidePanel)
        renderGuideRows()
        return scroll
    }

    private fun buildSettingsScreen(): View {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(36), dp(26), dp(36), dp(42))
        }
        scroll.addView(column)
        column.addView(label("SUNDAY ROOM  /  DEVICE SETUP", 11f, mutedColor, true))
        column.addView(label("Settings & media", 34f, textColor, true))
        column.addView(space(16))

        val themePanel = panel()
        themePanel.addView(label("APPEARANCE", 11f, mutedColor, true))
        themePanel.addView(label("Team themes", 22f, accentColor, true))
        themePanel.addView(label("Choose a division and team, SundayRoom Classic or Doo Doo & Chuckles.", 14f, mutedColor, false))
        themeButton = button(activeRoom.name) {
            showRoomThemePicker(this, roomThemes, activeRoom, ::applyRoomTheme)
        }
        themePanel.addView(themeButton, LinearLayout.LayoutParams(-1, dp(54)))
        column.addView(themePanel)
        column.addView(space(16))

        val watchAuthorityPanel = panel()
        watchAuthorityPanel.addView(label("WATCH HISTORY AUTHORITY", 11f, mutedColor, true))
        watchAuthorityPanel.addView(label("Choose which service may become authoritative for this profile.", 20f, textColor, true))
        watchAuthorityPanel.addView(label("Local is the default. Trakt and SIMKL are selection-only until their account connection is configured; changing this never starts a network request.", 14f, mutedColor, false))
        watchAuthorityButton = button(watchAuthorityLabel()) { cycleWatchAuthority() }
        watchAuthorityPanel.addView(watchAuthorityButton, LinearLayout.LayoutParams(-1, dp(54)))
        column.addView(watchAuthorityPanel)
        column.addView(space(16))

        val householdPanel = panel()
        householdPanel.addView(label("ROOM PROFILES & DEVICES", 11f, mutedColor, true))
        householdPanel.addView(label("Make Sunday Room feel like your room", 22f, textColor, true))
        householdPanel.addView(label("Profiles and device selections stay on this device in an Android Keystore-backed encrypted record. Cloud accounts, hosted pairing, and cross-device sync remain optional future gates.", 14f, mutedColor, false))
        householdStatus = label("", 13f, accentColor, true)
        householdPanel.addView(householdStatus)
        householdPanel.addView(space(8))
        householdPanel.addView(label("PROFILES", 10f, mutedColor, true))
        householdProfileList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        householdPanel.addView(householdProfileList)
        householdPanel.addView(space(8))
        householdPanel.addView(button("Add profile") { showAddHouseholdProfileDialog() }, LinearLayout.LayoutParams(-1, dp(54)))
        householdPanel.addView(space(10))
        householdPanel.addView(label("DEVICE INVENTORY", 10f, mutedColor, true))
        householdDeviceList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        householdPanel.addView(householdDeviceList)
        householdPanel.addView(space(4))
        householdPanel.addView(label("Revoked devices remain visible and cannot sync until an explicit re-pairing flow is added.", 12f, mutedColor, false))
        householdPanel.addView(space(10))
        householdPanel.addView(button("Export encrypted household backup") { exportHouseholdBackup() }, LinearLayout.LayoutParams(-1, dp(54)))
        householdPanel.addView(space(6))
        householdPanel.addView(button("Restore encrypted household backup") { launchImport(ImportType.HOUSEHOLD_BACKUP) }, LinearLayout.LayoutParams(-1, dp(54)))
        column.addView(householdPanel)
        renderHouseholdPanel()
        column.addView(space(16))

        val inputPanel = panel()
        inputPanel.addView(label("LIVE INPUTS", 11f, mutedColor, true))
        inputPanel.addView(label("Playlist and XMLTV", 22f, textColor, true))
        inputPanel.addView(label("Source addresses are entered at runtime and are never written to source control or logs.", 14f, mutedColor, false))
        val inputActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        inputActions.addView(button("Import M3U playlist") { launchImport(ImportType.M3U) }, LinearLayout.LayoutParams(0, dp(54), 1f))
        inputActions.addView(space(10))
        inputActions.addView(button("Import XMLTV guide") { launchImport(ImportType.XMLTV) }, LinearLayout.LayoutParams(0, dp(54), 1f))
        inputPanel.addView(inputActions)
        inputPanel.addView(space(8))
        inputPanel.addView(button("Load M3U from URL") { promptForM3uUrl() }, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(button("Preview local DVR plan") { showRecordingPlanner() }, LinearLayout.LayoutParams(-1, dp(54)))
        settingsStatus = label("${playlistChannels.size} playlist channels · ${guide.programs.size} guide programmes", 13f, mutedColor, false)
        inputPanel.addView(settingsStatus)
        inputPanel.addView(label("Audio default: ${preferredAudioLanguage ?: "Auto"} · Captions default: ${preferredCaptionLanguage ?: "Off"}", 13f, mutedColor, false))
        inputPanel.addView(space(8))
        inputPanel.addView(label("CAPTION PERMISSIONS", 11f, mutedColor, true))
        inputPanel.addView(label("Both options are off by default. Enabling them only grants future runtime access; no keys, subtitle files, or provider links are saved.", 13f, mutedColor, false))
        inputPanel.addView(CheckBox(this).apply {
            text = "Allow OpenSubtitles fallback when configured"
            setTextColor(textColor())
            setTextSize(14f)
            isChecked = subtitleConsent.allowOpenSubtitles
            setOnCheckedChangeListener { _, checked ->
                subtitleConsent = subtitleConsent.copy(allowOpenSubtitles = checked)
                saveLocalBoolean(LOCAL_ALLOW_OPEN_SUBTITLES, KEY_ALLOW_OPEN_SUBTITLES, checked)
                toast(if (checked) "OpenSubtitles fallback allowed" else "OpenSubtitles fallback disabled")
            }
        }, LinearLayout.LayoutParams(-1, dp(52)))
        inputPanel.addView(CheckBox(this).apply {
            text = "Allow local AI translation when available"
            setTextColor(textColor())
            setTextSize(14f)
            isChecked = subtitleConsent.allowAiTranslation
            setOnCheckedChangeListener { _, checked ->
                subtitleConsent = subtitleConsent.copy(allowAiTranslation = checked)
                saveLocalBoolean(LOCAL_ALLOW_AI_TRANSLATION, KEY_ALLOW_AI_TRANSLATION, checked)
                toast(if (checked) "Local AI translation allowed" else "Local AI translation disabled")
            }
        }, LinearLayout.LayoutParams(-1, dp(52)))
        inputPanel.addView(CheckBox(this).apply {
            text = "Allow remote AI caption translation"
            setTextColor(textColor())
            setTextSize(14f)
            isChecked = subtitleConsent.allowRemoteAi
            setOnCheckedChangeListener { _, checked ->
                subtitleConsent = subtitleConsent.copy(allowRemoteAi = checked)
                saveLocalBoolean(LOCAL_ALLOW_REMOTE_AI, KEY_ALLOW_REMOTE_AI, checked)
                toast(if (checked) "Remote AI caption translation allowed" else "Remote AI caption translation disabled")
            }
        }, LinearLayout.LayoutParams(-1, dp(52)))
        inputPanel.addView(space(8))
        inputPanel.addView(label("OPENSUBTITLES SESSION", 11f, mutedColor, true))
        inputPanel.addView(label("The API key is memory-only, used only after consent, and cleared when Sunday Room exits.", 13f, mutedColor, false))
        openSubtitlesSessionStatus = label(openSubtitlesSessionStatusText(), 13f, mutedColor, false)
        inputPanel.addView(openSubtitlesSessionStatus)
        openSubtitlesSessionButton = button(openSubtitlesSessionButtonText()) { promptForOpenSubtitlesKey() }
        inputPanel.addView(openSubtitlesSessionButton, LinearLayout.LayoutParams(-1, dp(54)))
        clearOpenSubtitlesSessionButton = button("Clear OpenSubtitles session key") {
            clearOpenSubtitlesSessionKey()
            toast("OpenSubtitles session key cleared")
        }.apply { isEnabled = hasOpenSubtitlesSessionKey() }
        inputPanel.addView(clearOpenSubtitlesSessionButton, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(space(8))
        inputPanel.addView(label("GEMINI CAPTION TRANSLATION", 11f, mutedColor, true))
        inputPanel.addView(label("Optional Dutch- or Spanish-to-English translation for loaded captions. Captions leave the Shield only after both AI permissions are enabled; quotas and charges depend on your Google AI Studio account.", 13f, mutedColor, false))
        geminiSessionStatus = label(geminiSessionStatusText(), 13f, mutedColor, false)
        inputPanel.addView(geminiSessionStatus)
        geminiSessionButton = button(geminiSessionButtonText()) { promptForGeminiKey() }
        inputPanel.addView(geminiSessionButton, LinearLayout.LayoutParams(-1, dp(54)))
        clearGeminiSessionButton = button("Clear Gemini session key") {
            clearGeminiSessionKey()
            toast("Gemini session key cleared")
        }.apply { isEnabled = hasGeminiSessionKey() }
        inputPanel.addView(clearGeminiSessionButton, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(space(8))
        inputPanel.addView(label("TMDB MOVIE METADATA", 11f, mutedColor, true))
        inputPanel.addView(label("Optional runtime-only bearer token for movie details, artwork, release dates, and genres. Metadata refresh never retunes playback.", 13f, mutedColor, false))
        tmdbSessionStatus = label(tmdbSessionStatusText(), 13f, mutedColor, false)
        inputPanel.addView(tmdbSessionStatus)
        tmdbSessionButton = button(tmdbSessionButtonText()) { promptForTmdbToken() }
        inputPanel.addView(tmdbSessionButton, LinearLayout.LayoutParams(-1, dp(54)))
        clearTmdbSessionButton = button("Clear TMDB session token") {
            clearTmdbSession()
            toast("TMDB session token cleared")
        }.apply { isEnabled = hasTmdbSession() }
        inputPanel.addView(clearTmdbSessionButton, LinearLayout.LayoutParams(-1, dp(54)))
        bufferProfileButton = button(bufferProfileLabel()) { cycleBufferProfile() }
        inputPanel.addView(bufferProfileButton, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(label(storageStatus(), 13f, mutedColor, false))
        inputPanel.addView(button("Export local watch state backup") { exportLocalWatchState() }, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(button("Import local watch state backup") { launchImport(ImportType.LOCAL_WATCH_STATE) }, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(button("Export safe local metadata backup") { exportLocalMetadata() }, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(button("Import safe local metadata backup") { launchImport(ImportType.LOCAL_METADATA) }, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(CheckBox(this).apply {
            text = "Exclude adult categories from search and guide"
            setTextColor(textColor())
            setTextSize(14f)
            isChecked = excludeAdultChannels
            setOnCheckedChangeListener { _, checked ->
                excludeAdultChannels = checked
                saveLocalBoolean(LOCAL_EXCLUDE_ADULT, KEY_EXCLUDE_ADULT, checked)
                renderChannelList()
                renderGuideRows()
                toast(if (checked) "Adult categories hidden" else "Adult categories visible")
            }
        }, LinearLayout.LayoutParams(-1, dp(52)))
        column.addView(inputPanel)
        column.addView(space(16))

        val companionPanel = panel()
        companionPanel.addView(label("OPTIONAL PC COMPANION", 11f, mutedColor, true))
        companionPanel.addView(label("Use this PC as a local watch-room server", 22f, textColor, true))
        companionPanel.addView(label("Paste the room link from the PC temp handoff file sundayroom-room-link.txt. Sunday Room sends only channel name, play state, and position; playback never waits for the PC.", 14f, mutedColor, false))
        companionUrlInput = inputField("http://192.168.1.20:57095/?room=…")
        readLocalOptional(LOCAL_COMPANION_URL, KEY_COMPANION_URL)?.let { companionUrlInput.setText(it) }
        companionPanel.addView(companionUrlInput, LinearLayout.LayoutParams(-1, dp(56)))
        companionPanel.addView(space(8))
        companionPanel.addView(button("Test PC companion") { testCompanionConnection() }, LinearLayout.LayoutParams(-1, dp(54)))
        companionPanel.addView(space(6))
        companionPanel.addView(button("Pair this Shield") { pairCompanionDevice() }, LinearLayout.LayoutParams(-1, dp(54)))
        companionStatus = label(
            if (companionEndpoint == null) "Not connected" else "Saved PC companion link",
            13f,
            mutedColor,
            false
        )
        companionPanel.addView(companionStatus)
        column.addView(companionPanel)
        column.addView(space(16))

        val xtreamPanel = panel()
        xtreamPanel.addView(label("XTREAM CODES LOGIN", 11f, mutedColor, true))
        xtreamPanel.addView(label("Load live channels from your provider", 22f, textColor, true))
        xtreamPanel.addView(label("Credentials can be encrypted with Android Keystore and restored after relaunch. XMLTV can still be imported separately.", 14f, mutedColor, false))
        xtreamPanel.addView(label("Enter the provider host only; do not paste credentials or a playlist URL.", 13f, mutedColor, false))
        xtreamPanel.addView(button("Clear saved provider library cache") { clearProviderLibraryCache() }, LinearLayout.LayoutParams(-1, dp(54)))
        xtreamPanel.addView(space(6))
        xtreamServerInput = inputField("https://provider.example:8080")
        xtreamUsernameInput = inputField("Username")
        xtreamPasswordInput = inputField("Password", secret = true)
        xtreamRememberInput = CheckBox(this).apply {
            text = "Remember this login on this Shield"
            setTextColor(textColor())
            setTextSize(14f)
            isChecked = readLocalBoolean(LOCAL_XTREAM_REMEMBER, KEY_XTREAM_REMEMBER, true)
        }
        xtreamPanel.addView(xtreamServerInput, LinearLayout.LayoutParams(-1, dp(56)))
        xtreamPanel.addView(space(8))
        xtreamPanel.addView(xtreamUsernameInput, LinearLayout.LayoutParams(-1, dp(56)))
        xtreamPanel.addView(space(8))
        xtreamPanel.addView(xtreamPasswordInput, LinearLayout.LayoutParams(-1, dp(56)))
        xtreamPanel.addView(space(10))
        xtreamPanel.addView(xtreamRememberInput, LinearLayout.LayoutParams(-1, dp(52)))
        xtreamPanel.addView(space(4))
        xtreamLoginButton = button("Log in and load live channels") { loginToXtream() }
        xtreamPanel.addView(xtreamLoginButton, LinearLayout.LayoutParams(-1, dp(54)))
        xtreamPanel.addView(space(6))
        refreshXtreamButton = button("Refresh provider channels") { refreshXtream() }.apply {
            isEnabled = xtreamSessionActive
        }
        xtreamPanel.addView(refreshXtreamButton, LinearLayout.LayoutParams(-1, dp(54)))
        xtreamPanel.addView(space(6))
        xtreamPanel.addView(button("Forget saved Xtream login") { forgetSavedXtreamLogin() }, LinearLayout.LayoutParams(-1, dp(54)))
        xtreamStatus = label("No Xtream session", 13f, mutedColor, false)
        xtreamPanel.addView(xtreamStatus)
        column.addView(xtreamPanel)
        column.addView(space(16))

        val fantasyPanel = panel()
        fantasyPanel.addView(label("FANTASY DATA", 11f, mutedColor, true))
        fantasyPanel.addView(label("Read-only matchup connection", 22f, textColor, true))
        fantasyPanel.addView(label("Sleeper provides public league, roster, and matchup totals without a token. Play-event recap stays labeled as unavailable until an approved event feed is connected.", 14f, mutedColor, false))
        sleeperLeagueInput = inputField("Sleeper league ID")
        readLocalOptional(LOCAL_SLEEPER_LEAGUE_ID, KEY_SLEEPER_LEAGUE_ID)?.let { sleeperLeagueInput.setText(it) }
        sleeperRosterInput = inputField("Roster ID (optional)")
        readLocalOptional(LOCAL_SLEEPER_ROSTER_ID, KEY_SLEEPER_ROSTER_ID)?.let { sleeperRosterInput.setText(it) }
        fantasyPanel.addView(sleeperLeagueInput, LinearLayout.LayoutParams(-1, dp(56)))
        fantasyPanel.addView(space(8))
        fantasyPanel.addView(sleeperRosterInput, LinearLayout.LayoutParams(-1, dp(56)))
        fantasyPanel.addView(space(8))
        fantasyConnectButton = button("Connect ${FantasyProvider.SLEEPER.label} read-only") { connectSleeperFantasy() }
        fantasyPanel.addView(fantasyConnectButton, LinearLayout.LayoutParams(-1, dp(54)))
        fantasyPanel.addView(space(6))
        fantasyPanel.addView(button("Use sample fantasy fixtures") { useSampleFantasyFixtures() }, LinearLayout.LayoutParams(-1, dp(54)))
        fantasyStatusLabel = label(fantasySourceStatus, 13f, mutedColor, false)
        fantasyPanel.addView(fantasyStatusLabel)
        fantasyPanel.addView(button("Import Yahoo matchup snapshot") { launchImport(ImportType.YAHOO_SNAPSHOT) }, LinearLayout.LayoutParams(-1, dp(54)))
        fantasyPanel.addView(label("Import Yahoo scores from a private JSON export. Manual updates only; automatic refresh requires approved Yahoo authorization.", 13f, mutedColor, false))
        if (applicationContext.packageName == "com.sundayroom.app.tv.preview") {
            fantasyPanel.addView(button("Enter Yahoo Client ID") { showYahooClientIdDialog() }, LinearLayout.LayoutParams(-1, dp(54)))
            fantasyPanel.addView(button("Test Yahoo sign-in") { startYahooSignIn() }, LinearLayout.LayoutParams(-1, dp(54)))
            fantasyPanel.addView(button("Clear Yahoo sign-in") { clearYahooSignIn() }, LinearLayout.LayoutParams(-1, dp(54)))
            yahooAuthStatus = label(yahooAuthMessage, 13f, mutedColor, false)
            fantasyPanel.addView(yahooAuthStatus)
            fantasyPanel.addView(label("Sign-in test only; scores still require a snapshot. Session is cleared when the app process ends.", 13f, mutedColor, false))
        }
        scoreAlertButton = button("Score alerts · ${scoreAlertMode.label}") { chooseScoreAlertMode() }
        fantasyPanel.addView(scoreAlertButton, LinearLayout.LayoutParams(-1, dp(54)))
        column.addView(fantasyPanel)
        column.addView(space(16))

        val samplePanel = panel()
        samplePanel.addView(label("SAMPLE FIXTURE", 11f, mutedColor, true))
        samplePanel.addView(label("Yahoo approval does not block playback work", 21f, textColor, true))
        samplePanel.addView(label("Fantasy scores are clearly labeled sample data. The included HLS fixture is safe for repeatable parser and navigation testing.", 14f, mutedColor, false))
        samplePanel.addView(button("Reload sample fixtures") { reloadSampleFixtures() }, LinearLayout.LayoutParams(-1, dp(54)))
        column.addView(samplePanel)
        return scroll
    }

    private fun showRecordingPlanner() {
        val requests = RecordingPlanner.fromGuide(guide, playlistChannels)
        if (requests.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("No recording window")
                .setMessage("Import a guide and playlist with programmes in the next 24 hours to preview a local DVR plan.")
                .setPositiveButton("Close", null)
                .show()
            return
        }
        val conflicts = RecordingPlanner.conflicts(requests, limit = 5)
        val conflictCount = RecordingPlanner.countConflicts(requests)
        val selected = RecordingPlanner.choose(requests, maxTuners = 1)
        val titlesById = requests.associateBy { it.id }
        val selectedText = selected.take(8).joinToString("\n") { "• ${it.title} · ${it.displayGroup}" }
        val conflictText = conflicts.take(5).joinToString("\n") { conflict ->
            val first = titlesById[conflict.requestId]?.title ?: conflict.requestId
            val second = titlesById[conflict.conflictingRequestId]?.title ?: conflict.conflictingRequestId
            "• $first ↔ $second"
        }
        val details = buildString {
            append("${requests.size} guide windows in the next 24 hours.\n")
            append("Shared one-tuner preview selects ${selected.size} window(s) and finds $conflictCount conflict(s).\n\n")
            append("SELECTED\n")
            append(selectedText)
            if (conflicts.isNotEmpty()) {
                append("\n\nCONFLICTS\n")
                append(conflictText)
            }
            append("\n\nPreview only: no recording file, provider request, or playback change is created.")
        }
        AlertDialog.Builder(this)
            .setTitle("Local DVR plan")
            .setMessage(details)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun buildLibraryScreen(kind: MediaKind): View {
        val sourceCards = if (kind == MediaKind.MOVIE) {
            if (providerLibraryLoaded) libraryMovies else MediaFixtures.movies
        } else {
            if (providerLibraryLoaded) librarySeries else MediaFixtures.series
        }
        val query = if (kind == MediaKind.MOVIE) movieLibraryQuery else seriesLibraryQuery
        val selectedCategory = if (kind == MediaKind.MOVIE) movieLibraryCategory else seriesLibraryCategory
        val categories = if (providerLibraryLoaded) {
            MediaLibraryFilter.categories(sourceCards).take(MAX_LIBRARY_CATEGORIES)
        } else {
            listOf(MediaLibraryFilter.ALL_CATEGORIES)
        }
        val category = selectedCategory.takeIf { it in categories } ?: MediaLibraryFilter.ALL_CATEGORIES
        val filteredCards = MediaLibraryFilter.filter(sourceCards, query, category)
        val visibleCount = if (kind == MediaKind.MOVIE) movieLibraryVisibleCount else seriesLibraryVisibleCount
        val cards = filteredCards.take(visibleCount).map(::applyCatalogMetadata)
        val title = if (kind == MediaKind.MOVIE) "Movies" else "Series"
        val eyebrow = if (providerLibraryLoaded) "YOUR LIBRARY" else "SAMPLE LIBRARY"
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val side = dp(if (isWideGameDay()) 36 else 16)
            setPadding(side, dp(26), side, dp(42))
        }
        scroll.addView(column)

        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val headingText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headingText.addView(label(eyebrow, 11f, mutedColor, true))
        headingText.addView(label(title, 34f, textColor, true))
        heading.addView(headingText, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(label("${filteredCards.size} titles", 14f, mutedColor, true))
        column.addView(heading)
        column.addView(space(14))
        column.addView(
            label(
                if (providerLibraryLoaded) "Select a provider title to view details and play authorized media."
                else "Select a title to view details. These cards are sample metadata until a VOD source is connected.",
                14f,
                mutedColor,
                false
            )
        )
        column.addView(space(14))

        val browsePanel = panel()
        browsePanel.addView(label("FIND IN ${title.uppercase()}", 11f, mutedColor, true))
        val searchRow = LinearLayout(this).apply {
            orientation = if (isWideGameDay()) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val searchActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        val queryInput = EditText(this).apply {
            hint = if (kind == MediaKind.MOVIE) "Search movies" else "Search series"
            setSingleLine(true)
            setText(query)
            themed {
                setTextColor(textColor())
                setHintTextColor(mutedColor())
            }
            textSize = 16f
            isFocusable = true
            isFocusableInTouchMode = true
        }
        searchRow.addView(queryInput, if (isWideGameDay()) LinearLayout.LayoutParams(0, dp(54), 1f) else LinearLayout.LayoutParams(-1, dp(54)))
        searchActions.addView(
            button("Apply search") {
                val newQuery = queryInput.text.toString().trim()
                if (kind == MediaKind.MOVIE) {
                    movieLibraryQuery = newQuery
                    movieLibraryVisibleCount = MAX_LIBRARY_CARDS
                } else {
                    seriesLibraryQuery = newQuery
                    seriesLibraryVisibleCount = MAX_LIBRARY_CARDS
                }
                refreshLibraryScreens()
            },
            LinearLayout.LayoutParams(-2, dp(54))
        )
        searchActions.addView(
            button("Clear") {
                if (kind == MediaKind.MOVIE) {
                    movieLibraryQuery = ""
                    movieLibraryVisibleCount = MAX_LIBRARY_CARDS
                } else {
                    seriesLibraryQuery = ""
                    seriesLibraryVisibleCount = MAX_LIBRARY_CARDS
                }
                refreshLibraryScreens()
            },
            LinearLayout.LayoutParams(-2, dp(54))
        )
        searchRow.addView(searchActions, LinearLayout.LayoutParams(-2, -2))
        browsePanel.addView(searchRow)
        browsePanel.addView(space(8))
        browsePanel.addView(
            button(category) { showLibraryCategoryPicker(kind, categories) },
            LinearLayout.LayoutParams(-1, dp(50))
        )
        val metadataPanel = panel()
        if (cards.isNotEmpty()) {
            when (kind) {
                MediaKind.SERIES -> {
                    metadataPanel.addView(
                        button(
                            if (metadataBatchLoading) {
                                "Refreshing TVmaze for visible series…"
                            } else {
                                "Refresh TVmaze for visible series"
                            }
                        ) { refreshVisibleTvmazeMetadata(cards) }.apply {
                            isEnabled = !metadataBatchLoading
                        },
                        LinearLayout.LayoutParams(-1, dp(54))
                    )
                    metadataPanel.addView(
                        label(
                            "Opt-in refresh · up to $MAX_METADATA_BATCH_SIZE visible titles · cached locally",
                            13f,
                            mutedColor,
                            false
                        )
                    )
                }
                MediaKind.MOVIE -> {
                    metadataPanel.addView(
                        button(
                            if (metadataBatchLoading) {
                                "Refreshing TMDB for visible movies…"
                            } else {
                                "Refresh TMDB for visible movies"
                            }
                        ) { refreshVisibleTmdbMetadata(cards) }.apply {
                            isEnabled = !metadataBatchLoading
                        },
                        LinearLayout.LayoutParams(-1, dp(54))
                    )
                    metadataPanel.addView(
                        label(
                            if (hasTmdbSession()) {
                                "Opt-in refresh · up to $MAX_METADATA_BATCH_SIZE visible titles · cached locally"
                            } else {
                                "Set a TMDB session token in Settings before refreshing movie metadata"
                            },
                            13f,
                            mutedColor,
                            false
                        )
                    )
                }
            }
        }
        browsePanel.addView(
            label("Showing ${cards.size} of ${filteredCards.size} matching titles", 13f, mutedColor, false)
        )
        column.addView(browsePanel)
        column.addView(space(14))

        val providerPanel = panel()
        if (xtreamSessionActive) {
            providerPanel.addView(label("XTREAM LIBRARY", 11f, mutedColor, true))
            providerPanel.addView(label(providerLibraryStatus, 14f, textColor, false))
            providerPanel.addView(
                button(
                    when {
                        providerLibraryCacheLoading -> "Restoring saved provider library…"
                        providerLibraryLoading -> "Loading provider library…"
                        providerLibraryLoaded -> "Refresh provider library"
                        else -> "Load provider movies & series"
                    }
                ) { loadProviderLibrary() }.apply { isEnabled = !providerLibraryLoading && !providerLibraryCacheLoading },
                LinearLayout.LayoutParams(-1, dp(54))
            )
            providerPanel.addView(
                button("Clear saved provider library cache") {
                    clearProviderLibraryCache()
                }.apply {
                    isEnabled = providerLibraryCacheAvailable && !providerLibraryLoading && !providerLibraryCacheLoading
                },
                LinearLayout.LayoutParams(-1, dp(54))
            )
            if (!providerLibraryLoaded) {
                column.addView(providerPanel)
                column.addView(space(14))
            }
        }

        if (cards.isEmpty()) {
            column.addView(label("No titles match this search and category.", 16f, mutedColor, false))
            column.addView(space(12))
        }

        if (cards.isNotEmpty()) {
            column.addView(label(if (query.isNotBlank()) "Search results" else category.takeUnless { it == MediaLibraryFilter.ALL_CATEGORIES } ?: "Browse $title", 24f, textColor, true))
            column.addView(space(10))
        }
        val shelfColumns = if (isWideGameDay()) 3 else 1
        cards.chunked(shelfColumns).forEach { shelf ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            shelf.forEachIndexed { index, card ->
                if (index > 0) row.addView(space(12))
                row.addView(libraryTile(card), LinearLayout.LayoutParams(0, -2, 1f))
            }
            // Keep the last row aligned to the same grid without empty focus targets.
            repeat(shelfColumns - shelf.size) {
                row.addView(space(12))
                row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            }
            column.addView(row)
            column.addView(space(12))
        }
        if (cards.isNotEmpty() && cards.size < filteredCards.size) {
            val remaining = filteredCards.size - cards.size
            column.addView(
                button("Show next ${minOf(MAX_LIBRARY_CARDS, remaining)} titles") {
                    if (kind == MediaKind.MOVIE) {
                        movieLibraryVisibleCount += MAX_LIBRARY_CARDS
                    } else {
                        seriesLibraryVisibleCount += MAX_LIBRARY_CARDS
                    }
                    refreshLibraryScreens()
                },
                LinearLayout.LayoutParams(-1, dp(54))
            )
            column.addView(space(12))
        }
        if (cards.isNotEmpty()) {
            column.addView(label("Metadata", 18f, textColor, true))
            column.addView(metadataPanel)
            column.addView(space(14))
        }
        if (xtreamSessionActive && providerLibraryLoaded) {
            column.addView(providerPanel)
            column.addView(space(14))
        }
        return scroll
    }

    private fun libraryTile(card: MediaCard): LinearLayout = panel().apply {
        setPadding(dp(10), dp(10), dp(10), dp(12))
        val watchState = mediaWatchStates[card.id]
        val stateLabel = when {
            watchState?.watched == true -> "Watched on this device"
            watchState != null && watchState.positionMs > 0L -> "Resume at ${formatWatchPosition(watchState.positionMs)}"
            card.progressLabel != null -> card.progressLabel
            else -> "Not started"
        }
        // A typography-first tile is intentional when no locally approved artwork is available.
        // Do not fetch provider artwork URLs automatically: they may embed credentials.
        val tileText = SpannableString("${card.title}\n${card.runtimeLabel}${card.seasonLabel?.let { "  ·  $it" }.orEmpty()}").apply {
            if (card.title.isNotEmpty()) setSpan(RelativeSizeSpan(1.55f), 0, card.title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val open = button(card.title) { showMediaDetails(card) }.apply {
            tag = card.id
            text = tileText
            gravity = Gravity.START or Gravity.BOTTOM
            setPadding(dp(14), dp(12), dp(14), dp(14))
            maxLines = 5
            ellipsize = TextUtils.TruncateAt.END
            contentDescription = "${card.title}, ${card.runtimeLabel}, $stateLabel. Open details"
            themed {
                background = android.graphics.drawable.StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_focused), roomPanel(accentColor(), 10, selected = true))
                    addState(intArrayOf(), android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        intArrayOf(surfaceAltColor, backgroundColor)
                    ).apply {
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(1), Color.argb(70, 255, 255, 255))
                    })
                }
                setTextColor(ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                    intArrayOf(color("#090E18"), textColor())
                ))
            }
        }
        addView(open, LinearLayout.LayoutParams(-1, dp(if (isWideGameDay()) 152 else 112)))
        addView(space(8))
        addView(label(card.subtitle, 13f, mutedColor, false).apply {
            maxLines = 2
            minLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        addView(label(stateLabel, 12f, warmColor, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (watchState != null && watchState.durationMs > 0L) {
            val ratio = if (watchState.watched) 1f else
                (watchState.positionMs.toDouble() / watchState.durationMs.toDouble()).coerceIn(0.0, 1.0).toFloat()
            addView(ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 1000
                progress = (ratio * max).toInt()
                contentDescription = "Watch progress ${(ratio * 100).toInt()} percent"
                themed { progressTintList = ColorStateList.valueOf(accentColor()) }
            }, LinearLayout.LayoutParams(-1, dp(5)))
        } else {
            addView(space(5))
        }
    }

    private fun showLibraryCategoryPicker(kind: MediaKind, categories: List<String>) {
        val selected = if (kind == MediaKind.MOVIE) movieLibraryCategory else seriesLibraryCategory
        val checked = categories.indexOf(selected).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(if (kind == MediaKind.MOVIE) "Movie category" else "Series category")
            .setSingleChoiceItems(categories.toTypedArray(), checked) { dialog, which ->
                val category = categories[which]
                if (kind == MediaKind.MOVIE) {
                    movieLibraryCategory = category
                    movieLibraryVisibleCount = MAX_LIBRARY_CARDS
                } else {
                    seriesLibraryCategory = category
                    seriesLibraryVisibleCount = MAX_LIBRARY_CARDS
                }
                dialog.dismiss()
                refreshLibraryScreens()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun applyCatalogMetadata(card: MediaCard): MediaCard {
        val metadata = catalogMetadata[card.id] ?: return card
        return card.copy(
            subtitle = catalogSubtitleWithMetadata(card.subtitle, metadata),
            description = metadata.overview.ifBlank { card.description },
            logoUrl = metadata.posterUrl ?: card.logoUrl,
            backdropUrl = metadata.backdropUrl ?: card.backdropUrl
        )
    }

    private fun showMediaDetails(card: MediaCard) {
        mediaDetailsDialog?.dismiss()
        mediaPlayerReturnCardId = card.id
        val watchState = mediaWatchStates[card.id]
        val metadata = catalogMetadata[card.id]
        val details = buildString {
            append(card.subtitle)
            append("\n")
            append(card.runtimeLabel)
            card.seasonLabel?.let { append("\n$it") }
            append("\n")
            append(
                when {
                    watchState?.watched == true -> "Watched on this Shield"
                    watchState != null && watchState.positionMs > 0L -> "Local progress at ${formatWatchPosition(watchState.positionMs)}"
                    card.progressLabel != null -> card.progressLabel
                    else -> "Not started"
                }
            )
            append("\n\n")
            append(metadata?.overview?.ifBlank { null } ?: card.description)
            metadata?.let { enriched ->
                if (enriched.releaseDate != null) append("\nRelease: ${enriched.releaseDate}")
                if (enriched.genres.isNotEmpty()) append("\nGenres: ${enriched.genres.joinToString(", ")}")
                append("\n\n${enriched.attribution}")
            }
            append(
                if (card.playbackUrl != null || card.providerSeriesId != null) {
                    "\n\nAuthorized provider media. Playback uses the provider URL returned for this title."
                } else {
                    "\n\nSample metadata only. Connect a VOD-capable source to enable playback."
                }
            )
        }
        val builder = AlertDialog.Builder(this)
            .setTitle(card.title)
            .setMessage(details)
            .setNegativeButton("Close", null)
        if (card.kind == MediaKind.SERIES || card.kind == MediaKind.MOVIE) {
            val providerLabel = if (card.kind == MediaKind.SERIES) "TVmaze" else "TMDB"
            val metadataAction = button(
                when {
                    metadataLoadingCardId == card.id -> "Loading $providerLabel metadata…"
                    metadata != null -> "Refresh $providerLabel metadata"
                    else -> "Load $providerLabel metadata"
                }
            ) {
                if (card.kind == MediaKind.SERIES) loadTvmazeMetadata(card) else loadTmdbMetadata(card)
            }.apply {
                isEnabled = metadataLoadingCardId != card.id
            }
            val actionPanel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(24), dp(4), dp(24), dp(8))
                addView(metadataAction, LinearLayout.LayoutParams(-1, dp(54)))
            }
            builder.setView(actionPanel)
        }
        val watchAction = {
            updateMediaWatchState(
                card,
                if (watchState?.watched == true) MediaWatchState() else MediaWatchState(watched = true)
            )
        }
        when {
            card.playbackUrl != null -> {
                builder.setPositiveButton("Play") { _, _ -> playMedia(card) }
                builder.setNeutralButton(if (watchState?.watched == true) "Reset watched" else "Mark watched") { _, _ -> watchAction() }
            }
            card.providerSeriesId != null -> {
                builder.setPositiveButton("Load episodes") { _, _ -> loadSeriesEpisodes(card) }
                builder.setNeutralButton(if (watchState?.watched == true) "Reset watched" else "Mark watched") { _, _ -> watchAction() }
            }
            else -> {
                builder.setPositiveButton(if (watchState?.watched == true) "Reset watched" else "Mark watched") { _, _ -> watchAction() }
                if (card.kind == MediaKind.SERIES) {
                    builder.setNeutralButton("Open ${card.seasonLabel ?: "season"}") { _, _ ->
                        toast("Episode selector is ready for provider-backed series data")
                    }
                } else if (watchState != null) {
                    builder.setNeutralButton("Clear local state") { _, _ ->
                        updateMediaWatchState(card, null)
                    }
                }
            }
        }
        mediaDetailsDialog = builder.show()
    }

    private fun loadTvmazeMetadata(card: MediaCard) {
        if (card.kind != MediaKind.SERIES || metadataBatchLoading || metadataLoadingCardId == card.id) return
        metadataRequestId += 1
        val requestId = metadataRequestId
        metadataLoadingCardId = card.id
        mediaDetailsDialog?.dismiss()
        toast("Loading TVmaze metadata…")
        executeNetwork {
            val result = runCatching {
                catalogMetadataProvider.lookup(
                    MetadataQuery(
                        stableId = card.id,
                        kind = card.kind,
                        title = card.title
                    )
                )
            }
            mainHandler.post {
                if (activityDestroyed || requestId != metadataRequestId) return@post
                metadataLoadingCardId = null
                result.onSuccess { lookup ->
                    when (lookup) {
                        is MetadataLookup.Found -> {
                            catalogMetadata = catalogMetadata + (card.id to lookup.metadata)
                            refreshLibraryScreens()
                            showMediaDetails(applyCatalogMetadata(card))
                            toast("TVmaze metadata loaded")
                        }
                        MetadataLookup.NotFound -> toast("TVmaze did not find ${card.title}")
                        is MetadataLookup.Unavailable -> toast("TVmaze unavailable · ${lookup.reason}")
                    }
                }.onFailure {
                    toast("TVmaze metadata could not be loaded")
                }
            }
        }
    }

    private fun loadTmdbMetadata(card: MediaCard) {
        if (card.kind != MediaKind.MOVIE || metadataBatchLoading || metadataLoadingCardId == card.id) return
        val provider = tmdbMetadataProvider
        if (provider == null) {
            promptForTmdbToken { loadTmdbMetadata(card) }
            return
        }
        metadataRequestId += 1
        val requestId = metadataRequestId
        metadataLoadingCardId = card.id
        mediaDetailsDialog?.dismiss()
        toast("Loading TMDB metadata…")
        executeNetwork {
            val result = runCatching {
                provider.lookup(
                    MetadataQuery(
                        stableId = card.id,
                        kind = card.kind,
                        title = card.title
                    )
                )
            }
            mainHandler.post {
                if (activityDestroyed || requestId != metadataRequestId) return@post
                metadataLoadingCardId = null
                result.onSuccess { lookup ->
                    when (lookup) {
                        is MetadataLookup.Found -> {
                            catalogMetadata = catalogMetadata + (card.id to lookup.metadata)
                            refreshLibraryScreens()
                            showMediaDetails(applyCatalogMetadata(card))
                            toast("TMDB metadata loaded")
                        }
                        MetadataLookup.NotFound -> toast("TMDB did not find ${card.title}")
                        is MetadataLookup.Unavailable -> toast("TMDB unavailable · ${lookup.reason}")
                    }
                }.onFailure {
                    toast("TMDB metadata could not be loaded")
                }
            }
        }
    }

    private fun refreshVisibleTvmazeMetadata(cards: List<MediaCard>) {
        if (metadataBatchLoading) return
        val targets = cards
            .filter { it.kind == MediaKind.SERIES }
            .take(MAX_METADATA_BATCH_SIZE)
        if (targets.isEmpty()) {
            toast("No visible series titles to refresh")
            return
        }
        metadataRequestId += 1
        val requestId = metadataRequestId
        metadataLoadingCardId = null
        metadataBatchLoading = true
        mediaDetailsDialog?.dismiss()
        refreshLibraryScreens()
        toast("Refreshing TVmaze for ${targets.size} visible series…")
        executeNetwork {
            val found = targets.mapNotNull { card ->
                runCatching {
                    catalogMetadataProvider.lookup(
                        MetadataQuery(
                            stableId = card.id,
                            kind = card.kind,
                            title = card.title
                        )
                    )
                }.getOrNull()?.let { lookup ->
                    (lookup as? MetadataLookup.Found)?.let { card.id to it.metadata }
                }
            }.toMap()
            mainHandler.post {
                if (activityDestroyed || requestId != metadataRequestId) return@post
                metadataBatchLoading = false
                catalogMetadata = catalogMetadata + found
                refreshLibraryScreens()
                toast("TVmaze refresh complete · ${found.size} of ${targets.size} titles found")
            }
        }
    }

    private fun refreshVisibleTmdbMetadata(cards: List<MediaCard>) {
        if (metadataBatchLoading) return
        val provider = tmdbMetadataProvider
        if (provider == null) {
            promptForTmdbToken { refreshVisibleTmdbMetadata(cards) }
            return
        }
        val targets = cards
            .filter { it.kind == MediaKind.MOVIE }
            .take(MAX_METADATA_BATCH_SIZE)
        if (targets.isEmpty()) {
            toast("No visible movies to refresh")
            return
        }
        metadataRequestId += 1
        val requestId = metadataRequestId
        metadataLoadingCardId = null
        metadataBatchLoading = true
        mediaDetailsDialog?.dismiss()
        refreshLibraryScreens()
        toast("Refreshing TMDB for ${targets.size} visible movies…")
        executeNetwork {
            val found = targets.mapNotNull { card ->
                runCatching {
                    provider.lookup(
                        MetadataQuery(
                            stableId = card.id,
                            kind = card.kind,
                            title = card.title
                        )
                    )
                }.getOrNull()?.let { lookup ->
                    (lookup as? MetadataLookup.Found)?.let { card.id to it.metadata }
                }
            }.toMap()
            mainHandler.post {
                if (activityDestroyed || requestId != metadataRequestId) return@post
                metadataBatchLoading = false
                catalogMetadata = catalogMetadata + found
                refreshLibraryScreens()
                toast("TMDB refresh complete · ${found.size} of ${targets.size} titles found")
            }
        }
    }

    private fun updateMediaWatchState(card: MediaCard, state: MediaWatchState?) {
        mediaWatchStates = if (state == null) {
            mediaWatchStates - card.id
        } else {
            mediaWatchStates + (card.id to state)
        }
        preferences.edit()
            .putString(KEY_MEDIA_WATCH_STATE, WatchStateCodec.encode(mediaWatchStates))
            .apply()
        LocalStateAccess.write(
            canonical = {
                localWatchStateRepository.put(
                    LOCAL_WATCH_STATE_ID,
                    WatchStateCodec.encode(mediaWatchStates),
                    System.currentTimeMillis()
                )
            },
            fallback = {}
        )
        renderWatchNext()
        refreshLibraryScreens()
        toast(if (state?.watched == true) "Marked ${card.title} watched" else "Local watch state updated")
    }

    private fun refreshLibraryScreens() {
        if (!::content.isInitialized) return
        val moviesVisible = screen == Screen.MOVIES
        val seriesVisible = screen == Screen.SERIES
        content.removeView(moviesScreen)
        content.removeView(seriesScreen)
        moviesScreen = buildLibraryScreen(MediaKind.MOVIE)
        seriesScreen = buildLibraryScreen(MediaKind.SERIES)
        content.addView(moviesScreen, FrameLayout.LayoutParams(-1, -1))
        content.addView(seriesScreen, FrameLayout.LayoutParams(-1, -1))
        moviesScreen.visibility = if (moviesVisible) View.VISIBLE else View.GONE
        seriesScreen.visibility = if (seriesVisible) View.VISIBLE else View.GONE
        renderWatchNext()
    }

    private fun restoreProviderLibraryCache(credentials: XtreamCredentials) {
        val requestId = nextProviderLibraryRequestId()
        providerLibraryCacheLoading = true
        providerLibraryStatus = "Checking saved provider library…"
        refreshLibraryScreens()
        executeNetwork {
            val cacheSnapshot = runCatching {
                val cacheId = providerLibraryCacheId(credentials)
                val localText = localProviderLibraryCacheRepository.get(cacheId)
                val externalText = readExternalText(PROVIDER_LIBRARY_CACHE_FILE)
                val matching = LocalStateRecovery.firstValid(
                    listOfNotNull(
                        localText?.let { text ->
                            MediaLibraryStore.decode(text)
                                ?.takeIf { cache ->
                                    normalizedProviderServer(cache.server) == normalizedProviderServer(credentials.server) &&
                                        cache.username == credentials.username
                                }
                                ?.let { cache -> LocalStateSource.SQLITE to (text to cache) }
                        },
                        externalText?.let { text ->
                            MediaLibraryStore.decode(text)
                                ?.takeIf { cache ->
                                    normalizedProviderServer(cache.server) == normalizedProviderServer(credentials.server) &&
                                        cache.username == credentials.username
                                }
                                ?.let { cache -> LocalStateSource.EXTERNAL_FALLBACK to (text to cache) }
                        }
                    )
                )
                if (matching?.source == LocalStateSource.EXTERNAL_FALLBACK) {
                    val copiedToSqlite = runCatching {
                        localProviderLibraryCacheRepository.put(
                            cacheId,
                            matching.value.first,
                            matching.value.second.savedAtMs.coerceAtLeast(0L)
                        )
                        true
                    }.getOrDefault(false)
                    if (copiedToSqlite) deleteExternalFile(PROVIDER_LIBRARY_CACHE_FILE)
                } else if (matching?.isCanonical == true) {
                    deleteExternalFile(PROVIDER_LIBRARY_CACHE_FILE)
                }
                Triple(localText != null || externalText != null, matching?.source, matching?.value?.second)
            }.getOrNull()
            val cachePresent = cacheSnapshot?.first == true
            val matchingCache = cacheSnapshot?.third
            val hydratedLibrary = matchingCache?.library?.let { hydrateProviderLibrary(it, credentials) }
            mainHandler.post {
                if (requestId != providerLibraryRequestId || !providerCredentialsMatch(credentials, activeXtreamCredentials)) return@post
                providerLibraryCacheLoading = false
                providerLibraryCacheAvailable = cachePresent
                providerLibraryCacheSavedAtMs = matchingCache?.savedAtMs ?: 0L
                if (hydratedLibrary != null && (hydratedLibrary.movies.isNotEmpty() || hydratedLibrary.series.isNotEmpty())) {
                    libraryMovies = hydratedLibrary.movies
                    librarySeries = hydratedLibrary.series
                    providerLibraryLoaded = true
                    providerLibraryStatus = "Restored ${hydratedLibrary.movies.size} movies · ${hydratedLibrary.series.size} series · ${MediaLibraryStore.ageLabel(providerLibraryCacheSavedAtMs)}"
                } else if (!providerLibraryLoaded) {
                    providerLibraryStatus = if (cachePresent) {
                        "No matching provider library cache · load latest library"
                    } else {
                        "Provider library is not loaded"
                    }
                }
                refreshLibraryScreens()
            }
        }
    }

    private fun hydrateProviderLibrary(library: XtreamLibrary, credentials: XtreamCredentials): XtreamLibrary = library.copy(
        movies = library.movies.map { card ->
            val streamId = card.providerStreamId
            if (streamId.isNullOrBlank()) {
                card
            } else {
                card.copy(
                    playbackUrl = XtreamParser.moviePlaybackUrl(
                        credentials.server,
                        credentials.username,
                        credentials.password,
                        streamId,
                        card.providerExtension ?: "mp4"
                    )
                )
            }
        }
    )

    private fun providerCredentialsMatch(first: XtreamCredentials?, second: XtreamCredentials?): Boolean =
        first != null && second != null &&
            normalizedProviderServer(first.server) == normalizedProviderServer(second.server) &&
            first.username == second.username

    private fun invalidateXtreamRequests() {
        sourceRequestGate.begin()
        if (::xtreamLoginButton.isInitialized) xtreamLoginButton.isEnabled = true
        if (::refreshXtreamButton.isInitialized) refreshXtreamButton.isEnabled = xtreamSessionActive
    }

    private fun nextProviderLibraryRequestId(): Long = synchronized(providerLibraryCacheLock) {
        providerLibraryRequestId += 1
        providerLibraryRequestId
    }

    private fun normalizedProviderServer(server: String): String = runCatching {
        XtreamServerAddress.normalize(server)
    }.getOrElse {
        server.trim().trimEnd('/')
    }.lowercase()

    private fun loadProviderLibrary() {
        if (providerLibraryLoading || providerLibraryCacheLoading) return
        val credentials = activeXtreamCredentials ?: XtreamCredentialStore.load(this)
        if (credentials == null) {
            providerLibraryStatus = "Log in to Xtream before loading the provider library"
            refreshLibraryScreens()
            return
        }
        activeXtreamCredentials = credentials
        val requestId = nextProviderLibraryRequestId()
        providerLibraryLoading = true
        providerLibraryStatus = "Loading provider movies and series…"
        refreshLibraryScreens()
        executeNetwork {
            val result = runCatching {
                XtreamClient().loadLibrary(credentials.server, credentials.username, credentials.password)
            }
            mainHandler.post {
                if (requestId != providerLibraryRequestId || !providerCredentialsMatch(credentials, activeXtreamCredentials)) return@post
                providerLibraryLoading = false
                result.onSuccess { library ->
                    libraryMovies = library.movies
                    librarySeries = library.series
                    providerLibraryLoaded = true
                    movieLibraryVisibleCount = MAX_LIBRARY_CARDS
                    seriesLibraryVisibleCount = MAX_LIBRARY_CARDS
                    val savedAtMs = System.currentTimeMillis()
                    providerLibraryCacheAvailable = true
                    providerLibraryCacheSavedAtMs = savedAtMs
                    providerLibraryStatus = "Loaded ${library.movies.size} movies · ${library.series.size} series · saving cache…"
                    executeNetwork {
                        val saved = synchronized(providerLibraryCacheLock) {
                            if (requestId != providerLibraryRequestId) {
                                null
                            } else {
                                persistProviderLibraryCache(
                                    credentials = credentials,
                                    encoded = MediaLibraryStore.encode(
                                        normalizedProviderServer(credentials.server),
                                        credentials.username,
                                        library,
                                        savedAtMs
                                    ),
                                    savedAtMs = savedAtMs
                                )
                            }
                        }
                        if (saved == null) return@executeNetwork
                        mainHandler.post {
                            if (requestId != providerLibraryRequestId || !providerCredentialsMatch(credentials, activeXtreamCredentials)) return@post
                            providerLibraryCacheAvailable = saved.persisted
                            providerLibraryCacheSavedAtMs = if (saved.persisted) savedAtMs else 0L
                            providerLibraryStatus = when {
                                saved.local && saved.external -> "Loaded ${library.movies.size} movies · ${library.series.size} series · ${MediaLibraryStore.ageLabel(savedAtMs)}"
                                saved.local -> "Loaded ${library.movies.size} movies · ${library.series.size} series · cached locally"
                                saved.external -> "Loaded ${library.movies.size} movies · ${library.series.size} series · cached on external storage"
                                else -> "Loaded ${library.movies.size} movies · ${library.series.size} series · cache unavailable"
                            }
                            refreshLibraryScreens()
                        }
                    }
                    refreshLibraryScreens()
                    toast("Provider library loaded")
                }.onFailure { error ->
                    providerLibraryStatus = "Provider library unavailable · ${error.message ?: "request failed"}"
                    refreshLibraryScreens()
                    toast("Provider library could not be loaded")
                }
            }
        }
    }

    private fun clearProviderLibraryCache() {
        synchronized(providerLibraryCacheLock) {
            providerLibraryRequestId += 1
            deleteProviderLibraryCache(activeXtreamCredentials ?: XtreamCredentialStore.load(this))
        }
        providerLibraryCacheLoading = false
        providerLibraryLoading = false
        providerLibraryCacheAvailable = false
        providerLibraryCacheSavedAtMs = 0L
        providerLibraryStatus = if (providerLibraryLoaded) {
            "Provider library loaded in memory · saved cache cleared"
        } else {
            "Saved provider library cache cleared"
        }
        refreshLibraryScreens()
        toast("Saved provider library cache cleared")
    }

    private fun providerLibraryCacheId(credentials: XtreamCredentials): String =
        "${normalizedProviderServer(credentials.server)}\u001f${credentials.username.trim()}"

    private fun persistProviderLibraryCache(
        credentials: XtreamCredentials,
        encoded: String,
        savedAtMs: Long
    ): ProviderCachePersistence {
        val localSaved = runCatching {
            localProviderLibraryCacheRepository.put(
                providerLibraryCacheId(credentials),
                encoded,
                savedAtMs
            )
            true
        }.getOrDefault(false)
        val externalSaved = if (localSaved) {
            deleteExternalFile(PROVIDER_LIBRARY_CACHE_FILE)
            false
        } else {
            writeExternalText(PROVIDER_LIBRARY_CACHE_FILE, encoded)
        }
        return ProviderCachePersistence(
            local = localSaved,
            external = externalSaved
        )
    }

    private fun deleteProviderLibraryCache(credentials: XtreamCredentials?) {
        if (credentials != null) {
            runCatching {
                localProviderLibraryCacheRepository.delete(
                    providerLibraryCacheId(credentials),
                    System.currentTimeMillis()
                )
            }
        }
        deleteExternalFile(PROVIDER_LIBRARY_CACHE_FILE)
    }

    private fun loadSeriesEpisodes(card: MediaCard) {
        val seriesId = card.providerSeriesId ?: return
        val credentials = activeXtreamCredentials ?: XtreamCredentialStore.load(this)
        if (credentials == null) {
            toast("Log in to Xtream before loading episodes")
            return
        }
        toast("Loading episodes for ${card.title}…")
        executeNetwork {
            val result = runCatching {
                XtreamClient().loadSeriesEpisodes(
                    credentials.server,
                    credentials.username,
                    credentials.password,
                    seriesId
                )
            }
            mainHandler.post {
                result.onSuccess { episodes ->
                    if (episodes.isEmpty()) {
                        toast("No episodes were returned for ${card.title}")
                    } else {
                        showEpisodePicker(card, episodes)
                    }
                }.onFailure {
                    toast("Episodes could not be loaded for ${card.title}")
                }
            }
        }
    }

    private fun showEpisodePicker(card: MediaCard, episodes: List<MediaEpisode>) {
        val labels = episodes.map { episode ->
            listOfNotNull(episode.title, episode.runtimeLabel.takeIf { it != "Runtime unavailable" })
                .joinToString("  ·  ")
        }
        AlertDialog.Builder(this)
            .setTitle("Episodes · ${card.title}")
            .setItems(labels.toTypedArray()) { _, which -> playEpisode(card, episodes[which]) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun playEpisode(series: MediaCard, episode: MediaEpisode) {
        playMedia(
            series.copy(
                id = "${series.id}-${episode.id}",
                title = "${series.title} · ${episode.title}",
                subtitle = series.subtitle,
                description = episode.description.ifBlank { series.description },
                runtimeLabel = episode.runtimeLabel,
                playbackUrl = episode.playbackUrl,
                providerSeriesId = null,
                logoUrl = episode.logoUrl ?: series.logoUrl
            ),
            returnCardId = series.id
        )
    }

    private fun playMedia(card: MediaCard, returnCardId: String? = null) {
        val url = card.playbackUrl ?: return
        mediaPlayerReturnScreen = screen
        mediaPlayerReturnCardId = returnCardId ?: card.id
        subtitleRequestId += 1
        subtitleSearchLoading = false
        currentMediaTitle = card.title
        currentMediaId = card.id
        currentMediaKind = card.kind
        currentChannel = null
        currentPlaybackChannel = null
        currentPlaybackUsesXtream = false
        clearExternalCaptionCues()
        lastPlaybackError = null
        bufferingStartedAtMs = 0L
        cancelBufferingWatchdog()
        hidePlaybackRetry()
        playbackAttemptWasReady = false
        playbackTimeline.startAttempt(PlaybackTimelineSessionKind.VOD)
        mediaPlayerTitle.text = card.title
        mediaPlayerStatus.text = "Connecting to ${card.title}…"
        if (::mediaPlayerRetryButton.isInitialized) mediaPlayerRetryButton.visibility = View.GONE
        playbackTimeline.recordMediaItemChange()
        player.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
        playbackTimeline.recordPrepare()
        player.prepare()
        mediaWatchStates[card.id]?.takeUnless { it.watched }?.positionMs
            ?.takeIf { it > 0L }
            ?.let { player.seekTo(it) }
        player.playWhenReady = true
        showScreen(Screen.MEDIA_PLAYER)
        mainHandler.removeCallbacks(mediaWatchTicker)
        mainHandler.postDelayed(mediaWatchTicker, MEDIA_WATCH_SAVE_INTERVAL_MS)
    }

    private fun saveCurrentMediaWatchState(forceWatched: Boolean = false, refreshUi: Boolean = true) {
        val mediaId = currentMediaId ?: return
        val previous = mediaWatchStates[mediaId] ?: MediaWatchState()
        val duration = player.duration.takeIf { it > 0L } ?: previous.durationMs
        val position = player.currentPosition.coerceAtLeast(0L)
        val watched = forceWatched || previous.watched || (duration > 0L && position >= (duration * 0.9f).toLong())
        val state = previous.copy(positionMs = position, durationMs = duration, watched = watched)
        if (state == previous) return
        mediaWatchStates = mediaWatchStates + (mediaId to state)
        preferences.edit()
            .putString(KEY_MEDIA_WATCH_STATE, WatchStateCodec.encode(mediaWatchStates))
            .apply()
        LocalStateAccess.write(
            canonical = {
                localWatchStateRepository.put(
                    LOCAL_WATCH_STATE_ID,
                    WatchStateCodec.encode(mediaWatchStates),
                    System.currentTimeMillis()
                )
            },
            fallback = {}
        )
        renderWatchNext()
        if (refreshUi && ::moviesScreen.isInitialized) refreshLibraryScreens()
    }

    private fun buildMediaPlayerScreen(): View {
        val frame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(30), dp(26), dp(30), dp(28))
            themed { setBackgroundColor(backgroundColor) }
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        copy.addView(label("SUNDAY ROOM  /  LIBRARY PLAYBACK", 11f, accentColor, true))
        mediaPlayerTitle = label("Provider title", 28f, textColor, true)
        copy.addView(mediaPlayerTitle)
        mediaPlayerStatus = label("Connecting to provider media…", 13f, mutedColor, false)
        copy.addView(mediaPlayerStatus)
        heading.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button("Playback menu") { showPlaybackOptions() }, LinearLayout.LayoutParams(-2, dp(52)))
        heading.addView(space(10))
        heading.addView(button("Back to library") { showScreen(mediaPlayerReturnScreen) }, LinearLayout.LayoutParams(-2, dp(52)))
        frame.addView(heading)
        frame.addView(space(14))
        mediaPlayerSlot = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        frame.addView(mediaPlayerSlot, LinearLayout.LayoutParams(-1, 0, 1f))
        frame.addView(space(10))
        mediaPlayerRetryButton = button("Retry playback") { retryExistingPlayback() }.apply { visibility = View.GONE }
        frame.addView(mediaPlayerRetryButton, LinearLayout.LayoutParams(-1, dp(54)))
        frame.addView(space(10))
        frame.addView(label("BACK returns to the shelf. Playback uses the current Media3 player.", 12f, mutedColor, false))
        return frame
    }

    private fun focusLibraryCard(container: View, cardId: String?): Boolean {
        if (cardId.isNullOrBlank()) return false
        if (container.tag == cardId) return container.requestFocus()
        if (container is ViewGroup) {
            for (index in 0 until container.childCount) {
                if (focusLibraryCard(container.getChildAt(index), cardId)) return true
            }
        }
        return false
    }

    private fun buildExpandedScreen(): View {
        val frame = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(color("#090D12"))
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(8), dp(12))
        }
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        expandedPlaybackStatus = label("Broadcast", 14f, textColor, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        tools.addView(expandedPlaybackStatus, LinearLayout.LayoutParams(0, -2, 1f))
        expandedRetryButton = button("Retry feed") { retryExistingPlayback() }.apply { visibility = View.GONE }
        tools.addView(expandedRetryButton, LinearLayout.LayoutParams(-2, dp(44)))
        tools.addView(button("Fantasy Island") { showScreen(Screen.ISLAND) }, LinearLayout.LayoutParams(-2, dp(44)))
        tools.addView(space(6))
        tools.addView(button("Cinema · full screen") { showScreen(Screen.CINEMA) }, LinearLayout.LayoutParams(-2, dp(44)))
        left.addView(tools)
        left.addView(space(6))
        expandedVideoSlot = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        left.addView(expandedVideoSlot, LinearLayout.LayoutParams(-1, 0, 1f))
        left.addView(space(4))
        left.addView(label("Back to Game Day  ·  Island overlays the broadcast", 12f, mutedColor, false))
        frame.addView(left, LinearLayout.LayoutParams(0, -1, 0.73f))

        val sidebarScroll = ScrollView(this)
        val sidebar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(12), dp(12), dp(12))
        }
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        expandedTabControls.clear()
        listOf(
            GameDayTab.MATCHUP to "Matchup",
            GameDayTab.GUIDE to "Guide",
            GameDayTab.PARTY to "Party"
        ).forEach { (tab, title) ->
            val control = navButton(title) {
                expandedTab = tab
                renderExpandedSidebarTab()
            }.apply { setPadding(dp(4), 0, dp(4), 0); setTextSize(13f) }
            expandedTabControls[tab] = control
            tabs.addView(control, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(6) })
        }
        sidebar.addView(tabs)
        sidebar.addView(space(10))
        expandedSidebarContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sidebar.addView(expandedSidebarContent)
        renderExpandedSidebarTab()
        sidebarScroll.addView(sidebar)
        frame.addView(sidebarScroll, LinearLayout.LayoutParams(0, -1, 0.27f))
        return frame
    }

    private fun renderExpandedSidebarTab() {
        if (!::expandedSidebarContent.isInitialized) return
        val matchup = fantasyDataSource.currentMatchup()
        expandedSidebarContent.removeAllViews()
        expandedTabControls.forEach { (tab, control) -> control.isSelected = tab == expandedTab }
        expandedFocusView = null
        when (expandedTab) {
            GameDayTab.MATCHUP -> {
                expandedSidebarContent.addView(matchupScorecard(matchup))
                expandedSidebarContent.addView(space(8))
                expandedGuideButton = button("Open Live Guide", R.id.shield_open_live_guide) { openGuide() }
                expandedFocusView = expandedGuideButton
                expandedSidebarContent.addView(expandedGuideButton, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(roster(matchup.myTeam, myTeamColor, limit = 3))
                expandedSidebarContent.addView(space(6))
                expandedSidebarContent.addView(roster(matchup.opponent, opponentColor, limit = 3))
                expandedSidebarContent.addView(button("Both rosters") { showFullMatchupRosters() }, LinearLayout.LayoutParams(-1, dp(46)))
                expandedSidebarContent.addView(space(14))
                val needButton = button("What do I need?") { showWhatDoINeed() }
                expandedSidebarContent.addView(needButton, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(button("Recap relevant plays") { showFantasyRecap() }, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(button("Audio & captions") { showPlaybackOptions() }, LinearLayout.LayoutParams(-1, dp(54)))
            }
            GameDayTab.GUIDE -> {
                expandedSidebarContent.addView(label("LIVE GUIDE", 11f, mutedColor, true))
                expandedSidebarContent.addView(label("Browse without changing the current feed", 20f, textColor, true))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(label("The current RedZone stream keeps playing until you press Select on another channel.", 13f, mutedColor, false))
                expandedSidebarContent.addView(space(14))
                expandedGuideButton = button("Open Live Guide", R.id.shield_open_live_guide) { openGuide() }
                expandedFocusView = expandedGuideButton
                expandedSidebarContent.addView(expandedGuideButton, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(button("Back to Matchup") {
                    expandedTab = GameDayTab.MATCHUP
                    renderExpandedSidebarTab()
                }, LinearLayout.LayoutParams(-1, dp(54)))
            }
            GameDayTab.PARTY -> {
                expandedSidebarContent.addView(label("WATCH PARTY", 11f, mutedColor, true))
                expandedSidebarContent.addView(label("Keep the broadcast primary", 20f, textColor, true))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(label("Party controls remain optional in this Shield milestone. Playback, matchup context, and diagnostics stay available without a companion connection.", 13f, mutedColor, false))
                expandedSidebarContent.addView(space(14))
                val streamInfoButton = button("Stream info") { showStreamDiagnostics() }
                expandedFocusView = streamInfoButton
                expandedSidebarContent.addView(streamInfoButton, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(button("Export diagnostics") { exportPlaybackDiagnostics() }, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(button("Reset diagnostics") { resetPlaybackDiagnostics() }, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(button("Save diagnostics for ADB") { savePlaybackDiagnosticsForAdb() }, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
                expandedSidebarContent.addView(button("Open Party Settings") { showScreen(Screen.SETTINGS) }, LinearLayout.LayoutParams(-1, dp(54)))
            }
        }
    }

    private fun showScreen(next: Screen) {
        if (next != screen) clearScoreAlert()
        if (screen == Screen.MEDIA_PLAYER && next != Screen.MEDIA_PLAYER) {
            mainHandler.removeCallbacks(mediaWatchTicker)
            saveCurrentMediaWatchState()
        }
        screen = next
        navDestinations.forEach { (destination, control) -> control.isSelected = destination == next }
        gameScreen.visibility = if (next == Screen.GAME_DAY) View.VISIBLE else View.GONE
        guideScreen.visibility = if (next == Screen.GUIDE) View.VISIBLE else View.GONE
        moviesScreen.visibility = if (next == Screen.MOVIES) View.VISIBLE else View.GONE
        seriesScreen.visibility = if (next == Screen.SERIES) View.VISIBLE else View.GONE
        settingsScreen.visibility = if (next == Screen.SETTINGS) View.VISIBLE else View.GONE
        expandedScreen.visibility = if (next == Screen.EXPANDED) View.VISIBLE else View.GONE
        mediaPlayerScreen.visibility = if (next == Screen.MEDIA_PLAYER) View.VISIBLE else View.GONE
        val fullBroadcast = next == Screen.CINEMA || next == Screen.ISLAND
        cinemaScreen.visibility = if (fullBroadcast) View.VISIBLE else View.GONE
        cinemaScreen.contentDescription = if (next == Screen.ISLAND) "Fantasy Island view" else "Cinema view"
        islandOverlay.visibility = if (next == Screen.ISLAND) View.VISIBLE else View.GONE
        nav.visibility = if (next == Screen.EXPANDED || fullBroadcast || next == Screen.MEDIA_PLAYER) View.GONE else View.VISIBLE
        playerView.isFocusable = next == Screen.CINEMA
        playerView.isFocusableInTouchMode = next == Screen.CINEMA

        when (next) {
            Screen.GAME_DAY -> {
                attachPlayer(cardVideoSlot, expanded = false)
                renderWatchNext()
                mainHandler.postDelayed({
                    if (screen == Screen.GAME_DAY) broadcastFocus.requestFocus()
                }, SCREEN_FOCUS_DELAY_MS)
            }
            Screen.GUIDE -> {
                attachPlayer(guideVideoSlot, expanded = false)
                renderGuideRows()
            }
            Screen.MOVIES -> moviesScreen.post {
                hidePlayerHost()
                if (!focusLibraryCard(moviesScreen, mediaPlayerReturnCardId)) moviesScreen.requestFocus()
                mediaPlayerReturnCardId = null
            }
            Screen.SERIES -> seriesScreen.post {
                hidePlayerHost()
                if (!focusLibraryCard(seriesScreen, mediaPlayerReturnCardId)) seriesScreen.requestFocus()
                mediaPlayerReturnCardId = null
            }
            Screen.SETTINGS -> settingsScreen.post {
                hidePlayerHost()
                settingsScreen.requestFocus()
            }
            Screen.EXPANDED -> {
                expandedPlaybackStatus.text = gameStatus.text
                attachPlayer(expandedVideoSlot, expanded = true)
                scheduleExpandedFocus()
            }
            Screen.CINEMA, Screen.ISLAND -> {
                // Both modes share the exact same full-screen slot. Switching
                // between them only changes overlay visibility and focus.
                attachPlayer(cinemaScreen, expanded = next == Screen.CINEMA)
                playerView.hideController()
                if (next == Screen.ISLAND) {
                    renderFantasyIsland()
                    islandOverlay.requestFocus()
                } else {
                    playerView.requestFocus()
                }
            }
            Screen.MEDIA_PLAYER -> {
                attachPlayer(mediaPlayerSlot, expanded = true)
                mediaPlayerScreen.post { mediaPlayerScreen.requestFocus() }
            }
        }
    }

    private fun renderFantasyIsland() {
        if (!::islandOverlay.isInitialized || screen != Screen.ISLAND) return
        val matchup = fantasyDataSource.currentMatchup()
        val expanded = islandSettings.size == IslandSize.EXPANDED
        val mini = islandSettings.size == IslandSize.MINI
        val smallScreen = resources.configuration.screenHeightDp < 420
        val targetWidth = when (islandSettings.size) {
            IslandSize.MINI -> 204
            IslandSize.COMPACT -> 272
            IslandSize.EXPANDED -> 342
        }
        val width = minOf(dp(targetWidth), (resources.displayMetrics.widthPixels * if (mini) 0.38f else 0.46f).toInt())
        val corner = islandSettings.corner
        val bottom = corner == IslandCorner.BOTTOM_LEFT || corner == IslandCorner.BOTTOM_RIGHT
        val left = corner == IslandCorner.TOP_LEFT || corner == IslandCorner.BOTTOM_LEFT
        val params = FrameLayout.LayoutParams(width.coerceAtLeast(1), -2,
            (if (left) Gravity.START else Gravity.END) or (if (bottom) Gravity.BOTTOM else Gravity.TOP))
        params.setMargins(dp(18), dp(18), dp(18),
            if (bottom) maxOf(dp(24), (resources.displayMetrics.heightPixels * 0.18f).toInt()) else dp(18))
        islandOverlay.layoutParams = params
        islandOverlay.setPadding(dp(if (mini) 7 else 12), dp(if (mini) 3 else 9),
            dp(if (mini) 7 else 12), dp(if (mini) 3 else 9))
        islandOverlay.background = android.graphics.drawable.StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), roomPanel(color("#E9111821"), 14, selected = true))
            addState(intArrayOf(), roomPanel(color("#E9111821"), 14))
        }
        islandOverlay.removeAllViews()
        if (mini) {
            renderMiniIsland(matchup)
            return
        }
        val status = label(matchup.status.label, 10f, warmColor, true).apply { maxLines = 1 }
        islandOverlay.addView(status)
        val scores = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun points(value: Double): String = if (value.isFinite()) scoreLabel(value) else "—"
        listOf(matchup.myTeam to myTeamColor, matchup.opponent to opponentColor).forEach { (team, ink) ->
            val teamCell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(3), dp(3), dp(3), dp(3))
                addView(label(team.name, 12f, textColor, true).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                addView(label(points(team.score), if (expanded) 25f else 21f, ink, true).apply {
                    maxLines = 1
                    if (Build.VERSION.SDK_INT >= 26) setAutoSizeTextTypeUniformWithConfiguration(13, if (expanded) 25 else 21, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                }, LinearLayout.LayoutParams(-1, dp(32)))
                if (expanded && (matchup.status == FantasyDataStatus.SAMPLE || matchup.forecastLabel != null) && team.projectedScore.isFinite()) {
                    addView(label("${matchup.forecastLabel ?: "Proj."} ${points(team.projectedScore)}", 11f, mutedColor, false))
                }
            }
            scores.addView(teamCell, LinearLayout.LayoutParams(0, -2, 1f))
        }
        islandOverlay.addView(scores)
        if (expanded) {
            matchup.snapshotLabel?.let { islandOverlay.addView(label(it, 10f, mutedColor, false)) }
            matchup.myWinProbability?.let { islandOverlay.addView(label("Yahoo win estimate · ${(it * 100).toInt()}%", 11f, mutedColor, false)) }
        }
        val margin = if (matchup.myTeam.score.isFinite() && matchup.opponent.score.isFinite())
            matchupMarginLabel(matchup.myTeam.score, matchup.opponent.score) else "Score unavailable"
        islandOverlay.addView(label(margin, 12f, textColor, true))
        if (expanded && !smallScreen) {
            islandOverlay.addView(roster(matchup.myTeam, myTeamColor, limit = 1))
            islandOverlay.addView(roster(matchup.opponent, opponentColor, limit = 1))
        }
        islandOverlay.addView(label("Select · island controls", 10f, mutedColor, false))
        islandOverlay.contentDescription = "${matchup.status.label}. ${matchup.myTeam.name} ${points(matchup.myTeam.score)}, " +
            "${matchup.opponent.name} ${points(matchup.opponent.score)}. $margin. Select for island controls."
    }

    private fun renderMiniIsland(matchup: FantasyMatchup) {
        val (mine, opponent) = MiniIslandLabels.forTeams(matchup.myTeam.name, matchup.opponent.name)
        val source = label(MiniIslandLabels.source(matchup.status), 9f, warmColor, true).apply {
            maxLines = 1
            gravity = Gravity.CENTER
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, 0)
        }
        islandOverlay.addView(source)
        fun points(value: Double): String = if (value.isFinite()) scoreLabel(value) else "—"
        val scores = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listOf(Triple(mine, matchup.myTeam.score, myTeamColor), Triple(opponent, matchup.opponent.score, opponentColor))
            .forEach { (team, value, ink) ->
                scores.addView(label("$team ${points(value)}", 14f, ink, true).apply {
                    maxLines = 1
                    gravity = Gravity.CENTER
                    setPadding(dp(1), 0, dp(1), 0)
                    if (Build.VERSION.SDK_INT >= 26) setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                    else ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, dp(23), 1f))
            }
        islandOverlay.addView(scores)
        islandOverlay.contentDescription = "Mini Fantasy Island. ${matchup.status.label}. " +
            "${matchup.myTeam.name} ${points(matchup.myTeam.score)}, ${matchup.opponent.name} ${points(matchup.opponent.score)}. " +
            "${matchup.snapshotLabel.orEmpty()}. Select for island controls."
    }

    private fun updateIslandSettings(settings: FantasyIslandSettings) {
        clearScoreAlert()
        islandSettings = settings
        saveLocalPreference(LOCAL_ISLAND_SETTINGS, KEY_ISLAND_SETTINGS, settings.encode())
        renderFantasyIsland()
        islandOverlay.requestFocus()
    }

    private fun chooseIslandCorner() {
        val corners = IslandCorner.entries
        AlertDialog.Builder(this).setTitle("Move Fantasy Island")
            .setSingleChoiceItems(corners.map { it.label }.toTypedArray(), corners.indexOf(islandSettings.corner)) { dialog, which ->
                updateIslandSettings(islandSettings.copy(corner = corners[which]))
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun chooseIslandSize() {
        val sizes = IslandSize.entries
        AlertDialog.Builder(this).setTitle("Fantasy Island size")
            .setSingleChoiceItems(sizes.map { it.label }.toTypedArray(), sizes.indexOf(islandSettings.size)) { dialog, which ->
                dialog.dismiss()
                updateIslandSettings(islandSettings.copy(size = sizes[which]))
            }.setNegativeButton("Cancel", null).show()
    }

    private fun showIslandMenu() {
        if (screen != Screen.ISLAND) return
        val choices = arrayOf(
            "Move · ${islandSettings.corner.label}",
            "Size · ${islandSettings.size.label} (change)",
            "Both rosters",
            "Open Live Guide",
            "Audio, captions & stream info",
            "Cinema · hide Island",
            "Score alerts · ${scoreAlertMode.label}"
        )
        AlertDialog.Builder(this).setTitle("Fantasy Island")
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> chooseIslandCorner()
                    1 -> chooseIslandSize()
                    2 -> showFullMatchupRosters()
                    3 -> openGuide()
                    4 -> showPlaybackOptions()
                    5 -> showScreen(Screen.CINEMA)
                    6 -> chooseScoreAlertMode()
                }
            }.setNegativeButton("Close", null).show()
    }

    private fun scheduleExpandedFocus() {
        val target = expandedFocusView ?: return
        listOf(0L, 250L, 750L, 1500L, 3000L, 5000L).forEach { delayMs ->
            mainHandler.postDelayed({
                if (screen == Screen.EXPANDED && target.isShown &&
                    (delayMs == 0L || expandedScreen.findFocus() == null)) {
                    target.requestFocus()
                }
            }, delayMs)
        }
    }

    private fun openGuide() {
        guideReturnScreen = screen.takeUnless { it == Screen.GUIDE } ?: Screen.GAME_DAY
        showScreen(Screen.GUIDE)
    }

    private fun attachPlayer(slot: FrameLayout, expanded: Boolean) {
        if (playerHostTarget !== slot) playbackTimeline.recordSurfaceMove()
        playerHostTarget = slot
        playerHost.visibility = View.VISIBLE
        playerView.useController = expanded
        playerView.setShutterBackgroundColor(backgroundColor)
        renderExternalCaptionCues()
        scheduleExternalCaptionTicker()
        schedulePlayerHostLayout()
    }

    private fun hidePlayerHost() {
        if (!::playerHost.isInitialized) return
        playerHostTarget = null
        playerHost.visibility = View.GONE
        renderExternalCaptionCues()
    }

    private fun scheduleExternalCaptionTicker() {
        if (activityDestroyed || externalCaptionTickerScheduled || !externalCaptionTimeline.hasCues) return
        externalCaptionTickerScheduled = true
        mainHandler.post(externalCaptionTicker)
    }

    private fun applyExternalCaptionCues(cues: List<CaptionCue>, language: SubtitleLanguage? = null) {
        if (!externalCaptionTimeline.replace(cues)) return
        externalCaptionLanguage = language
        renderExternalCaptionCues()
        scheduleExternalCaptionTicker()
    }

    private fun clearExternalCaptionCues() {
        externalCaptionTimeline.clear()
        externalCaptionLanguage = null
        mainHandler.removeCallbacks(externalCaptionTicker)
        externalCaptionTickerScheduled = false
        renderExternalCaptionCues()
    }

    private fun renderExternalCaptionCues() {
        if (!::externalSubtitleView.isInitialized || !::player.isInitialized) return
        val activeCues = if (::playerHost.isInitialized && playerHost.visibility == View.VISIBLE) {
            externalCaptionTimeline.activeAt(player.currentPosition)
        } else {
            emptyList()
        }
        val mediaCues = activeCues.map { cue -> Cue.Builder().setText(cue.text).build() }
        externalSubtitleView.setCues(mediaCues)
        externalSubtitleView.visibility = if (mediaCues.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun schedulePlayerHostLayout() {
        if (!::playerHost.isInitialized || playerHost.visibility != View.VISIBLE) return
        playerHost.post { positionPlayerHost() }
    }

    private fun positionPlayerHost() {
        if (!::playerHost.isInitialized || playerHost.visibility != View.VISIBLE) return
        val target = playerHostTarget ?: return
        if (!target.isShown || target.width <= 0 || target.height <= 0 || content.width <= 0 || content.height <= 0) {
            target.post { positionPlayerHost() }
            return
        }
        val targetLocation = IntArray(2)
        val contentLocation = IntArray(2)
        target.getLocationOnScreen(targetLocation)
        content.getLocationOnScreen(contentLocation)
        val layoutParams = (playerHost.layoutParams as? FrameLayout.LayoutParams)
            ?: FrameLayout.LayoutParams(target.width, target.height)
        layoutParams.width = target.width
        layoutParams.height = target.height
        layoutParams.leftMargin = targetLocation[0] - contentLocation[0]
        layoutParams.topMargin = targetLocation[1] - contentLocation[1]
        playerHost.layoutParams = layoutParams
        playerHost.bringToFront()
    }

    private fun enterExpanded() {
        if (currentChannel == null) {
            setPlaybackStatus("Choose a feed before expanding the broadcast")
            return
        }
        showScreen(Screen.EXPANDED)
    }

    private fun showWhatDoINeed() {
        val need = FantasyInsights.whatDoINeed(fantasyDataSource.currentMatchup())
        AlertDialog.Builder(this)
            .setTitle("What do I need?")
            .setMessage((listOf(need.summary) + need.assumptions).joinToString("\n\n"))
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showCommissionerBoard() {
        val pages = runCatching {
            openFileInput("commissioner.json").bufferedReader().use { Commissioner.parse(it.readText()) }
        }.getOrDefault(emptyList())
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(14))
            setBackgroundColor(Color.rgb(10, 20, 35))
        }
        val heading = label("Commissioner boards", 20f, accentColor, true)
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(rows) }
        val actions = LinearLayout(this)
        var page = 0
        fun render(index: Int) {
            if (pages.isEmpty()) {
                rows.addView(label("Import the JSON file from SundayRoom Commissioner, or run the Windows installer with your board.", 16f, textColor, false))
                return
            }
            page = (index + pages.size) % pages.size
            val item = pages[page]
            heading.text = "${page + 1} / ${pages.size}    ${item.title}"
            rows.removeAllViews()
            item.lines.forEachIndexed { i, line ->
                val row = label(line, 16f, textColor, i == 0)
                row.setPadding(dp(8), dp(6), dp(8), dp(6))
                if (i % 2 == 0) row.setBackgroundColor(Color.rgb(23, 37, 56))
                rows.addView(row)
            }
            scroll.scrollTo(0, 0)
        }
        val dialog = AlertDialog.Builder(this).setView(panel).create()
        if (pages.size > 1) {
            actions.addView(button("Choose board") {
                AlertDialog.Builder(this)
                    .setTitle("Choose commissioner board")
                    .setSingleChoiceItems(pages.map { it.title }.toTypedArray(), page) { chooser, selected ->
                        chooser.dismiss()
                        render(selected)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }, LinearLayout.LayoutParams(0, dp(52), 1f))
            actions.addView(button("Previous") { render(page - 1) }, LinearLayout.LayoutParams(0, dp(52), 1f))
            actions.addView(button("Next") { render(page + 1) }, LinearLayout.LayoutParams(0, dp(52), 1f))
        }
        actions.addView(button("Import board") {
            try {
                launchImport(ImportType.COMMISSIONER)
                dialog.dismiss()
            } catch (_: android.content.ActivityNotFoundException) {
                pendingImport = null
                toast("No file picker. Use the Windows installer to load boards.")
            }
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        actions.addView(button("Close") { dialog.dismiss() }, LinearLayout.LayoutParams(0, dp(52), 1f))
        panel.addView(heading)
        panel.addView(actions)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        render(0)
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.86).toInt(),
            (resources.displayMetrics.heightPixels * 0.88).toInt())
    }

    private fun importCommissionerBoard(uri: android.net.Uri) {
        executeNetwork {
            val result = runCatching {
                val bytes = contentResolver.openInputStream(uri)!!.use { input ->
                    val out = ByteArrayOutputStream()
                    val block = ByteArray(4096)
                    while (true) {
                        val n = input.read(block)
                        if (n < 0) break
                        require(out.size() + n <= Commissioner.LIMIT)
                        out.write(block, 0, n)
                    }
                    out.toByteArray()
                }
                Commissioner.parse(String(bytes, Charsets.UTF_8))
                openFileOutput("commissioner.tmp", MODE_PRIVATE).use { it.write(bytes) }
                check(getFileStreamPath("commissioner.tmp").renameTo(getFileStreamPath("commissioner.json")))
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    if (result.isFailure) toast("Could not import board. Choose a SundayRoom board JSON file.")
                    showCommissionerBoard()
                }
            }
        }
    }

    private fun showFantasyRecap() {
        val matchup = fantasyDataSource.currentMatchup()
        val recap = fantasyDataSource.currentRecap()
        val relevantPlays = FantasyInsights.relevantPlayRecap(matchup, recap, recapFilter, recapMode)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        var initialFocus: Button? = null
        lateinit var dialog: AlertDialog
        fun redraw() {
            dialog.dismiss()
            showFantasyRecap()
        }
        fun recapControl(title: String, selected: Boolean, action: () -> Unit): Button = button(
            if (selected) "✓ $title" else title,
            action = action
        ).apply {
            setTextSize(12f)
            if (selected && initialFocus == null) initialFocus = this
        }
        content.addView(label("PLAYER-LINKED FANTASY RECAP", 11f, accentColor, true))
        content.addView(label("${matchup.myTeam.name} · ${matchup.opponent.name}", 21f, textColor, true))
        val statusColor = if (recap.status == FantasyDataStatus.STALE) warmColor else mutedColor
        content.addView(label("${recap.status.label} · ${recap.sourceLabel}", 13f, statusColor, true))
        content.addView(label(recap.updatedLabel, 12f, mutedColor, false))
        content.addView(space(12))
        val recapExplanation = when {
            recap.status == FantasyDataStatus.SAMPLE -> "Only plays tied to players in this matchup are shown. Impact is sample math until an approved league feed is connected."
            recap.status == FantasyDataStatus.IMPORTED -> "Imported Yahoo scores do not contain play events. Import a newer snapshot to update totals."
            recap.plays.isEmpty() -> "This provider supplies live matchup totals, but its public API does not provide play-by-play events. The sample recap remains available when selected."
            else -> "Only plays tied to players in this matchup are shown."
        }
        content.addView(label(recapExplanation, 13f, mutedColor, false))
        content.addView(space(12))
        if (recap.playerAttributions.isNotEmpty()) {
            content.addView(label("EXPLICIT PLAYER ATTRIBUTION", 10f, mutedColor, true))
            recap.playerAttributions.take(6).forEach { attribution ->
                content.addView(
                    label(
                        "${attribution.playerName} · ${scoreLabel(attribution.fantasyImpactPoints)} points across ${attribution.eventCount} event${if (attribution.eventCount == 1) "" else "s"}",
                        13f,
                        warmColor,
                        true
                    )
                )
            }
            content.addView(space(12))
        }

        content.addView(label("SPOILER MODE", 10f, mutedColor, true))
        content.addView(label(recapMode.description, 12f, mutedColor, false))
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        modeRow.addView(recapControl("Live", recapMode == FantasyRecapMode.LIVE) {
            recapMode = FantasyRecapMode.LIVE
            redraw()
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        modeRow.addView(space(8))
        modeRow.addView(recapControl("Delayed", recapMode == FantasyRecapMode.DELAYED) {
            recapMode = FantasyRecapMode.DELAYED
            redraw()
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        modeRow.addView(space(8))
        modeRow.addView(recapControl("Final", recapMode == FantasyRecapMode.FINAL) {
            recapMode = FantasyRecapMode.FINAL
            redraw()
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        content.addView(modeRow)
        content.addView(space(10))

        content.addView(label("SHOW PLAYS FROM", 10f, mutedColor, true))
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        filterRow.addView(recapControl("All", recapFilter == FantasyRecapFilter.ALL) {
            recapFilter = FantasyRecapFilter.ALL
            redraw()
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        filterRow.addView(space(8))
        filterRow.addView(recapControl("My players", recapFilter == FantasyRecapFilter.MY_TEAM) {
            recapFilter = FantasyRecapFilter.MY_TEAM
            redraw()
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        filterRow.addView(space(8))
        filterRow.addView(recapControl("Opponent", recapFilter == FantasyRecapFilter.OPPONENT) {
            recapFilter = FantasyRecapFilter.OPPONENT
            redraw()
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        content.addView(filterRow)
        content.addView(space(10))
        if (recap.status != FantasyDataStatus.IMPORTED) {
            content.addView(button("Refresh recap") { refreshFantasyRecap { redraw() } }, LinearLayout.LayoutParams(-1, dp(54)))
        }
        content.addView(space(12))

        if (relevantPlays.isEmpty()) {
            content.addView(label("No player-linked plays match the current mode and filter.", 16f, textColor, true))
        } else {
            relevantPlays.forEachIndexed { index, play ->
                val playCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    themed { background = rounded(surfaceAltColor, dp(12)) }
                }
                playCard.addView(label("${play.periodLabel} · ${play.clockLabel}", 12f, accentColor, true))
                playCard.addView(label(play.headline, 18f, textColor, true))
                playCard.addView(label(play.detail, 13f, mutedColor, false))
                playCard.addView(space(6))
                playCard.addView(label("${play.fantasyImpactLabel} · ${play.team.label} · ${play.linkedPlayers.joinToString(", ")}", 14f, warmColor, true))
                content.addView(playCard, LinearLayout.LayoutParams(-1, -2))
                if (index < relevantPlays.lastIndex) content.addView(space(8))
            }
        }

        scroll.addView(content)
        dialog = AlertDialog.Builder(this)
            .setTitle("Fantasy play recap")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .create()
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.88f).toInt(),
            (resources.displayMetrics.heightPixels * 0.82f).toInt()
        )
        (initialFocus ?: dialog.getButton(AlertDialog.BUTTON_POSITIVE))?.requestFocus()
    }

    private fun refreshFantasyRecap(onComplete: () -> Unit) {
        toast("Refreshing fantasy data…")
        executeNetwork {
            val result = runCatching { fantasyDataSource.refreshRecap() }
            mainHandler.post {
                result.onFailure { toast("Fantasy refresh unavailable; showing the last good data") }
                onComplete()
            }
        }
    }

    override fun onBackPressed() {
        when (screen) {
            Screen.EXPANDED -> showScreen(Screen.GAME_DAY)
            Screen.CINEMA, Screen.ISLAND -> showScreen(Screen.EXPANDED)
            Screen.GUIDE -> showScreen(guideReturnScreen)
            Screen.MOVIES, Screen.SERIES, Screen.SETTINGS -> showScreen(Screen.GAME_DAY)
            Screen.MEDIA_PLAYER -> showScreen(mediaPlayerReturnScreen)
            Screen.GAME_DAY -> super.onBackPressed()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (screen == Screen.ISLAND && event.action == KeyEvent.ACTION_UP &&
            (event.keyCode == KeyEvent.KEYCODE_MENU || event.keyCode == KeyEvent.KEYCODE_INFO)) {
            showIslandMenu()
            return true
        }
        if (screen == Screen.CINEMA) {
            if ((event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER) &&
                !playerView.isControllerFullyVisible) {
                if (event.action == KeyEvent.ACTION_UP) playerView.showController()
                return true
            }
        }
        if ((screen == Screen.MEDIA_PLAYER || screen == Screen.CINEMA || screen == Screen.EXPANDED) && event.action == KeyEvent.ACTION_UP) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MENU,
                KeyEvent.KEYCODE_INFO -> {
                    showPlaybackOptions()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun playChannel(
        channel: PlaylistChannel,
        automaticFailover: Boolean = false,
        restoreFocus: Boolean = true,
        confirmedConnectionInterrupt: Boolean = false
    ) {
        if (!automaticFailover && !confirmedConnectionInterrupt) {
            if (currentPlaybackChannel?.url == channel.url) {
                renderChannelList(focusUrl = channel.url.takeIf { restoreFocus })
                return
            }
            if (xtreamSessionActive && activeXtreamCredentials != null) {
                checkProviderConnectionBeforePlay(channel, restoreFocus)
                return
            }
        }
        if (!automaticFailover) {
            automaticFailoverUrls.clear()
            bufferingStallChecks = 0
        }
        currentChannel = channel
        currentPlaybackChannel = channel
        currentPlaybackUsesXtream = xtreamSessionActive
        subtitleRequestId += 1
        subtitleSearchLoading = false
        clearExternalCaptionCues()
        currentMediaTitle = null
        currentMediaId = null
        currentMediaKind = null
        mainHandler.removeCallbacks(mediaWatchTicker)
        lastPlaybackError = null
        bufferingStartedAtMs = 0L
        cancelBufferingWatchdog()
        if (xtreamSessionActive) {
            val credentials = activeXtreamCredentials
            clearLocalPreference(LOCAL_FAVORITE_URL_ID, KEY_FAVORITE_URL)
            clearLocalPreference(LOCAL_FAVORITE_NAME_ID, KEY_FAVORITE_NAME)
            channel.providerStreamId?.let {
                saveLocalPreference(LOCAL_LAST_PROVIDER_STREAM_ID, KEY_LAST_PROVIDER_STREAM_ID, it)
            } ?: clearLocalPreference(LOCAL_LAST_PROVIDER_STREAM_ID, KEY_LAST_PROVIDER_STREAM_ID)
            credentials?.server?.let {
                saveLocalPreference(LOCAL_LAST_PROVIDER_SERVER, KEY_LAST_PROVIDER_SERVER, it)
            } ?: clearLocalPreference(LOCAL_LAST_PROVIDER_SERVER, KEY_LAST_PROVIDER_SERVER)
            credentials?.username?.let {
                saveLocalPreference(LOCAL_LAST_PROVIDER_USERNAME, KEY_LAST_PROVIDER_USERNAME, it)
            } ?: clearLocalPreference(LOCAL_LAST_PROVIDER_USERNAME, KEY_LAST_PROVIDER_USERNAME)
        } else {
            saveLocalPreference(LOCAL_FAVORITE_URL_ID, KEY_FAVORITE_URL, channel.url)
            saveLocalPreference(LOCAL_FAVORITE_NAME_ID, KEY_FAVORITE_NAME, channel.name)
            clearLocalPreference(LOCAL_LAST_PROVIDER_STREAM_ID, KEY_LAST_PROVIDER_STREAM_ID)
            clearLocalPreference(LOCAL_LAST_PROVIDER_SERVER, KEY_LAST_PROVIDER_SERVER)
            clearLocalPreference(LOCAL_LAST_PROVIDER_USERNAME, KEY_LAST_PROVIDER_USERNAME)
        }
        playbackAttemptWasReady = false
        playbackTimeline.startAttempt(PlaybackTimelineSessionKind.LIVE)
        playbackTimeline.recordMediaItemChange()
        player.setMediaItem(MediaItem.fromUri(Uri.parse(channel.url)))
        playbackTimeline.recordPrepare()
        player.prepare()
        player.playWhenReady = true
        gameStatus.text = "Connecting to ${channel.name}…"
        guideStatus.takeIf { ::guideStatus.isInitialized }?.text = "Tuned to ${channel.name}. Select another guide cell to retune."
        retryButton.text = "Retry feed"
        hidePlaybackRetry()
        renderChannelList(focusUrl = channel.url.takeIf { restoreFocus })
    }

    private fun checkProviderConnectionBeforePlay(channel: PlaylistChannel, restoreFocus: Boolean) {
        val credentials = activeXtreamCredentials ?: run {
            playChannel(channel, restoreFocus = restoreFocus, confirmedConnectionInterrupt = true)
            return
        }
        setPlaybackStatus("Checking provider connections before switching…")
        val requestToken = connectionCheckGate.begin()
        executeNetwork {
            val result = runCatching {
                XtreamClient().loadConnectionStatus(credentials.server, credentials.username, credentials.password)
            }
            mainHandler.post {
                if (!connectionCheckGate.isCurrent(requestToken)) return@post
                result.onSuccess { status ->
                    xtreamConnectionStatus = status
                    applyProviderConnectionDecision(channel, restoreFocus, status)
                }.onFailure {
                    applyProviderConnectionDecision(channel, restoreFocus, xtreamConnectionStatus)
                }
            }
        }
    }

    private fun applyProviderConnectionDecision(
        channel: PlaylistChannel,
        restoreFocus: Boolean,
        status: XtreamConnectionStatus
    ) {
        val decision = XtreamConnectionPolicy.decide(
            status = status,
            sameStream = currentPlaybackChannel?.url == channel.url,
            currentAppOwnsStream = currentPlaybackUsesXtream && currentPlaybackChannel != null
        )
        when (decision) {
            XtreamConnectionDecision.ALLOW -> {
                playChannel(channel, restoreFocus = restoreFocus, confirmedConnectionInterrupt = true)
            }
            XtreamConnectionDecision.SKIP_BUSY -> {
                setPlaybackStatus("Skipped ${channel.name} · provider connections are full")
                renderChannelList(focusUrl = currentPlaybackChannel?.url ?: channel.url)
                toast("Skipped ${channel.name}; all provider connections are in use")
            }
            XtreamConnectionDecision.ASK_TO_INTERRUPT -> showConnectionInterruptDialog(channel, restoreFocus, status)
        }
    }

    private fun showConnectionInterruptDialog(
        channel: PlaylistChannel,
        restoreFocus: Boolean,
        status: XtreamConnectionStatus
    ) {
        val currentName = currentPlaybackChannel?.name ?: "the current stream"
        val usage = connectionUsageLabel(status)
        val dialog = AlertDialog.Builder(this)
            .setTitle("Provider connections are full")
            .setMessage("The provider reports $usage connections in use. Stop $currentName and switch to ${channel.name}? Sunday Room will reuse the current player.")
            .setNegativeButton("Keep current", null)
            .setPositiveButton("Switch feed") { _, _ ->
                playChannel(channel, restoreFocus = restoreFocus, confirmedConnectionInterrupt = true)
            }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.requestFocus()
        }
        dialog.show()
    }

    private fun connectionUsageLabel(status: XtreamConnectionStatus): String = when {
        status.activeConnections != null && status.maxConnections != null && status.maxConnections > 0 ->
            "${status.activeConnections}/${status.maxConnections}"
        status.activeConnections != null ->
            "${status.activeConnections}"
        else ->
            "an unknown number of"
    }

    private fun scheduleBufferingWatchdog() {
        mainHandler.removeCallbacks(bufferingWatchdog)
        mainHandler.postDelayed(bufferingWatchdog, PlaybackResilience.BUFFER_WARNING_MS)
    }

    private fun cancelBufferingWatchdog() {
        mainHandler.removeCallbacks(bufferingWatchdog)
    }

    private fun handleBufferingStall() {
        if (player.playbackState != Player.STATE_BUFFERING || !player.playWhenReady) return
        if (!bufferWarningShown) {
            bufferWarningShown = true
            bufferingStallChecks += 1
            playbackTimeline.recordStall()
            setPlaybackStatus("Still buffering · recovering current feed")
            showPlaybackRetry()
        }
        val elapsed = (SystemClock.elapsedRealtime() - bufferingStartedAtMs).coerceAtLeast(0L)
        val remaining = PlaybackResilience.remainingFailoverDelayMs(elapsed, activeBufferProfile)
        if (remaining > 0L) {
            mainHandler.postDelayed(bufferingWatchdog, remaining)
            return
        }
        if (currentMediaId == null && tryAutomaticFailover("Feed stalled")) return
        setPlaybackStatus("Still buffering · retry or choose another feed")
    }

    private fun hidePlaybackRetry() {
        if (::retryButton.isInitialized) retryButton.visibility = View.GONE
        if (::expandedRetryButton.isInitialized) expandedRetryButton.visibility = View.GONE
        if (::mediaPlayerRetryButton.isInitialized) mediaPlayerRetryButton.visibility = View.GONE
    }

    private fun showPlaybackRetry() {
        if (currentMediaId != null) {
            if (::mediaPlayerRetryButton.isInitialized) mediaPlayerRetryButton.visibility = View.VISIBLE
        } else {
            if (::retryButton.isInitialized) {
                retryButton.text = retryActionLabel()
                retryButton.visibility = View.VISIBLE
            }
            if (::expandedRetryButton.isInitialized) expandedRetryButton.visibility = View.VISIBLE
        }
    }

    private fun retryExistingPlayback() {
        if (player.currentMediaItem == null ||
            player.playbackState !in listOf(Player.STATE_BUFFERING, Player.STATE_IDLE)) {
            toast("The current feed is already ready")
            return
        }
        val isVod = currentMediaId != null
        val resumePosition = player.currentPosition
        // Explicit retry only; keep the same player and MediaItem. Stop before
        // preparing again so a stuck load is released, not duplicated.
        cancelBufferingWatchdog()
        player.stop()
        lastPlaybackError = null
        bufferingStartedAtMs = 0L
        bufferWarningShown = false
        bufferingStallChecks = 0
        automaticFailoverUrls.clear()
        playbackAttemptWasReady = false
        hidePlaybackRetry()
        if (isVod) player.seekTo(resumePosition) else player.seekToDefaultPosition()
        playbackTimeline.startAttempt(if (isVod) PlaybackTimelineSessionKind.VOD else PlaybackTimelineSessionKind.LIVE)
        playbackTimeline.recordPrepare()
        player.prepare()
        player.playWhenReady = true
    }

    private fun retryCurrentOrNextFeed() {
        val current = currentChannel ?: return
        val next = playlistChannels.firstOrNull { candidate ->
            current.name.contains("RedZone", ignoreCase = true) &&
                candidate.name.contains("RedZone", ignoreCase = true) &&
                candidate.url != current.url &&
                candidate.url !in automaticFailoverUrls
        }
        if (next == null) {
            retryExistingPlayback()
            return
        }
        automaticFailoverUrls.add(current.url)
        setPlaybackStatus("Trying ${next.name}…")
        playChannel(next)
    }

    private fun retryActionLabel(): String {
        val current = currentChannel ?: return "Retry feed"
        val hasNextRedZone = current.name.contains("RedZone", ignoreCase = true) &&
            playlistChannels.any { candidate ->
                candidate.name.contains("RedZone", ignoreCase = true) &&
                    candidate.url != current.url &&
                    candidate.url !in automaticFailoverUrls
            }
        return if (hasNextRedZone) "Try another feed" else "Retry feed"
    }

    private fun tryAutomaticFailover(reason: String): Boolean {
        val current = currentChannel ?: return false
        if (!current.name.contains("RedZone", ignoreCase = true)) return false
        automaticFailoverUrls.add(current.url)
        val fallbackOptions = playlistChannels
            .asSequence()
            .filter { channel ->
                channel.name.contains("RedZone", ignoreCase = true) &&
                    channel.url != current.url &&
                    channel.url !in automaticFailoverUrls
            }
            .mapNotNull { channel -> sourceFailoverCandidate(channel)?.let { it to channel } }
            .toList()
        val attemptedSourceIds = playlistChannels
            .asSequence()
            .filter { it.url in automaticFailoverUrls }
            .mapNotNull { sourceFailoverCandidate(it)?.sourceId }
            .toSet()
        val decision = SourceFailoverPlanner.decide(
            SourceFailoverRequest(
                current = sourceFailoverCandidate(current),
                candidates = fallbackOptions.map { it.first },
                attemptedSourceIds = attemptedSourceIds,
                connectionStatus = xtreamConnectionStatus,
                currentAppOwnsStream = currentPlaybackUsesXtream && currentPlaybackChannel != null,
                automaticRecovery = true
            )
        )
        val fallback = fallbackOptions.firstOrNull { it.first == decision.candidate }?.second
        if (decision.action != SourceFailoverAction.SWITCH_SOURCE || fallback == null) {
            if (decision.action == SourceFailoverAction.SKIP_BUSY) {
                setPlaybackStatus("$reason · provider connections are full")
            }
            return false
        }
        playbackTimeline.recordFailover(reason)
        setPlaybackStatus("$reason · trying ${fallback.name}…")
        playChannel(fallback, automaticFailover = true)
        return true
    }

    private fun sourceFailoverCandidate(channel: PlaylistChannel): SourceFailoverCandidate? {
        val sourceId = channel.providerStreamId?.trim().takeUnless { it.isNullOrBlank() }
            ?: channel.id.trim().takeUnless { it.isBlank() }
            ?: return null
        if (sourceId.contains("://")) return null
        val providerId = if (xtreamSessionActive) "xtream" else "m3u"
        return runCatching {
            SourceFailoverCandidate(
                sourceId = sourceId,
                providerId = providerId,
                contentId = StableContentIds.channel(providerId, sourceId),
                kind = if (xtreamSessionActive) ProviderSourceKind.XTREAM else ProviderSourceKind.M3U
            )
        }.getOrNull()
    }

    private fun showPlaybackOptions() {
        val options = arrayOf(
            "Audio: ${selectedTrackLabel(C.TRACK_TYPE_AUDIO, "Auto")}",
            "Captions: ${selectedTrackLabel(C.TRACK_TYPE_TEXT, "Off")}",
            "Video size: ${resizeModeLabel(playerView.resizeMode)}",
            "Stream info",
            "Search OpenSubtitles",
            "Load SRT/VTT file",
            "Translate loaded captions",
            "Clear loaded subtitles",
            "Retry current feed"
        ) + if (screen == Screen.CINEMA) arrayOf("Show Fantasy Island") else emptyArray()
        AlertDialog.Builder(this)
            .setTitle("Playback options · no retune")
            .setMessage("Audio and caption changes apply to the current Media3 player without restarting the stream. Local subtitle files are bounded and used only in memory.")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showAudioChoices()
                    1 -> showCaptionChoices()
                    2 -> showVideoSizeChoices()
                    3 -> showStreamDiagnostics()
                    4 -> searchOpenSubtitles()
                    5 -> launchImport(ImportType.EXTERNAL_CAPTIONS)
                    6 -> {
                        translateLoadedCaptions()
                    }
                    8 -> retryExistingPlayback()
                    9 -> if (screen == Screen.CINEMA) showScreen(Screen.ISLAND)
                    7 -> {
                        if (externalCaptionTimeline.hasCues) {
                            clearExternalCaptionCues()
                            toast("Loaded subtitles cleared")
                        } else {
                            toast("No loaded subtitles")
                        }
                    }
                }
            }
            .show()
    }

    private fun searchOpenSubtitles() {
        if (currentMediaId == null || currentMediaTitle == null || currentMediaKind == null) {
            toast("OpenSubtitles search is available during movie or series playback")
            return
        }
        if (!subtitleConsent.allowOpenSubtitles) {
            toast("Enable OpenSubtitles fallback in Settings first")
            return
        }
        if (!hasOpenSubtitlesSessionKey()) {
            promptForOpenSubtitlesKey { showOpenSubtitlesLanguageChoices() }
            return
        }
        showOpenSubtitlesLanguageChoices()
    }

    private fun showOpenSubtitlesLanguageChoices() {
        val choices = listOf(
            SubtitleLanguage.ENGLISH to "English",
            SubtitleLanguage.SPANISH to "Spanish",
            SubtitleLanguage.DUTCH to "Dutch"
        )
        AlertDialog.Builder(this)
            .setTitle("Search OpenSubtitles")
            .setMessage("Choose the subtitle language. Results are fetched off the UI thread and attach without retuning the current player.")
            .setItems(choices.map { it.second }.toTypedArray()) { _, which ->
                searchOpenSubtitles(choices[which].first)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun searchOpenSubtitles(language: SubtitleLanguage) {
        val stableId = currentMediaId ?: return
        val title = currentMediaTitle ?: return
        val kind = currentMediaKind ?: return
        val key = openSubtitlesSessionKey?.copyOf()
        if (key == null || key.all { it == '\u0000' }) {
            toast("Set an OpenSubtitles session key first")
            return
        }
        val requestId = ++subtitleRequestId
        val consentSnapshot = subtitleConsent
        subtitleSearchLoading = true
        toast("Searching OpenSubtitles…")
        executeNetwork {
            val result = runCatching {
                val transport = HttpOpenSubtitlesApiTransport(key)
                try {
                    CachedSubtitleProvider(
                        upstream = ConsentAwareSubtitleProvider(
                            upstream = OpenSubtitlesProvider(transport),
                            consent = { consentSnapshot }
                        ),
                        cache = openSubtitlesCache
                    ).search(
                        com.sundayroom.app.data.SubtitleSearchQuery(
                            stableId = stableId,
                            kind = kind,
                            title = title,
                            language = language
                        )
                    )
                } finally {
                    transport.clearApiKey()
                }
            }.also {
                key.fill('\u0000')
            }
            mainHandler.post {
                if (activityDestroyed || requestId != subtitleRequestId) return@post
                subtitleSearchLoading = false
                result.onSuccess { lookup ->
                    when (lookup) {
                        is SubtitleLookup.Found -> showOpenSubtitlesCandidates(lookup.result.candidates, lookup.result.attribution)
                        SubtitleLookup.NotFound -> toast("No ${languageLabel(language).lowercase()} OpenSubtitles found")
                        is SubtitleLookup.Unavailable -> toast("OpenSubtitles unavailable · ${lookup.reason}")
                    }
                }.onFailure {
                    toast("OpenSubtitles search failed")
                }
            }
        }
    }

    private fun showOpenSubtitlesCandidates(candidates: List<SubtitleCandidate>, attribution: String) {
        val visibleCandidates = SubtitleCandidateRanking.rank(candidates).take(MAX_SUBTITLE_CANDIDATES_TO_SHOW)
        if (visibleCandidates.isEmpty()) {
            toast("OpenSubtitles returned no usable files")
            return
        }
        val recommended = visibleCandidates.first()
        val labels = visibleCandidates.mapIndexed { index, candidate ->
            if (index == 0) "Recommended · ${subtitleCandidateLabel(candidate)}" else subtitleCandidateLabel(candidate)
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("OpenSubtitles matches")
            .setMessage("$attribution\n\nThe recommended match is ranked locally using source trust, translation flags, and file format. Select a match to download, validate, and attach it in memory. Playback will continue without a retune.")
            .setItems(labels) { _, which -> downloadOpenSubtitleCandidate(visibleCandidates[which]) }
            .setPositiveButton("Use recommended") { _, _ -> downloadOpenSubtitleCandidate(recommended) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun downloadOpenSubtitleCandidate(candidate: SubtitleCandidate) {
        val key = openSubtitlesSessionKey?.copyOf()
        if (key == null || key.all { it == '\u0000' }) {
            toast("Set an OpenSubtitles session key first")
            return
        }
        val requestId = ++subtitleRequestId
        val consentSnapshot = subtitleConsent
        subtitleSearchLoading = true
        toast("Loading ${languageLabel(candidate.language)} captions…")
        executeNetwork {
            val result = runCatching {
                val linkTransport = HttpOpenSubtitlesDownloadLinkTransport(key)
                try {
                    OpenSubtitlesCandidateDownloadService(
                        linkTransport = linkTransport,
                        fileTransport = HttpSubtitleFileDownloadTransport(),
                        consent = { consentSnapshot }
                    ).download(candidate, SubtitleFileFormat.SRT)
                } finally {
                    linkTransport.clearApiKey()
                }
            }.also {
                key.fill('\u0000')
            }
            mainHandler.post {
                if (activityDestroyed || requestId != subtitleRequestId) return@post
                subtitleSearchLoading = false
                updateGeminiSessionControls()
                result.onSuccess { outcome ->
                    when (outcome) {
                        is com.sundayroom.app.data.SubtitleDownloadOutcome.Parsed -> {
                            applyExternalCaptionCues(outcome.result.cues, candidate.language)
                            setPlaybackStatus("${languageLabel(candidate.language)} external captions loaded · playback continues")
                            toast("OpenSubtitles captions loaded without retuning")
                        }
                        is com.sundayroom.app.data.SubtitleDownloadOutcome.Rejected -> {
                            toast("Subtitle file rejected: ${outcome.reason}")
                        }
                        is com.sundayroom.app.data.SubtitleDownloadOutcome.Unavailable -> {
                            toast("OpenSubtitles unavailable · ${outcome.reason}")
                        }
                    }
                }.onFailure {
                    toast("OpenSubtitles captions could not be loaded")
                }
            }
        }
    }

    private fun subtitleCandidateLabel(candidate: SubtitleCandidate): String = listOfNotNull(
        candidate.release?.takeIf { it.isNotBlank() },
        candidate.format?.uppercase(),
        languageLabel(candidate.language),
        "file ${candidate.fileId}",
        "${if (candidate.trustedSource) "trusted" else "community"}${if (candidate.hearingImpaired) " · HI" else ""}"
    ).joinToString(" · ")

    private fun languageLabel(language: SubtitleLanguage): String = when (language) {
        SubtitleLanguage.ENGLISH -> "English"
        SubtitleLanguage.SPANISH -> "Spanish"
        SubtitleLanguage.DUTCH -> "Dutch"
    }

    private fun promptForOpenSubtitlesKey(onConfigured: () -> Unit = {}) {
        val input = EditText(this).apply {
            hint = "OpenSubtitles API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(4), dp(24), dp(4))
            addView(input, LinearLayout.LayoutParams(-1, dp(56)))
        }
        AlertDialog.Builder(this)
            .setTitle("OpenSubtitles session key")
            .setMessage("The key is used only in memory for this app session. It is never written to preferences, backups, logs, or provider requests outside the OpenSubtitles API header.")
            .setView(container)
            .setPositiveButton("Use for session") { _, _ ->
                val value = input.text.toString().trim()
                input.text.clear()
                if (value.isBlank()) {
                    toast("Enter an OpenSubtitles API key")
                    return@setPositiveButton
                }
                clearOpenSubtitlesSessionKey()
                openSubtitlesSessionKey = value.toCharArray()
                updateOpenSubtitlesSessionControls()
                toast("OpenSubtitles key configured for this session")
                onConfigured()
            }
            .setNeutralButton("Clear", null)
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun hasOpenSubtitlesSessionKey(): Boolean =
        openSubtitlesSessionKey?.any { it != '\u0000' } == true

    private fun clearOpenSubtitlesSessionKey() {
        openSubtitlesSessionKey?.fill('\u0000')
        openSubtitlesSessionKey = null
        subtitleRequestId += 1
        subtitleSearchLoading = false
        updateOpenSubtitlesSessionControls()
    }

    private fun openSubtitlesSessionStatusText(): String = if (hasOpenSubtitlesSessionKey()) {
        "Session key configured in memory · no key is persisted"
    } else {
        "No session key configured"
    }

    private fun openSubtitlesSessionButtonText(): String = if (hasOpenSubtitlesSessionKey()) {
        "Replace OpenSubtitles session key"
    } else {
        "Set OpenSubtitles session key"
    }

    private fun updateOpenSubtitlesSessionControls() {
        if (::openSubtitlesSessionStatus.isInitialized) {
            openSubtitlesSessionStatus.text = openSubtitlesSessionStatusText()
        }
        if (::openSubtitlesSessionButton.isInitialized) {
            openSubtitlesSessionButton.text = openSubtitlesSessionButtonText()
        }
        if (::clearOpenSubtitlesSessionButton.isInitialized) {
            clearOpenSubtitlesSessionButton.isEnabled = hasOpenSubtitlesSessionKey()
        }
    }

    private fun translateLoadedCaptions() {
        if (!externalCaptionTimeline.hasCues) {
            toast("Load captions before translating them")
            return
        }
        if (!subtitleConsent.allowAiTranslation || !subtitleConsent.allowRemoteAi) {
            toast("Enable both AI caption permissions in Settings first")
            return
        }
        if (!hasGeminiSessionKey()) {
            promptForGeminiKey { showGeminiTranslationLanguageChoices() }
            return
        }
        showGeminiTranslationLanguageChoices()
    }

    private fun showGeminiTranslationLanguageChoices() {
        val choices = listOf(
            SubtitleLanguage.SPANISH to "Spanish",
            SubtitleLanguage.DUTCH to "Dutch"
        )
        AlertDialog.Builder(this)
            .setTitle("Translate captions to English")
            .setMessage("Choose the source language. Only bounded caption text is sent to Gemini; the current player continues without a retune.")
            .setItems(choices.map { it.second }.toTypedArray()) { _, which ->
                translateLoadedCaptions(choices[which].first)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun translateLoadedCaptions(sourceLanguage: SubtitleLanguage) {
        val key = geminiSessionKey?.copyOf()
        if (key == null || key.all { it == '\u0000' }) {
            toast("Set a Gemini session key first")
            return
        }
        val cues = externalCaptionTimeline.snapshot()
        val requestId = ++subtitleRequestId
        subtitleSearchLoading = true
        toast("Translating captions…")
        executeNetwork {
            val result = runCatching {
                val transport = HttpGeminiCaptionTranslationTransport(key)
                try {
                    GeminiCaptionTranslator(transport, geminiCaptionBudget).translate(
                        SubtitleTranslationInput(
                            stableContentId = currentMediaId?.takeUnless { it.contains("://") } ?: "session:captions",
                            sourceLanguage = sourceLanguage,
                            targetLanguage = SubtitleLanguage.ENGLISH,
                            live = currentMediaId == null,
                            userOptedIn = subtitleConsent.allowAiTranslation,
                            allowRemoteProcessing = subtitleConsent.allowRemoteAi,
                            provider = SubtitleTranslationProvider.GEMINI,
                            cues = cues
                        )
                    )
                } finally {
                    transport.clearApiKey()
                }
            }.also {
                key.fill('\u0000')
            }
            mainHandler.post {
                if (activityDestroyed || requestId != subtitleRequestId) return@post
                subtitleSearchLoading = false
                result.onSuccess { outcome ->
                    when (outcome) {
                        is SubtitleTranslationOutcome.Translated -> {
                            applyExternalCaptionCues(
                                outcome.result.cues.map { cue ->
                                    CaptionCue(cue.startMs, cue.endMs, cue.text)
                                },
                                SubtitleLanguage.ENGLISH
                            )
                            setPlaybackStatus("English AI captions loaded · playback continues")
                            toast("Gemini captions loaded without retuning")
                        }
                        is SubtitleTranslationOutcome.Rejected -> toast("AI translation unavailable · ${outcome.reason}")
                        is SubtitleTranslationOutcome.Unavailable -> toast("Gemini unavailable · ${outcome.reason}")
                    }
                }.onFailure {
                    toast("Gemini caption translation failed")
                }
            }
        }
    }

    private fun promptForGeminiKey(onConfigured: () -> Unit = {}) {
        val input = EditText(this).apply {
            hint = "Gemini API key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(4), dp(24), dp(4))
            addView(input, LinearLayout.LayoutParams(-1, dp(56)))
        }
        AlertDialog.Builder(this)
            .setTitle("Gemini caption translation session")
            .setMessage("The key stays in memory for this app session and is sent only in the Gemini authorization header. Captions leave the Shield only after both AI permissions are enabled. Review your Google AI Studio quota before use.")
            .setView(container)
            .setPositiveButton("Use for session") { _, _ ->
                val value = input.text.toString().trim()
                input.text.clear()
                if (value.isBlank()) {
                    toast("Enter a Gemini API key")
                    return@setPositiveButton
                }
                configureGeminiSession(value)
                onConfigured()
            }
            .setNeutralButton("Clear") { _, _ -> clearGeminiSessionKey() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun configureGeminiSession(value: String) {
        clearGeminiSessionKey(updateControls = false)
        geminiSessionKey = value.toCharArray()
        updateGeminiSessionControls()
        toast("Gemini caption translation enabled for this session")
    }

    private fun hasGeminiSessionKey(): Boolean =
        geminiSessionKey?.any { it != '\u0000' } == true

    private fun clearGeminiSessionKey(updateControls: Boolean = true) {
        geminiSessionKey?.fill('\u0000')
        geminiSessionKey = null
        geminiCaptionBudget.reset()
        subtitleRequestId += 1
        subtitleSearchLoading = false
        if (updateControls) updateGeminiSessionControls()
    }

    private fun geminiSessionStatusText(): String {
        if (!hasGeminiSessionKey()) return "No Gemini session key configured"
        val budget = geminiCaptionBudget.snapshot()
        return "Gemini key configured in memory · ${budget.remainingRequests} requests / ${budget.remainingCharacters} characters remaining"
    }

    private fun geminiSessionButtonText(): String = if (hasGeminiSessionKey()) {
        "Replace Gemini session key"
    } else {
        "Set Gemini session key"
    }

    private fun updateGeminiSessionControls() {
        if (::geminiSessionStatus.isInitialized) {
            geminiSessionStatus.text = geminiSessionStatusText()
        }
        if (::geminiSessionButton.isInitialized) {
            geminiSessionButton.text = geminiSessionButtonText()
        }
        if (::clearGeminiSessionButton.isInitialized) {
            clearGeminiSessionButton.isEnabled = hasGeminiSessionKey()
        }
    }

    private fun promptForTmdbToken(onConfigured: () -> Unit = {}) {
        val input = EditText(this).apply {
            hint = "TMDB API read access token"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(4), dp(24), dp(4))
            addView(input, LinearLayout.LayoutParams(-1, dp(56)))
        }
        AlertDialog.Builder(this)
            .setTitle("TMDB metadata session")
            .setMessage("The token is used only in memory for this app session. It is never written to preferences, backups, logs, metadata cache, or playback requests.")
            .setView(container)
            .setPositiveButton("Use for session") { _, _ ->
                val value = input.text.toString().trim()
                input.text.clear()
                if (value.isBlank()) {
                    toast("Enter a TMDB read access token")
                    return@setPositiveButton
                }
                configureTmdbSession(value)
                onConfigured()
            }
            .setNeutralButton("Clear") { _, _ -> clearTmdbSession() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun configureTmdbSession(value: String) {
        clearTmdbSession(updateControls = false)
        val token = value.toCharArray()
        tmdbMetadataProvider = CachedCatalogMetadataProvider(
            upstream = TmdbMetadataProvider(HttpTmdbApiTransport(token)),
            cache = RepositoryMetadataCache(localCatalogMetadataRepository, localCatalogMetadataRepository)
        )
        token.fill('\u0000')
        tmdbSessionConfigured = true
        updateTmdbSessionControls()
        toast("TMDB metadata enabled for this session")
    }

    private fun hasTmdbSession(): Boolean = tmdbSessionConfigured && tmdbMetadataProvider != null

    private fun clearTmdbSession(updateControls: Boolean = true) {
        tmdbMetadataProvider = null
        tmdbSessionConfigured = false
        metadataRequestId += 1
        metadataLoadingCardId = null
        metadataBatchLoading = false
        if (updateControls) updateTmdbSessionControls()
    }

    private fun tmdbSessionStatusText(): String = if (hasTmdbSession()) {
        "TMDB token configured in memory · no token is persisted"
    } else {
        "No TMDB session token configured"
    }

    private fun tmdbSessionButtonText(): String = if (hasTmdbSession()) {
        "Replace TMDB session token"
    } else {
        "Set TMDB session token"
    }

    private fun updateTmdbSessionControls() {
        if (::tmdbSessionStatus.isInitialized) {
            tmdbSessionStatus.text = tmdbSessionStatusText()
        }
        if (::tmdbSessionButton.isInitialized) {
            tmdbSessionButton.text = tmdbSessionButtonText()
        }
        if (::clearTmdbSessionButton.isInitialized) {
            clearTmdbSessionButton.isEnabled = hasTmdbSession()
        }
    }

    private fun showVideoSizeChoices() {
        val choices = listOf(
            "Fit - show the full picture" to AspectRatioFrameLayout.RESIZE_MODE_FIT,
            "Fill - use the full screen" to AspectRatioFrameLayout.RESIZE_MODE_FILL,
            "Zoom - crop the edges" to AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        )
        val checkedMode = choices.indexOfFirst { it.second == playerView.resizeMode }.coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Video size")
            .setSingleChoiceItems(choices.map { it.first }.toTypedArray(), checkedMode) { dialog, which ->
                val mode = choices[which].second
                playerView.resizeMode = mode
                saveLocalInt(LOCAL_RESIZE_MODE, KEY_RESIZE_MODE, mode)
                toast("Video size set to ${choices[which].first.substringBefore(" -")}")
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun savedResizeMode(): Int {
        val saved = readLocalInt(
            LOCAL_RESIZE_MODE,
            KEY_RESIZE_MODE,
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        )
        return when (saved) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_FILL,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> saved
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
    }

    private fun resizeModeLabel(mode: Int): String = when (mode) {
        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
        else -> "Fit"
    }

    private fun showAudioChoices() {
        val choices = listOf(TrackChoice("Auto", null)) + trackChoices(C.TRACK_TYPE_AUDIO)
        if (choices.size == 1) {
            toast("Provider did not advertise alternate audio tracks")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Audio track")
            .setItems(choices.map { it.label }.toTypedArray()) { _, which ->
                val choice = choices[which]
                applyTrackPreferences(audioLanguage = choice.language, captionLanguage = preferredCaptionLanguage)
                toast("Audio set to ${choice.label}")
            }
            .show()
    }

    private fun showCaptionChoices() {
        val choices = listOf(TrackChoice("Off", null)) + trackChoices(C.TRACK_TYPE_TEXT)
        if (choices.size == 1) {
            toast("Provider did not advertise captions")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Captions")
            .setItems(choices.map { it.label }.toTypedArray()) { _, which ->
                val choice = choices[which]
                applyTrackPreferences(audioLanguage = preferredAudioLanguage, captionLanguage = choice.language)
                toast("Captions ${choice.label.lowercase()}")
            }
            .show()
    }

    private fun applyTrackPreferences(audioLanguage: String?, captionLanguage: String?) {
        val trackPreferences = PlaybackTrackPreferences(audioLanguage, captionLanguage).normalized()
        preferredAudioLanguage = trackPreferences.audioLanguage
        preferredCaptionLanguage = trackPreferences.captionLanguage
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setPreferredAudioLanguage(trackPreferences.audioLanguage)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, trackPreferences.captionLanguage == null)
            .setPreferredTextLanguage(trackPreferences.captionLanguage)
            .build()
        if (trackPreferences.audioLanguage == null) {
            clearLocalPreference(LOCAL_PREFERRED_AUDIO_LANGUAGE, KEY_PREFERRED_AUDIO_LANGUAGE)
        } else {
            saveLocalPreference(
                LOCAL_PREFERRED_AUDIO_LANGUAGE,
                KEY_PREFERRED_AUDIO_LANGUAGE,
                trackPreferences.audioLanguage
            )
        }
        if (trackPreferences.captionLanguage == null) {
            clearLocalPreference(LOCAL_PREFERRED_CAPTION_LANGUAGE, KEY_PREFERRED_CAPTION_LANGUAGE)
        } else {
            saveLocalPreference(
                LOCAL_PREFERRED_CAPTION_LANGUAGE,
                KEY_PREFERRED_CAPTION_LANGUAGE,
                trackPreferences.captionLanguage
            )
        }
        setPlaybackStatus("Track preferences updated · playback continues")
    }

    private fun trackChoices(trackType: Int): List<TrackChoice> = player.currentTracks.groups
        .filter { it.type == trackType }
        .flatMap { group ->
            (0 until group.length).mapNotNull { index ->
                val format = group.mediaTrackGroup.getFormat(index)
                val language = format.language
                    ?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                language?.let {
                    TrackChoice(formatTrackLabel(format, it), it)
                }
            }
        }
        .distinctBy { it.language }

    private fun selectedTrackLabel(trackType: Int, fallback: String): String {
        val format = player.currentTracks.groups
            .filter { it.type == trackType }
            .flatMap { group ->
                (0 until group.length)
                    .filter { index -> group.isTrackSelected(index) }
                    .map { index -> group.mediaTrackGroup.getFormat(index) }
            }
            .firstOrNull()
        return format?.let { formatTrackLabel(it, fallback) } ?: fallback
    }

    private fun formatTrackLabel(format: Format, fallback: String): String {
        val label = format.label?.toString()?.takeIf { it.isNotBlank() }
        val language = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
        return listOfNotNull(label, language, format.sampleMimeType)
            .distinct()
            .joinToString(" · ")
            .ifBlank { fallback }
    }

    private fun recordPlaybackTimelineState(playbackState: Int) {
        if (!::player.isInitialized) return
        val bufferSeconds = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L) / 1_000)
        val state = when (playbackState) {
            Player.STATE_IDLE -> "idle"
            Player.STATE_BUFFERING -> "buffering"
            Player.STATE_READY -> "ready"
            Player.STATE_ENDED -> "ended"
            else -> "unknown"
        }
        val videoTrack = selectedTrackLabel(C.TRACK_TYPE_VIDEO, "not_advertised")
        val audioTrack = selectedTrackLabel(C.TRACK_TYPE_AUDIO, "not_advertised")
        val captionTrack = selectedTrackLabel(C.TRACK_TYPE_TEXT, "off_or_unavailable")
        playbackTimeline.recordState(
            state = state,
            positionMs = player.currentPosition,
            bufferedAheadMs = bufferSeconds * 1_000,
            bufferedPercentage = player.bufferedPercentage,
            videoTrack = videoTrack,
            audioTrack = audioTrack,
            captionTrack = captionTrack
        )
        if (playbackState == Player.STATE_READY) {
            playbackTimeline.recordReady(
                positionMs = player.currentPosition,
                bufferedAheadMs = bufferSeconds * 1_000,
                bufferedPercentage = player.bufferedPercentage,
                videoTrack = videoTrack,
                audioTrack = audioTrack,
                captionTrack = captionTrack
            )
        }
    }

    private fun recordPlaybackTimelineFirstFrame() {
        if (!::player.isInitialized) return
        playbackTimeline.recordFirstFrame(
            positionMs = player.currentPosition,
            bufferedAheadMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L),
            bufferedPercentage = player.bufferedPercentage,
            videoTrack = selectedTrackLabel(C.TRACK_TYPE_VIDEO, "not_advertised"),
            audioTrack = selectedTrackLabel(C.TRACK_TYPE_AUDIO, "not_advertised"),
            captionTrack = selectedTrackLabel(C.TRACK_TYPE_TEXT, "off_or_unavailable")
        )
    }

    private fun recordPlaybackTimelineRecovery() {
        if (!::player.isInitialized) return
        playbackTimeline.recordRecovered(
            positionMs = player.currentPosition,
            bufferedAheadMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L),
            bufferedPercentage = player.bufferedPercentage
        )
    }

    private fun exportPlaybackDiagnostics() {
        launchTextExport(
            fileName = "sunday-room-playback-timeline.txt",
            text = playbackTimeline.export(),
            successMessage = "Saved playback diagnostics"
        )
    }

    private fun resetPlaybackDiagnostics() {
        playbackTimeline.clear()
        toast("Playback diagnostics reset; the current stream continues")
    }

    private fun savePlaybackDiagnosticsForAdb() {
        runCatching {
            openFileOutput(PLAYBACK_TIMELINE_DEBUG_FILE, Context.MODE_PRIVATE).use { output ->
                output.write(playbackTimeline.export().toByteArray(Charsets.UTF_8))
            }
        }.onSuccess {
            toast("Saved redacted diagnostics for ADB")
        }.onFailure {
            toast("Could not save diagnostics")
        }
    }

    private fun handleAutomationIntent(intent: Intent?) {
        val isDebuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) return
        when (intent?.action) {
            ACTION_SAVE_PLAYBACK_DIAGNOSTICS -> mainHandler.post { savePlaybackDiagnosticsForAdb() }
            ACTION_PREVIEW_SCORE_ALERT -> mainHandler.post {
                FantasyScoreChange.between(100.0, 106.0, 98.0, 100.0)?.let {
                    showScoreAlert(it, preview = true)
                }
            }
            ACTION_IMPORT_YAHOO_SNAPSHOT -> mainHandler.post {
                val pending = java.io.File(noBackupFilesDir, "yahoo-snapshot.pending")
                val result = runCatching { pending.inputStream().use(YahooMatchupSnapshot::read) }
                pending.delete()
                result.onSuccess(::applyYahooSnapshot).onFailure { toast("Invalid Yahoo snapshot") }
            }
        }
    }

    private fun showStreamDiagnostics() {
        val timeline = playbackTimeline.snapshot()
        val health = PlaybackHealthAnalyzer.analyze(timeline)
        val firstFrameCount = timeline.events.count { it.eventType == PlaybackTimelineEventType.FIRST_FRAME }
        val recoveryCount = timeline.events.count { it.eventType == PlaybackTimelineEventType.RECOVERED }
        val playbackState = when (player.playbackState) {
            Player.STATE_IDLE -> "Idle"
            Player.STATE_BUFFERING -> "Buffering"
            Player.STATE_READY -> if (player.isPlaying) "Playing" else "Ready / paused"
            Player.STATE_ENDED -> "Ended"
            else -> "Unknown"
        }
        val bufferSeconds = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L) / 1_000)
        val bufferingSeconds = if (bufferingStartedAtMs != 0L) {
            (SystemClock.elapsedRealtime() - bufferingStartedAtMs).coerceAtLeast(0L) / 1_000
        } else {
            lastBufferingDurationMs / 1_000
        }
        val details = listOf(
            "Channel: ${currentMediaTitle ?: currentChannel?.name ?: "None selected"}",
            "State: $playbackState",
            "Health: ${health.statusLabel} · ${health.detail}",
            "Buffered ahead: ${bufferSeconds}s (${player.bufferedPercentage}%)",
            "Last buffering duration: ${bufferingSeconds}s",
            "Stall checks: $bufferingStallChecks",
            "Failover feeds tried: ${automaticFailoverUrls.size}",
            "Timeline events: ${timeline.events.size}",
            "Timeline attempt: ${timeline.activeAttemptId ?: "None"}",
            "Buffer profile: ${timeline.profileKey}",
            "Player prepares: ${timeline.prepareCount}",
            "Media item changes: ${timeline.mediaItemChangeCount}",
            "Surface moves: ${timeline.surfaceMoveCount}",
            "First frames: $firstFrameCount",
            "Recoveries: $recoveryCount",
            "Video: ${selectedTrackLabel(C.TRACK_TYPE_VIDEO, "Not advertised")}",
            "Audio: ${selectedTrackLabel(C.TRACK_TYPE_AUDIO, "Not advertised")}",
            "Captions: ${selectedTrackLabel(C.TRACK_TYPE_TEXT, "Off or unavailable")}",
            "Last error: ${lastPlaybackError ?: "None"}"
        ).joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle("Stream info")
            .setMessage(details)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun setPlaybackStatus(status: String) {
        if (::gameStatus.isInitialized) gameStatus.text = status
        if (::expandedPlaybackStatus.isInitialized) expandedPlaybackStatus.text = status
        if (::mediaPlayerStatus.isInitialized && currentMediaTitle != null) mediaPlayerStatus.text = status
        if (::guideStatus.isInitialized && currentChannel != null && status.contains("playing", ignoreCase = true)) {
            guideStatus.text = "${currentChannel?.name} · playing. Browse guide cells without retuning."
        }
    }

    private fun playbackTargetName(): String = currentMediaTitle ?: currentChannel?.name ?: "Feed"

    // Search edits rebuild rows often. Resolve hashes once per playlist or policy change.
    private var resolvedCatalog: List<PlaylistChannel>? = null
    private var resolvedExclusion = true
    private var resolvedFeed: PlaylistChannel? = null

    private fun assignedRedZone(): PlaylistChannel? {
        if (resolvedCatalog !== playlistChannels || resolvedExclusion != excludeAdultChannels) {
            val allowed = ChannelFilter.filter(playlistChannels, "", ChannelFilter.ALL_GROUP, excludeAdultChannels)
            resolvedFeed = RedZoneFeed.resolve(allowed, preferences.getString("redzone_assignment", null))
            resolvedCatalog = playlistChannels
            resolvedExclusion = excludeAdultChannels
        }
        return resolvedFeed
    }

    private fun playRedZone() {
        val feed = assignedRedZone()
        if (feed != null) {
            playChannel(feed, restoreFocus = false)
        } else if (channelsForUi().isEmpty()) {
            setPlaybackStatus("Import a playlist with an available RedZone feed")
        } else {
            setPlaybackStatus("Choose Set RedZone beside a channel below")
            channelSearchInput.requestFocus()
        }
    }

    private fun renderChannelList(focusUrl: String? = null) {
        if (!::channelList.isInitialized) return
        channelList.removeAllViews()
        if (playlistChannels.isEmpty()) {
            channelList.addView(label("No playlist channels yet. Import an M3U source in Settings.", 14f, mutedColor, false))
            return
        }
        val availableGroups = ChannelFilter.groups(
            ChannelFilter.filter(playlistChannels, "", ChannelFilter.ALL_GROUP, excludeAdultChannels)
        )
        if (selectedChannelGroup !in availableGroups) {
            selectedChannelGroup = ChannelFilter.ALL_GROUP
            if (::channelGroupButton.isInitialized) channelGroupButton.text = selectedChannelGroup
        }
        val filteredChannels = ChannelFilter.filter(
            playlistChannels,
            if (::channelSearchInput.isInitialized) channelSearchInput.text?.toString().orEmpty() else "",
            selectedChannelGroup,
            excludeAdultChannels
        )
        if (filteredChannels.isEmpty()) {
            channelList.addView(label("No channels match this search and group filter.", 14f, mutedColor, false))
            return
        }
        val visibleChannels = ChannelOrdering.prioritize(filteredChannels, favoriteUrls, MAX_RENDERED_CHANNELS)
        var focusTarget: View? = null
        if (visibleChannels.size < filteredChannels.size || filteredChannels.size < playlistChannels.size) {
            channelList.addView(label("Showing ${visibleChannels.size} of ${playlistChannels.size} channels · RedZone feeds prioritized", 13f, mutedColor, false))
            channelList.addView(space(6))
        }
        val assigned = assignedRedZone()
        visibleChannels.forEach { channel ->
            val isSelected = channel.url == currentChannel?.url
            val prefix = if (isSelected) "✓  " else "   "
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val playButton = button("$prefix${channel.name}  ·  ${channel.group}") { playChannel(channel) }
            playButton.contentDescription = "Play ${channel.name}"
            if (channel.url == focusUrl) focusTarget = playButton
            row.addView(playButton, LinearLayout.LayoutParams(0, dp(54), 1f))
            row.addView(space(6))
            val pinned = assigned?.url == channel.url
            val assignButton = button(if (pinned) "✓ RedZone" else "Set RedZone") {
                preferences.edit().putString("redzone_assignment", RedZoneFeed.key(channel)).apply()
                resolvedCatalog = null
                renderChannelList(focusUrl = channel.url)
                toast("RedZone assigned to ${channel.name}")
            }.apply {
                contentDescription = if (pinned) "RedZone feed is ${channel.name}" else "Use ${channel.name} for RedZone"
                setTextSize(13f)
            }
            row.addView(assignButton, LinearLayout.LayoutParams(dp(150), dp(54)))
            row.addView(space(6))
            val favoriteButton = button(if (channel.url in favoriteUrls) "★" else "☆") {
                toggleFavorite(channel)
            }.apply {
                contentDescription = if (channel.url in favoriteUrls) {
                    "Remove ${channel.name} from favorites"
                } else {
                    "Add ${channel.name} to favorites"
                }
                setTextSize(20f)
            }
            row.addView(favoriteButton, LinearLayout.LayoutParams(dp(64), dp(54)))
            channelList.addView(row)
            channelList.addView(space(6))
        }
        focusTarget?.post { focusTarget?.requestFocus() }
    }

    private fun showGroupPicker() {
        val groups = ChannelFilter.groups(playlistChannels)
        val checkedGroup = groups.indexOf(selectedChannelGroup).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Filter channel group")
            .setSingleChoiceItems(groups.toTypedArray(), checkedGroup) { dialog, which ->
                selectedChannelGroup = groups[which]
                channelGroupButton.text = selectedChannelGroup
                dialog.dismiss()
                renderChannelList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toggleFavorite(channel: PlaylistChannel) {
        favoriteUrls = if (channel.url in favoriteUrls) {
            favoriteUrls - channel.url
        } else {
            favoriteUrls + channel.url
        }
        saveLocalPreference(LOCAL_FAVORITE_URLS_ID, KEY_FAVORITE_URLS, favoriteUrls.joinToString("\n"))
        renderChannelList(focusUrl = channel.url)
        toast(if (channel.url in favoriteUrls) "Added ${channel.name} to favorites" else "Removed ${channel.name} from favorites")
    }

    private fun renderGuideRows() {
        if (!::guideRows.isInitialized) return
        guideRows.removeAllViews()
        if (playlistChannels.isEmpty()) {
            guideRows.addView(label("Import an M3U playlist to populate the guide.", 14f, mutedColor, false))
            return
        }
        val visibleChannels = channelsForUi()
        if (visibleChannels.size < playlistChannels.size) {
            guideRows.addView(label("Showing ${visibleChannels.size} of ${playlistChannels.size} channels · RedZone feeds prioritized", 13f, mutedColor, false))
            guideRows.addView(space(6))
        }
        var firstGuideCell: View? = null
        var focusedGuideCell: View? = null
        visibleChannels.forEach { channel ->
            val mappedChannelId = guideMappings[channel.url]
            val currentProgram = guide.currentProgramFor(channel, mappedChannelId = mappedChannelId)
            val nextProgram = guide.nextProgramFor(channel, mappedChannelId = mappedChannelId)
            val guideState = when {
                currentProgram != null -> "NOW  ·  ${currentProgram.title}"
                nextProgram != null -> "NEXT  ·  ${nextProgram.title}"
                else -> "No current programme"
            }
            val wide = isWideGameDay()
            val channelRow = LinearLayout(this).apply {
                orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                themed { background = roomPanel(surfaceColor, 10) }
            }
            val channelInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            channelInfo.addView(label(channel.name, 15f, textColor, true).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
            channelInfo.addView(label(guideState, 11f, mutedColor, false).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            channelInfo.addView(
                button(if (mappedChannelId == null) "Match guide" else "Change guide") {
                    showGuideMatcher(channel)
                }.apply { textSize = 12f },
                LinearLayout.LayoutParams(-1, dp(48))
            )
            channelRow.addView(channelInfo, LinearLayout.LayoutParams(if (wide) dp(180) else -1, -2))
            channelRow.addView(space(10))
            val timeline = HorizontalScrollView(this).apply {
                isFillViewport = true
                isHorizontalScrollBarEnabled = true
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                isFocusable = false
            }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            timeline.addView(row, FrameLayout.LayoutParams(-2, -2))
            val programs = guide.programsFor(channel, mappedChannelId)
            var currentGuideCell: View? = null
            if (programs.isEmpty()) {
                val tuneButton = button("No XMLTV data · tune ${channel.name}") {
                    guideFocusedChannelUrl = channel.url
                    guideFocusedProgramTitle = null
                    playChannel(channel)
                }
                tuneButton.setOnFocusChangeListener { _, hasFocus ->
                    if (hasFocus) {
                        guideFocusedChannelUrl = channel.url
                        guideFocusedProgramTitle = null
                        guideStatus.text = "Ready to tune ${channel.name} · current feed remains ${currentChannel?.name ?: "unchanged"}"
                    }
                }
                firstGuideCell = firstGuideCell ?: tuneButton
                if (channel.url == guideFocusedChannelUrl && guideFocusedProgramTitle == null) focusedGuideCell = tuneButton
                row.addView(tuneButton, LinearLayout.LayoutParams(dp(if (wide) 280 else 230), dp(84)))
            } else {
                programs.forEach { program ->
                    val marker = when {
                        program == currentProgram -> "NOW  ·  "
                        program == nextProgram -> "NEXT  ·  "
                        else -> ""
                    }
                    val programButton = button("$marker${program.title}\n${clockLabel(program.start)}–${clockLabel(program.end)}") {
                        guideFocusedChannelUrl = channel.url
                        guideFocusedProgramTitle = program.title
                        playChannel(channel)
                        guideStatus.text = "Tuned to ${channel.name} · ${program.title}"
                    }
                    programButton.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    programButton.setOnFocusChangeListener { _, hasFocus ->
                        if (hasFocus) {
                            guideFocusedChannelUrl = channel.url
                            guideFocusedProgramTitle = program.title
                            guideStatus.text = "Browsing ${program.title} · current feed remains ${currentChannel?.name ?: "unchanged"}"
                        }
                    }
                    if (program == (currentProgram ?: nextProgram)) currentGuideCell = programButton
                    if (firstGuideCell == null || (channel == visibleChannels.first() && program == (currentProgram ?: nextProgram))) {
                        firstGuideCell = programButton
                    }
                    if (channel.url == guideFocusedChannelUrl && program.title == guideFocusedProgramTitle) focusedGuideCell = programButton
                    programButton.maxLines = 4
                    programButton.ellipsize = TextUtils.TruncateAt.END
                    if (program == currentProgram) programButton.themed {
                        programButton.background = android.graphics.drawable.StateListDrawable().apply {
                            addState(intArrayOf(android.R.attr.state_focused), rounded(accentColor(), dp(8)))
                            addState(intArrayOf(), roomPanel(surfaceAltColor, 8, selected = true))
                        }
                        programButton.setTextColor(ColorStateList(
                            arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                            intArrayOf(color("#090E18"), textColor())
                        ))
                    }
                    row.addView(programButton, LinearLayout.LayoutParams(dp(if (wide) 216 else 196), dp(84)))
                    row.addView(space(8))
                }
            }
            channelRow.addView(timeline, if (wide) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-1, -2))
            guideRows.addView(channelRow)
            guideRows.addView(space(8))
            if (channel.url != guideFocusedChannelUrl) {
                currentGuideCell?.let { cell -> timeline.post { if (!timeline.hasFocus()) timeline.scrollTo(cell.left, 0) } }
            }
        }
        val focusTarget = focusedGuideCell ?: firstGuideCell
        focusTarget?.let { target ->
            mainHandler.postDelayed({
                if (screen == Screen.GUIDE) target.requestFocus()
            }, GUIDE_FOCUS_DELAY_MS)
        }
    }

    private fun showGuideMatcher(channel: PlaylistChannel) {
        if (guide.channelNames.isEmpty()) {
            toast("Import an XMLTV guide before matching channels")
            return
        }
        val guideEntries = guide.channelNames.entries.sortedBy { it.value.lowercase() }
        val labels = listOf("Automatic matching") + guideEntries.map { "${it.value}  ·  ${it.key}" }
        val mappedChannelId = guideMappings[channel.url]
        val checked = if (mappedChannelId == null) {
            0
        } else {
            guideEntries.indexOfFirst { it.key == mappedChannelId }.let { if (it < 0) 0 else it + 1 }
        }
        AlertDialog.Builder(this)
            .setTitle("Match guide for ${channel.name}")
            .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, which ->
                guideMappings = if (which == 0) {
                    guideMappings - channel.url
                } else {
                    guideMappings + (channel.url to guideEntries[which - 1].key)
                }
                saveLocalPreference(
                    LOCAL_GUIDE_MATCHES_ID,
                    KEY_GUIDE_MATCHES,
                    GuideMatchCodec.encode(guideMappings)
                )
                dialog.dismiss()
                renderGuideRows()
                toast("Guide matching updated for ${channel.name}")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun channelsForUi(): List<PlaylistChannel> {
        val safeChannels = ChannelFilter.filter(playlistChannels, "", ChannelFilter.ALL_GROUP, excludeAdultChannels)
        return ChannelOrdering.prioritize(safeChannels, favoriteUrls, MAX_RENDERED_CHANNELS)
    }

    private fun launchImport(type: ImportType) {
        pendingImport = type
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            this.type = if (type == ImportType.YAHOO_SNAPSHOT || type == ImportType.COMMISSIONER || type == ImportType.LOCAL_WATCH_STATE ||
                type == ImportType.LOCAL_METADATA ||
                type == ImportType.HOUSEHOLD_BACKUP
            ) "*/*" else "text/*"
        }
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    private fun importExternalCaptions(uri: Uri) {
        setPlaybackStatus("Reading subtitle file…")
        executeNetwork {
            val result = runCatching {
                val bytes = contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var totalBytes = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        if (totalBytes > SubtitleFileParser.maxBytes) {
                            throw IllegalArgumentException("subtitle file is too large")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                } ?: throw IllegalArgumentException("empty subtitle file")
                SubtitleFileParser.parse(System.currentTimeMillis().coerceAtLeast(1L), bytes)
            }
            mainHandler.post {
                if (activityDestroyed) return@post
                result.onSuccess { outcome ->
                    when (outcome) {
                        is SubtitleFileParseOutcome.Parsed -> {
                            applyExternalCaptionCues(outcome.cues)
                            setPlaybackStatus("${outcome.cues.size} external captions loaded · playback continues")
                            toast("External captions loaded")
                        }
                        is SubtitleFileParseOutcome.Rejected -> {
                            setPlaybackStatus("Subtitle file rejected")
                            toast("Could not load subtitles: ${outcome.reason}")
                        }
                    }
                }.onFailure { error ->
                    setPlaybackStatus("Subtitle file failed")
                    toast("Could not read subtitles: ${error.message ?: "read error"}")
                }
            }
        }
    }

    private fun loginToXtream() {
        val server = fieldValue(xtreamServerInput, "https://provider.example:8080")
        val username = fieldValue(xtreamUsernameInput, "Username")
        val password = fieldValue(xtreamPasswordInput, "Password")
        if (server.isBlank() || username.isBlank() || password.isBlank()) {
            xtreamStatus.text = "Enter server, username, and password"
            return
        }

        val currentProviderMatches = activeXtreamCredentials?.let { credentials ->
            normalizedProviderServer(credentials.server) == normalizedProviderServer(server) && credentials.username == username
        } == true
        val rememberedProviderMatches = normalizedProviderServer(
            readLocalOptional(LOCAL_LAST_PROVIDER_SERVER, KEY_LAST_PROVIDER_SERVER).orEmpty()
        ) == normalizedProviderServer(server) &&
            readLocalOptional(LOCAL_LAST_PROVIDER_USERNAME, KEY_LAST_PROVIDER_USERNAME) == username
        val preferredProviderStreamId = when {
            currentProviderMatches -> currentChannel?.providerStreamId
            rememberedProviderMatches -> readLocalOptional(LOCAL_LAST_PROVIDER_STREAM_ID, KEY_LAST_PROVIDER_STREAM_ID)
            else -> null
        }

        val requestToken = sourceRequestGate.begin()
        connectionCheckGate.begin()
        xtreamLoginButton.isEnabled = false
        if (::refreshXtreamButton.isInitialized) refreshXtreamButton.isEnabled = false
        xtreamStatus.text = "Connecting to provider…"
        executeNetwork {
            val result = runCatching { XtreamClient().loadLiveChannels(server, username, password) }
            mainHandler.post {
                if (!sourceRequestGate.isCurrent(requestToken)) return@post
                xtreamLoginButton.isEnabled = true
                result.onSuccess { session ->
                    if (::refreshXtreamButton.isInitialized) refreshXtreamButton.isEnabled = true
                    xtreamSessionActive = true
                    val credentials = XtreamCredentials(session.serverUrl, username, password)
                    activeXtreamCredentials = credentials
                    xtreamConnectionStatus = session.connectionStatus
                    providerLibraryLoaded = false
                    providerLibraryLoading = false
                    providerLibraryCacheLoading = false
                    providerLibraryCacheAvailable = false
                    providerLibraryCacheSavedAtMs = 0L
                    libraryMovies = MediaFixtures.movies
                    librarySeries = MediaFixtures.series
                    providerLibraryStatus = "Provider library is not loaded"
                    movieLibraryQuery = ""
                    seriesLibraryQuery = ""
                    movieLibraryCategory = MediaLibraryFilter.ALL_CATEGORIES
                    seriesLibraryCategory = MediaLibraryFilter.ALL_CATEGORIES
                    movieLibraryVisibleCount = MAX_LIBRARY_CARDS
                    seriesLibraryVisibleCount = MAX_LIBRARY_CARDS
                    playlistChannels = session.channels
                    currentChannel = session.channels.firstOrNull { it.providerStreamId == preferredProviderStreamId }
                        ?: session.channels.firstOrNull { it.name.contains("RedZone", ignoreCase = true) }
                        ?: session.channels.firstOrNull()
                    clearLocalPreference(LOCAL_FAVORITE_URL_ID, KEY_FAVORITE_URL)
                    clearLocalPreference(LOCAL_FAVORITE_NAME_ID, KEY_FAVORITE_NAME)
                    preferences.edit().remove(KEY_PLAYLIST).apply()
                    saveLocalBoolean(LOCAL_XTREAM_ACTIVE, KEY_XTREAM_ACTIVE, true)
                    runCatching {
                        localPlaylistRepository.delete(LOCAL_PLAYLIST_CACHE_ID, System.currentTimeMillis())
                    }
                    deleteExternalFile(PLAYLIST_CACHE_FILE)
                    val remember = xtreamRememberInput.isChecked
                    val persistenceStatus = if (remember) {
                        runCatching {
                            XtreamCredentialStore.save(this, credentials)
                        }.fold(
                            onSuccess = { "saved encrypted on this Shield" },
                            onFailure = { "session only" }
                        )
                    } else {
                        XtreamCredentialStore.clear(this)
                        saveLocalBoolean(LOCAL_XTREAM_REMEMBER, KEY_XTREAM_REMEMBER, false)
                        "session only"
                    }
                    if (remember) saveLocalBoolean(LOCAL_XTREAM_REMEMBER, KEY_XTREAM_REMEMBER, true)
                    renderChannelList()
                    renderGuideRows()
                    refreshLibraryScreens()
                    restoreProviderLibraryCache(credentials)
                    currentChannel?.let { channel -> playChannel(channel, restoreFocus = false) }
                    settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "${playlistChannels.size} live channels · ${guide.programs.size} guide programmes"
                    xtreamStatus.text = "Loaded ${playlistChannels.size} live channels from ${session.serverUrl} · connections ${connectionUsageLabel(xtreamConnectionStatus)} · $persistenceStatus"
                    toast("Xtream login successful")
                }.onFailure { error ->
                    if (::refreshXtreamButton.isInitialized) refreshXtreamButton.isEnabled = xtreamSessionActive
                    xtreamStatus.text = error.message ?: "Xtream login failed"
                }
            }
        }
    }

    private fun refreshXtream() {
        val saved = XtreamCredentialStore.load(this)
        val server = fieldValue(xtreamServerInput, "https://provider.example:8080")
            .ifBlank { saved?.server.orEmpty() }
        val username = fieldValue(xtreamUsernameInput, "Username")
            .ifBlank { saved?.username.orEmpty() }
        val password = fieldValue(xtreamPasswordInput, "Password")
            .ifBlank { saved?.password.orEmpty() }
        if (server.isBlank() || username.isBlank() || password.isBlank()) {
            xtreamStatus.text = "Enter server, username, and password before refreshing"
            return
        }

        val previousUrl = currentChannel?.url
        val previousProviderStreamId = currentChannel?.providerStreamId
        val requestToken = sourceRequestGate.begin()
        refreshXtreamButton.isEnabled = false
        xtreamStatus.text = "Refreshing provider channels - current playback stays connected"
        executeNetwork {
            val result = runCatching { XtreamClient().loadLiveChannels(server, username, password) }
            mainHandler.post {
                if (!sourceRequestGate.isCurrent(requestToken)) return@post
                refreshXtreamButton.isEnabled = true
                result.onSuccess { session ->
                    xtreamSessionActive = true
                    activeXtreamCredentials = XtreamCredentials(server, username, password)
                    xtreamConnectionStatus = session.connectionStatus
                    playlistChannels = session.channels
                    val replacement = previousProviderStreamId?.let { streamId -> session.channels.firstOrNull { it.providerStreamId == streamId } }
                        ?: previousUrl?.let { url -> session.channels.firstOrNull { it.url == url } }
                        ?: session.channels.firstOrNull { it.name.contains("RedZone", ignoreCase = true) }
                        ?: session.channels.firstOrNull()
                    currentChannel = replacement
                    clearLocalPreference(LOCAL_FAVORITE_URL_ID, KEY_FAVORITE_URL)
                    clearLocalPreference(LOCAL_FAVORITE_NAME_ID, KEY_FAVORITE_NAME)
                    preferences.edit().remove(KEY_PLAYLIST).apply()
                    saveLocalBoolean(LOCAL_XTREAM_ACTIVE, KEY_XTREAM_ACTIVE, true)
                    runCatching {
                        localPlaylistRepository.delete(LOCAL_PLAYLIST_CACHE_ID, System.currentTimeMillis())
                    }
                    deleteExternalFile(PLAYLIST_CACHE_FILE)
                    renderChannelList(focusUrl = replacement?.url)
                    renderGuideRows()
                    refreshLibraryScreens()
                    settingsStatus.text = "${playlistChannels.size} live channels - ${guide.programs.size} guide programmes"
                    if (replacement != null && replacement.url != previousUrl) playChannel(replacement)
                    val playbackStatus = if (replacement?.url == previousUrl) "current channel kept" else "current feed retuned"
                    xtreamStatus.text = "Refreshed ${playlistChannels.size} live channels - connections ${connectionUsageLabel(xtreamConnectionStatus)} - $playbackStatus"
                    toast("Provider channels refreshed")
                }.onFailure { error ->
                    xtreamStatus.text = "Refresh failed; kept current channel list: ${error.message ?: "provider request failed"}"
                }
            }
        }
    }

    private fun fieldValue(field: EditText, placeholder: String): String = field.text.toString()
        .trim()
        .takeUnless { it.equals(placeholder, ignoreCase = true) }
        .orEmpty()

    private fun restoreXtreamSession() {
        val saved = XtreamCredentialStore.load(this) ?: return
        if (!readLocalBoolean(LOCAL_XTREAM_REMEMBER, KEY_XTREAM_REMEMBER, true)) return
        if (!readLocalBoolean(LOCAL_XTREAM_ACTIVE, KEY_XTREAM_ACTIVE, true)) return
        xtreamServerInput.setText(saved.server)
        xtreamUsernameInput.setText(saved.username)
        xtreamPasswordInput.setText(saved.password)
        xtreamRememberInput.isChecked = true
        xtreamStatus.text = "Restoring saved Xtream session…"
        loginToXtream()
    }

    private fun restoreSleeperConnection() {
        if (fantasyDataSource is YahooMatchupSnapshot || preferences.getString("fantasy_source", null) in setOf("yahoo", "sample")) return
        val leagueId = readLocalOptional(LOCAL_SLEEPER_LEAGUE_ID, KEY_SLEEPER_LEAGUE_ID)
            ?.trim()
            ?: return
        val rosterId = readLocalOptional(LOCAL_SLEEPER_ROSTER_ID, KEY_SLEEPER_ROSTER_ID)
            ?.trim()
            ?.toIntOrNull()
        val requestToken = fantasyRequestGate.begin()
        fantasyStatusLabel.text = "Restoring saved Sleeper matchup in background..."
        executeNetwork {
            val result = runCatching {
                SleeperFantasyDataSource(leagueId, rosterId).also { it.load() }
            }
            mainHandler.post {
                if (activityDestroyed || !fantasyRequestGate.isCurrent(requestToken)) return@post
                result.onSuccess { source ->
                    fantasyDataSource = com.sundayroom.app.data.FallbackFantasyDataSource(
                        primary = source,
                        fallback = FixtureFantasyDataSource()
                    )
                    fantasySourceLabel = "Sleeper read-only"
                    fantasySourceStatus = "Connected · live roster totals; play events unavailable"
                    rebuildUiForFantasy()
                }.onFailure {
                    fantasySourceLabel = "Sample fixtures"
                    fantasySourceStatus = "Sample fantasy data active"
                    fantasyStatusLabel.text = "Saved Sleeper unavailable · sample fixtures remain active"
                }
            }
        }
    }

    private fun forgetSavedXtreamLogin() {
        val savedCredentials = activeXtreamCredentials ?: XtreamCredentialStore.load(this)
        XtreamCredentialStore.clear(this)
        activeXtreamCredentials = null
        xtreamConnectionStatus = XtreamConnectionStatus.UNKNOWN
        connectionCheckGate.begin()
        invalidateXtreamRequests()
        nextProviderLibraryRequestId()
        providerLibraryLoaded = false
        providerLibraryLoading = false
        providerLibraryCacheLoading = false
        providerLibraryCacheAvailable = false
        providerLibraryCacheSavedAtMs = 0L
        libraryMovies = MediaFixtures.movies
        librarySeries = MediaFixtures.series
        providerLibraryStatus = "Provider library is not loaded"
        movieLibraryQuery = ""
        seriesLibraryQuery = ""
        movieLibraryCategory = MediaLibraryFilter.ALL_CATEGORIES
        seriesLibraryCategory = MediaLibraryFilter.ALL_CATEGORIES
        movieLibraryVisibleCount = MAX_LIBRARY_CARDS
        seriesLibraryVisibleCount = MAX_LIBRARY_CARDS
        saveLocalBoolean(LOCAL_XTREAM_REMEMBER, KEY_XTREAM_REMEMBER, false)
        saveLocalBoolean(LOCAL_XTREAM_ACTIVE, KEY_XTREAM_ACTIVE, false)
        clearLocalPreference(LOCAL_LAST_PROVIDER_STREAM_ID, KEY_LAST_PROVIDER_STREAM_ID)
        clearLocalPreference(LOCAL_LAST_PROVIDER_SERVER, KEY_LAST_PROVIDER_SERVER)
        clearLocalPreference(LOCAL_LAST_PROVIDER_USERNAME, KEY_LAST_PROVIDER_USERNAME)
        xtreamRememberInput.isChecked = false
        xtreamPasswordInput.text?.clear()
        xtreamStatus.text = "Saved Xtream login removed"
        deleteProviderLibraryCache(savedCredentials)
        refreshLibraryScreens()
        toast("Saved Xtream login removed")
    }

    @Deprecated("Android TV first milestone uses the platform document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_EXPORT) {
            val pendingExport = pendingTextExport
            pendingTextExport = null
            if (pendingExport == null) {
                toast("No export is ready")
                return
            }
            if (resultCode != RESULT_OK) {
                toast("Export cancelled")
                return
            }
            val uri = data?.data
            if (uri == null) {
                toast("No export location selected")
                return
            }
            val result = runCatching {
                val output = contentResolver.openOutputStream(uri, "wt")
                    ?: throw IllegalArgumentException("export location is unavailable")
                output.use {
                    it.write(pendingExport.text.toByteArray(Charsets.UTF_8))
                }
            }
            result.onSuccess {
                toast(pendingExport.successMessage)
            }.onFailure {
                toast("Could not save ${pendingExport.fileName}")
            }
            return
        }
        if (requestCode != REQUEST_IMPORT || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val importType = pendingImport
        pendingImport = null
        when (importType) {
            ImportType.M3U -> {
                val requestToken = sourceRequestGate.begin()
                settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "Reading M3U playlist…"
                executeNetwork {
                    val result = runCatching {
                        contentResolver.openInputStream(uri)?.bufferedReader()?.useLines { lines ->
                            M3uParser.parse(lines)
                        }.orEmpty()
                    }
                    mainHandler.post {
                        if (!sourceRequestGate.isCurrent(requestToken)) return@post
                        result.onSuccess { parsed ->
                            if (parsed.isEmpty()) toast("No M3U channels found") else activatePlaylist(parsed, "Imported ${parsed.size} playlist channels")
                        }.onFailure { error ->
                            settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "M3U file failed: ${error.message ?: "read error"}"
                            toast("Could not read that M3U file")
                        }
                    }
                }
            }
            ImportType.XMLTV -> {
                val requestToken = guideRequestGate.begin()
                settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "Reading XMLTV guide…"
                executeNetwork {
                    val result = runCatching {
                        contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: throw IllegalArgumentException("empty file")
                    }
                    mainHandler.post {
                        if (!guideRequestGate.isCurrent(requestToken)) return@post
                        result.onSuccess { importedText ->
                            if (importedText.isBlank()) {
                                toast("Could not read that XMLTV file")
                            } else {
                                importGuide(importedText, requestToken)
                            }
                        }.onFailure { error ->
                            settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "XMLTV file failed: ${error.message ?: "read error"}"
                            toast("Could not read that XMLTV file")
                        }
                    }
                }
            }
            ImportType.YAHOO_SNAPSHOT -> {
                val result = runCatching {
                    requireNotNull(contentResolver.openInputStream(uri)).use(YahooMatchupSnapshot::read)
                }
                result.onSuccess(::applyYahooSnapshot).onFailure { toast("Invalid Yahoo snapshot") }
            }
            ImportType.COMMISSIONER -> importCommissionerBoard(uri)
            ImportType.EXTERNAL_CAPTIONS -> importExternalCaptions(uri)
            ImportType.LOCAL_WATCH_STATE -> importLocalWatchState(uri)
            ImportType.LOCAL_METADATA -> importLocalMetadata(uri)
            ImportType.HOUSEHOLD_BACKUP -> importHouseholdBackup(uri)
            null -> Unit
        }
    }

    private fun importPlaylist(text: String) {
        val parsed = runCatching { M3uParser.parse(text) }.getOrDefault(emptyList())
        if (parsed.isEmpty()) {
            toast("No M3U channels found")
            return
        }
        activatePlaylist(parsed, "Imported ${parsed.size} playlist channels")
    }

    private fun promptForM3uUrl() {
        val urlInput = inputField("https://provider.example/playlist.m3u")
        AlertDialog.Builder(this)
            .setTitle("Load M3U from URL")
            .setMessage("The playlist is downloaded to this Shield and parsed locally. The URL is not saved in logs.")
            .setView(urlInput)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Load") { _, _ -> loadM3uUrl(urlInput.text.toString().trim()) }
            .show()
        urlInput.requestFocus()
    }

    private fun loadM3uUrl(url: String) {
        val scheme = runCatching { Uri.parse(url).scheme?.lowercase() }.getOrNull()
        if (url.isBlank() || scheme !in setOf("http", "https")) {
            toast("Enter an http or https M3U URL")
            return
        }
        settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "Downloading M3U playlist…"
        val requestToken = sourceRequestGate.begin()
        executeNetwork {
            val result = runCatching { downloadM3u(url) }
            mainHandler.post {
                if (!sourceRequestGate.isCurrent(requestToken)) return@post
                result.onSuccess { parsed ->
                    if (parsed.isEmpty()) {
                        toast("No M3U channels found at that URL")
                    } else {
                        activatePlaylist(parsed, "Loaded ${parsed.size} playlist channels from URL")
                    }
                }.onFailure { error ->
                    settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "M3U URL failed: ${error.message ?: "download error"}"
                    toast("Could not load that M3U URL")
                }
            }
        }
    }

    private fun downloadM3u(url: String): List<PlaylistChannel> {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "SundayRoom/0.1")
        return try {
            if (connection.responseCode !in 200..299) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().useLines { lines -> M3uParser.parse(lines) }
        } finally {
            connection.disconnect()
        }
    }

    private fun activatePlaylist(parsed: List<PlaylistChannel>, successMessage: String) {
        playlistChannels = parsed
        xtreamSessionActive = false
        xtreamConnectionStatus = XtreamConnectionStatus.UNKNOWN
        connectionCheckGate.begin()
        invalidateXtreamRequests()
        preferences.edit().remove(KEY_PLAYLIST).apply()
        clearLocalPreference(LOCAL_LAST_PROVIDER_STREAM_ID, KEY_LAST_PROVIDER_STREAM_ID)
        clearLocalPreference(LOCAL_LAST_PROVIDER_SERVER, KEY_LAST_PROVIDER_SERVER)
        clearLocalPreference(LOCAL_LAST_PROVIDER_USERNAME, KEY_LAST_PROVIDER_USERNAME)
        saveLocalBoolean(LOCAL_XTREAM_ACTIVE, KEY_XTREAM_ACTIVE, false)
        persistPlaylistAsync(parsed)
        currentChannel = parsed.firstOrNull { it.name.contains("RedZone", ignoreCase = true) } ?: parsed.first()
        playChannel(currentChannel!!)
        renderGuideRows()
        settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "${parsed.size} playlist channels · ${guide.programs.size} guide programmes"
        toast(successMessage)
    }

    private fun importGuide(text: String, requestToken: Long = guideRequestGate.begin()) {
        settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "Parsing XMLTV guide…"
        executeNetwork {
            val result = runCatching { XmlTvParser.parse(text) }
            mainHandler.post {
                if (!guideRequestGate.isCurrent(requestToken)) return@post
                result.onSuccess { parsed ->
                    guide = parsed
                    persistGuideAsync(text)
                    renderGuideRows()
                    settingsStatus.takeIf { ::settingsStatus.isInitialized }?.text = "${playlistChannels.size} playlist channels · ${guide.programs.size} guide programmes"
                    toast("Imported ${guide.programs.size} guide programmes")
                }.onFailure {
                    toast("Could not parse XMLTV guide")
                }
            }
        }
    }

    private fun reloadSampleFixtures() {
        val sampleChannels = M3uParser.parse(readAsset("sample.m3u"))
        if (sampleChannels.isEmpty()) {
            toast("Sample playlist is unavailable")
            return
        }
        clearYahooSnapshot("sample")
        fantasyRequestGate.begin()
        fantasyDataSource = FixtureFantasyDataSource()
        fantasySourceLabel = "Sample fixtures"
        fantasySourceStatus = "Sample fantasy data active"
        playlistChannels = sampleChannels
        guide = XmlTvParser.parse(readAsset("sample.xmltv"))
        guideRequestGate.begin()
        xtreamSessionActive = false
        xtreamConnectionStatus = XtreamConnectionStatus.UNKNOWN
        connectionCheckGate.begin()
        invalidateXtreamRequests()
        nextProviderLibraryRequestId()
        providerLibraryLoaded = false
        providerLibraryLoading = false
        providerLibraryCacheLoading = false
        providerLibraryCacheAvailable = false
        providerLibraryCacheSavedAtMs = 0L
        libraryMovies = MediaFixtures.movies
        librarySeries = MediaFixtures.series
        providerLibraryStatus = "Provider library is not loaded"
        movieLibraryQuery = ""
        seriesLibraryQuery = ""
        movieLibraryCategory = MediaLibraryFilter.ALL_CATEGORIES
        seriesLibraryCategory = MediaLibraryFilter.ALL_CATEGORIES
        movieLibraryVisibleCount = MAX_LIBRARY_CARDS
        seriesLibraryVisibleCount = MAX_LIBRARY_CARDS
        currentChannel = playlistChannels.firstOrNull { it.name.contains("RedZone", ignoreCase = true) }
        clearLocalPreference(LOCAL_FAVORITE_URL_ID, KEY_FAVORITE_URL)
        clearLocalPreference(LOCAL_FAVORITE_NAME_ID, KEY_FAVORITE_NAME)
        preferences.edit().remove(KEY_PLAYLIST).apply()
        runCatching {
            localPlaylistRepository.delete(LOCAL_PLAYLIST_CACHE_ID, System.currentTimeMillis())
        }
        runCatching {
            localGuideRepository.delete(LOCAL_GUIDE_CACHE_ID, System.currentTimeMillis())
        }
        clearLocalPreference(LOCAL_LAST_PROVIDER_STREAM_ID, KEY_LAST_PROVIDER_STREAM_ID)
        clearLocalPreference(LOCAL_LAST_PROVIDER_SERVER, KEY_LAST_PROVIDER_SERVER)
        clearLocalPreference(LOCAL_LAST_PROVIDER_USERNAME, KEY_LAST_PROVIDER_USERNAME)
        saveLocalBoolean(LOCAL_XTREAM_ACTIVE, KEY_XTREAM_ACTIVE, false)
        deleteExternalFile(PLAYLIST_CACHE_FILE)
        deleteExternalFile(GUIDE_CACHE_FILE)
        deleteExternalFile(PROVIDER_LIBRARY_CACHE_FILE)
        if (currentChannel != null) playChannel(currentChannel!!)
        renderGuideRows()
        settingsStatus.text = "${playlistChannels.size} playlist channels · ${guide.programs.size} guide programmes"
        xtreamStatus.text = "Sample fixtures active · saved Xtream login is paused"
        toast("Sample fixtures reloaded")
    }

    private fun connectSleeperFantasy() {
        val leagueId = fieldValue(sleeperLeagueInput, "Sleeper league ID").trim()
        val rosterValue = fieldValue(sleeperRosterInput, "Roster ID (optional)").trim()
        val rosterId = rosterValue.takeIf { it.isNotBlank() }?.toIntOrNull()
        if (leagueId.isBlank()) {
            fantasyStatusLabel.text = "Enter a Sleeper league ID"
            toast("Enter a Sleeper league ID first")
            return
        }
        if (rosterValue.isNotBlank() && rosterId == null) {
            fantasyStatusLabel.text = "Roster ID must be a number"
            toast("Roster ID must be a number")
            return
        }
        fantasyConnectButton.isEnabled = false
        val requestToken = fantasyRequestGate.begin()
        fantasyStatusLabel.text = "Connecting to Sleeper read-only data…"
        executeNetwork {
            val result = runCatching {
                SleeperFantasyDataSource(leagueId, rosterId).also { it.load() }
            }
            mainHandler.post {
                if (activityDestroyed || !fantasyRequestGate.isCurrent(requestToken)) return@post
                result.onSuccess { source ->
                    fantasyDataSource = com.sundayroom.app.data.FallbackFantasyDataSource(
                        primary = source,
                        fallback = FixtureFantasyDataSource()
                    )
                    fantasySourceLabel = "Sleeper read-only"
                    fantasySourceStatus = "Connected · live roster totals; play events unavailable"
                    clearYahooSnapshot("sleeper")
                    saveLocalPreference(LOCAL_SLEEPER_LEAGUE_ID, KEY_SLEEPER_LEAGUE_ID, leagueId)
                    if (rosterId == null) {
                        clearLocalPreference(LOCAL_SLEEPER_ROSTER_ID, KEY_SLEEPER_ROSTER_ID)
                    } else {
                        saveLocalPreference(LOCAL_SLEEPER_ROSTER_ID, KEY_SLEEPER_ROSTER_ID, rosterId.toString())
                    }
                    rebuildUiForFantasy()
                    toast("Sleeper matchup connected")
                }.onFailure {
                    fantasyConnectButton.isEnabled = true
                    fantasyStatusLabel.text = "Sleeper unavailable · previous fantasy source remains active"
                    toast("Could not load Sleeper matchup")
                }
            }
        }
    }

    private fun useSampleFantasyFixtures() {
        clearYahooSnapshot("sample")
        fantasyRequestGate.begin()
        fantasyDataSource = FixtureFantasyDataSource()
        fantasySourceLabel = "Sample fixtures"
        fantasySourceStatus = "Sample fantasy data active"
        rebuildUiForFantasy()
        toast("Sample fantasy fixtures active")
    }

    private fun setYahooAuthMessage(message: String) {
        yahooAuthMessage = message
        if (::yahooAuthStatus.isInitialized) yahooAuthStatus.text = message
    }

    private fun clearYahooSignIn() {
        yahooAuthGate.begin()
        yahooAttempt = null
        yahooPendingClientId = null
        yahooSession = null
        yahooClientId = null
        setYahooAuthMessage("Not signed in")
    }

    private fun showYahooClientIdDialog() {
        val input = inputField("Yahoo Client ID / Consumer Key").apply {
            isSaveEnabled = false
            setText(yahooClientId.orEmpty())
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Yahoo Client ID")
            .setMessage("Enter the public Client ID or Consumer Key, not the App ID or Client Secret.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                yahooClientId = input.text.toString().trim().takeIf { it.isNotEmpty() }
                setYahooAuthMessage(if (yahooClientId == null) "Enter a Yahoo Client ID" else "Client ID ready · select Test Yahoo sign-in")
            }
            .create()
        dialog.setOnShowListener {
            input.requestFocus()
            input.postDelayed({
                if (dialog.isShowing && input.hasFocus()) {
                    val keyboard = getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                    keyboard?.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                }
            }, 250L)
        }
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show()
    }

    private fun startYahooSignIn() {
        val client = yahooClientId.orEmpty()
        val attempt = runCatching { YahooAuthorizationAttempt.create(client, SystemClock.elapsedRealtime()) }.getOrNull()
        if (attempt == null) {
            setYahooAuthMessage("Enter a valid Yahoo Client ID")
            return
        }
        yahooAuthGate.begin()
        yahooAttempt = attempt
        yahooPendingClientId = client
        yahooSession = null
        val browser = Intent(Intent.ACTION_VIEW, Uri.parse(attempt.authorizationUrl())).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        try {
            startActivity(browser)
            setYahooAuthMessage("Complete Yahoo sign-in in your browser")
        } catch (_: android.content.ActivityNotFoundException) {
            yahooAttempt = null
            yahooPendingClientId = null
            setYahooAuthMessage("No browser available on this device")
        }
    }

    private fun handleYahooCallback(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW || intent.data?.scheme != "com.sundayroom.app.tv.preview") return
        val callback = intent.dataString
        intent.data = null // Do not retain authorization responses in the activity intent.
        val attempt = yahooAttempt
        val client = yahooPendingClientId
        if (callback == null || attempt == null || client == null) {
            setYahooAuthMessage("Sign-in expired; start again")
            return
        }
        when (val result = attempt.receive(callback, SystemClock.elapsedRealtime())) {
            null -> setYahooAuthMessage("Invalid or expired Yahoo sign-in response")
            YahooAuthorizationAttempt.Result.Declined -> {
                yahooAttempt = null
                yahooPendingClientId = null
                setYahooAuthMessage("Yahoo sign-in was declined")
            }
            is YahooAuthorizationAttempt.Result.Code -> {
                yahooAttempt = null
                yahooPendingClientId = null
                val request = yahooAuthGate.begin()
                setYahooAuthMessage("Checking Yahoo sign-in…")
                executeNetwork {
                    val response = YahooTokenExchange().exchangeCode(client, result.authorizationCode, result.codeVerifier)
                    mainHandler.post {
                        if (activityDestroyed || !yahooAuthGate.isCurrent(request)) return@post
                        when (response) {
                            is YahooTokenResult.Success -> {
                                yahooSession = response.tokens
                                setYahooAuthMessage("Yahoo sign-in succeeded · scores still use snapshot")
                            }
                            YahooTokenResult.AuthorizationRequired -> setYahooAuthMessage("Yahoo authorization failed; start again")
                            YahooTokenResult.TemporaryFailure -> setYahooAuthMessage("Yahoo unavailable; start sign-in again")
                            YahooTokenResult.InvalidResponse -> setYahooAuthMessage("Yahoo sign-in response unavailable")
                        }
                    }
                }
            }
        }
    }

    private fun yahooSnapshotFile() = android.util.AtomicFile(java.io.File(noBackupFilesDir, "yahoo-snapshot.json"))

    private fun clearYahooSnapshot(source: String) {
        yahooSnapshotFile().delete()
        preferences.edit().putString("fantasy_source", source).apply()
    }

    private fun restoreYahooSnapshot() {
        if (preferences.getString("fantasy_source", null) != "yahoo") return
        runCatching { yahooSnapshotFile().openRead().use(YahooMatchupSnapshot::read) }
            .onSuccess { selectYahooSnapshot(it) }
            .onFailure { fantasySourceStatus = "Saved Yahoo snapshot unavailable · sample fixtures shown" }
    }

    private fun selectYahooSnapshot(snapshot: YahooMatchupSnapshot) {
        fantasyDataSource = snapshot
        fantasySourceLabel = "Yahoo snapshot"
        fantasySourceStatus = "Yahoo snapshot · not live · ${snapshot.matchup.snapshotLabel}"
    }

    private fun applyYahooSnapshot(snapshot: YahooMatchupSnapshot) {
        val previous = fantasyDataSource as? YahooMatchupSnapshot
        if (previous != null && !snapshot.isNewerThan(previous)) {
            toast("Yahoo snapshot is already loaded or older")
            return
        }
        val file = yahooSnapshotFile()
        val saved = runCatching {
            val stream = file.startWrite()
            try {
                stream.write(snapshot.json.toByteArray(Charsets.UTF_8))
                file.finishWrite(stream)
            } catch (error: Exception) {
                file.failWrite(stream)
                throw error
            }
        }
        if (saved.isFailure) {
            toast("Could not save Yahoo snapshot")
            return
        }
        preferences.edit().putString("fantasy_source", "yahoo").apply()
        fantasyRequestGate.begin()
        selectYahooSnapshot(snapshot)
        fantasyStatusLabel.text = fantasySourceStatus
        fantasyConnectButton.isEnabled = true
        val matchup = snapshot.matchup
        gameMatchupHeading.text = "${matchup.weekLabel} · ${matchup.leagueName}"
        renderGameMatchupSidebar()
        if (expandedTab == GameDayTab.MATCHUP) renderExpandedSidebarTab()
        renderFantasyIsland()
        renderWatchNext()
        val change = previous?.let(snapshot::scoreChange)
        if (change == null) toast("Yahoo matchup snapshot imported")
        else if (screen == Screen.SETTINGS) toast("Yahoo matchup snapshot updated")
        else showScoreAlert(change)
    }

    private fun chooseScoreAlertMode() {
        val choices = FantasyScoreAlertMode.entries
        AlertDialog.Builder(this).setTitle("Fantasy score alerts")
            .setSingleChoiceItems(choices.map { it.label }.toTypedArray(), choices.indexOf(scoreAlertMode)) { dialog, which ->
                scoreAlertMode = choices[which]
                saveLocalPreference(LOCAL_SCORE_ALERT_MODE, KEY_SCORE_ALERT_MODE, scoreAlertMode.key)
                clearScoreAlert()
                if (::scoreAlertButton.isInitialized) scoreAlertButton.text = "Score alerts · ${scoreAlertMode.label}"
                dialog.dismiss()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun clearScoreAlert() {
        mainHandler.removeCallbacks(dismissScoreAlert)
        scoreAlertView?.let { view ->
            view.animate().cancel()
            (view.parent as? ViewGroup)?.removeView(view)
        }
        scoreAlertView = null
    }

    private fun showScoreAlert(change: FantasyScoreChange, preview: Boolean = false) {
        if (activityDestroyed || !::content.isInitialized) return
        val fantasyViewing = screen in setOf(Screen.GAME_DAY, Screen.EXPANDED, Screen.ISLAND)
        if (!scoreAlertMode.allows(fantasyViewing, screen == Screen.CINEMA)) return
        clearScoreAlert()
        // Opposite vertical edge from Island; reserve bottom caption/control space.
        val bottom = screen == Screen.ISLAND && islandSettings.corner in setOf(IslandCorner.TOP_LEFT, IslandCorner.TOP_RIGHT)
        val width = minOf(dp(340), (resources.displayMetrics.widthPixels * 0.50f).toInt())
        val params = FrameLayout.LayoutParams(width.coerceAtLeast(1), -2,
            Gravity.CENTER_HORIZONTAL or (if (bottom) Gravity.BOTTOM else Gravity.TOP))
        params.setMargins(0, dp(12), 0, if (bottom) (resources.displayMetrics.heightPixels * 0.18f).toInt() else dp(12))
        val green = color("#A7F3A0")
        val red = color("#FFADAD")
        val neutral = color("#D6DCE5")
        fun ink(value: Double, favorable: Boolean) = when {
            value == 0.0 -> neutral
            favorable -> green
            else -> red
        }
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isFocusable = false
            isClickable = false
            setPadding(dp(16), dp(9), dp(16), dp(9))
            background = roomPanel(color("#F2111821"), 12)
            elevation = dp(8).toFloat()
            fun line(text: String, size: Float, tint: Int, bold: Boolean = false) = TextView(this@MainActivity).apply {
                this.text = text
                setTextSize(size)
                setTextColor(tint)
                typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
                gravity = Gravity.CENTER
            }
            addView(line(if (preview) "PREVIEW · SAMPLE SCORE CHANGE" else "YAHOO SNAPSHOT · SCORE CHANGE", 11f, neutral, true))
            val row = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(line("You ${change.signed(change.mine)}", 18f, ink(change.mine, change.mine > 0), true),
                LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(line("Opponent ${change.signed(change.opponent)}", 18f, ink(change.opponent, change.opponent < 0), true),
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(row)
            addView(line(change.marginLabel(), 12f, ink(change.marginChange, change.marginChange > 0)))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            alpha = 0f
        }
        scoreAlertView = banner
        content.addView(banner, params)
        banner.animate().alpha(1f).setDuration(180L).start()
        mainHandler.postDelayed(dismissScoreAlert, 4500L)
    }

    private fun renderGameMatchupSidebar() {
        val matchup = fantasyDataSource.currentMatchup()
        gameMatchupSidebar.removeAllViews()
        gameMatchupSidebar.addView(matchupScorecard(matchup))
        gameMatchupSidebar.addView(space(8))
        gameMatchupSidebar.addView(roster(matchup.myTeam, myTeamColor, limit = 3))
        gameMatchupSidebar.addView(space(6))
        gameMatchupSidebar.addView(roster(matchup.opponent, opponentColor, limit = 3))
        gameMatchupSidebar.addView(button("Both rosters") { showFullMatchupRosters() }, LinearLayout.LayoutParams(-1, dp(48)))
    }

    private fun rebuildUiForFantasy() {
        val currentScreen = screen
        buildUi()
        showScreen(currentScreen)
    }

    private fun testCompanionConnection() {
        val rawUrl = fieldValue(companionUrlInput, "http://192.168.1.20:57095/?room=…")
        val endpoint = CompanionEndpointParser.parse(rawUrl)
        if (endpoint == null) {
            companionStatus.text = "Invalid room link"
            toast("Paste the room link from sundayroom-room-link.txt")
            return
        }
        companionEndpoint = endpoint
        saveLocalPreference(LOCAL_COMPANION_URL, KEY_COMPANION_URL, rawUrl)
        companionStatus.text = "Testing PC companion…"
        val requestToken = companionRequestGate.begin()
        executeNetwork {
            val result = runCatching { CompanionClient(endpoint).check() }
            mainHandler.post {
                if (!companionRequestGate.isCurrent(requestToken)) return@post
                result.onSuccess { status ->
                    companionStatus.text = "Connected · PC companion v${status.version}"
                    toast("PC companion connected")
                }.onFailure {
                    companionStatus.text = "PC companion unavailable"
                    toast("Could not reach the PC companion")
                }
            }
        }
    }

    private fun pairCompanionDevice() {
        val rawUrl = fieldValue(companionUrlInput, "http://192.168.1.20:57095/?room=…")
        val endpoint = CompanionEndpointParser.parse(rawUrl)
        if (endpoint == null) {
            companionStatus.text = "Invalid room link"
            toast("Test the PC companion before pairing this Shield")
            return
        }
        companionEndpoint = endpoint
        saveLocalPreference(LOCAL_COMPANION_URL, KEY_COMPANION_URL, rawUrl)
        val deviceId = "shield-" + Build.MODEL.lowercase()
            .replace(Regex("[^a-z0-9._-]"), "-")
            .trim('-')
            .take(64)
            .ifBlank { "shield-device" }
        val label = Build.MODEL.trim().ifBlank { "Sunday Room Shield" }.take(120)
        companionStatus.text = "Pairing $label…"
        val requestToken = companionRequestGate.begin()
        executeNetwork {
            val result = runCatching {
                CompanionClient(endpoint).pairDevice(deviceId, label)
            }
            mainHandler.post {
                if (!companionRequestGate.isCurrent(requestToken)) return@post
                result.onSuccess { grant ->
                    companionDeviceGrant?.clear()
                    companionDeviceGrant = grant
                    companionStatus.text = "Paired $label · runtime token active"
                    toast("Shield paired · local sync is ready")
                }.onFailure {
                    companionStatus.text = "Shield pairing unavailable"
                    toast("Could not pair this Shield with the PC companion")
                }
            }
        }
    }

    private fun defaultHouseholdSnapshot(): HouseholdDirectorySnapshot {
        val profile = HouseholdProfile(DEFAULT_PROFILE_ID, "Home")
        return HouseholdDirectorySnapshot(
            householdId = "home-household",
            profiles = listOf(profile),
            devices = listOf(
                HouseholdDevice(
                    deviceId = currentHouseholdDeviceId(),
                    displayName = Build.MODEL.trim().ifBlank { "Sunday Room Shield" }.take(80),
                    platform = currentHouseholdPlatform(),
                    selectedProfileId = profile.profileId
                )
            )
        )
    }

    private fun currentHouseholdDeviceId(): String = "device-" + Build.MODEL
        .lowercase()
        .replace(Regex("[^a-z0-9._-]"), "-")
        .trim('-')
        .take(64)
        .ifBlank { "sunday-room-device" }

    private fun currentHouseholdPlatform(): SundayRoomPlatform = when {
        Build.MANUFACTURER.contains("nvidia", ignoreCase = true) -> SundayRoomPlatform.NVIDIA_SHIELD
        Build.MODEL.contains("shield", ignoreCase = true) -> SundayRoomPlatform.NVIDIA_SHIELD
        else -> SundayRoomPlatform.ANDROID_TV
    }

    private fun ensureCurrentHouseholdDevice() {
        val deviceId = currentHouseholdDeviceId()
        if (householdDirectory.snapshot().devices.any { it.deviceId == deviceId }) return
        val profileId = householdDirectory.snapshot().profiles.first().profileId
        runCatching {
            householdDirectory.upsertDevice(
                HouseholdDevice(
                    deviceId = deviceId,
                    displayName = Build.MODEL.trim().ifBlank { "Sunday Room device" }.take(80),
                    platform = currentHouseholdPlatform(),
                    selectedProfileId = profileId
                )
            )
            check(persistHouseholdDirectory()) { "Could not save room profiles on this device" }
        }
    }

    private fun persistHouseholdDirectory(): Boolean {
        return runCatching {
            localHouseholdStore.save(householdDirectory.snapshot(), System.currentTimeMillis().coerceAtLeast(0L))
            true
        }.onFailure {
            toast("Could not save room profiles on this device")
        }.getOrDefault(false)
    }

    private fun activeHouseholdProfileId(): String {
        val snapshot = householdDirectory.snapshot()
        val currentDevice = snapshot.devices.firstOrNull { it.deviceId == currentHouseholdDeviceId() }
        return currentDevice?.selectedProfileId?.takeIf { id -> snapshot.profiles.any { it.profileId == id } }
            ?: snapshot.profiles.first().profileId
    }

    private fun renderHouseholdPanel() {
        if (!::householdStatus.isInitialized) return
        val snapshot = householdDirectory.snapshot()
        val currentDevice = snapshot.devices.firstOrNull { it.deviceId == currentHouseholdDeviceId() }
        val activeProfile = snapshot.profiles.firstOrNull { it.profileId == activeHouseholdProfileId() }
        val deviceState = when (currentDevice?.status) {
            HouseholdDeviceStatus.REVOKED -> " · this device is revoked"
            else -> ""
        }
        householdStatus.text = "${activeProfile?.displayName ?: "Home"} is active on this device · ${snapshot.profiles.size} profiles · ${snapshot.activeDevices().size} active devices$deviceState"

        householdProfileList.removeAllViews()
        snapshot.profiles.forEach { profile ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val selected = profile.profileId == activeHouseholdProfileId()
            val profileButton = button(
                "${if (selected) "✓  " else ""}${profile.displayName}  ·  ${profile.kind.name.lowercase().replaceFirstChar { it.uppercase() }}"
            ) { selectHouseholdProfile(profile.profileId) }
            profileButton.contentDescription = "Use ${profile.displayName} profile on this device"
            row.addView(profileButton, LinearLayout.LayoutParams(0, dp(52), 1f))
            if (snapshot.profiles.size > 1) {
                row.addView(space(8))
                row.addView(button("Remove") { confirmRemoveHouseholdProfile(profile) }, LinearLayout.LayoutParams(dp(106), dp(52)))
            }
            householdProfileList.addView(row)
            householdProfileList.addView(space(6))
        }

        householdDeviceList.removeAllViews()
        if (snapshot.devices.isEmpty()) {
            householdDeviceList.addView(label("No devices registered yet.", 13f, mutedColor, false))
        } else {
            snapshot.devices.forEach { device ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val assignedProfile = snapshot.profiles.firstOrNull { it.profileId == device.selectedProfileId }?.displayName
                    ?: "No profile selected"
                val isCurrent = device.deviceId == currentHouseholdDeviceId()
                val currentLabel = if (isCurrent) " · This device" else ""
                val statusLabel = if (device.status == HouseholdDeviceStatus.ACTIVE) "Active" else "Revoked"
                row.addView(
                    label("${device.displayName}$currentLabel\n${platformLabel(device.platform)} · $statusLabel · $assignedProfile", 13f, textColor, false),
                    LinearLayout.LayoutParams(0, dp(60), 1f)
                )
                if (!isCurrent && device.status == HouseholdDeviceStatus.ACTIVE) {
                    row.addView(button("Revoke") { revokeHouseholdDevice(device) }, LinearLayout.LayoutParams(dp(106), dp(52)))
                }
                householdDeviceList.addView(row)
                householdDeviceList.addView(space(4))
            }
        }
    }

    private fun platformLabel(platform: SundayRoomPlatform): String = platform.name
        .lowercase()
        .replace('_', ' ')
        .replaceFirstChar { it.uppercase() }

    private fun selectHouseholdProfile(profileId: String) {
        val result = runCatching {
            householdDirectory.selectProfile(currentHouseholdDeviceId(), profileId)
            check(persistHouseholdDirectory()) { "Could not save room profiles on this device" }
        }
        result.onSuccess {
            watchAuthority = runCatching { watchAuthorityStore.load(profileId)?.authority }
                .getOrNull() ?: WatchAuthority.LOCAL
            if (::watchAuthorityButton.isInitialized) watchAuthorityButton.text = watchAuthorityLabel()
            renderHouseholdPanel()
            toast("${householdDirectory.snapshot().profiles.first { it.profileId == profileId }.displayName} profile selected")
        }.onFailure {
            toast("This device cannot switch profiles while revoked")
        }
    }

    private fun showAddHouseholdProfileDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(4), dp(22), 0)
        }
        val nameInput = inputField("Profile name").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        form.addView(nameInput, LinearLayout.LayoutParams(-1, dp(56)))
        form.addView(space(10))
        var selectedKind = HouseholdProfileKind.ADULT
        lateinit var kindButton: Button
        kindButton = button("Type: Adult") {
            selectedKind = when (selectedKind) {
                HouseholdProfileKind.ADULT -> HouseholdProfileKind.CHILD
                HouseholdProfileKind.CHILD -> HouseholdProfileKind.GUEST
                HouseholdProfileKind.GUEST -> HouseholdProfileKind.ADULT
            }
            kindButton.text = "Type: ${selectedKind.name.lowercase().replaceFirstChar { it.uppercase() }}"
        }
        form.addView(kindButton, LinearLayout.LayoutParams(-1, dp(52)))
        val dialog = AlertDialog.Builder(this)
            .setTitle("Add room profile")
            .setMessage("Profiles are stored locally and can be selected independently on this device.")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Add", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val displayName = nameInput.text.toString().trim()
                if (displayName.isBlank()) {
                    nameInput.error = "Enter a profile name"
                    return@setOnClickListener
                }
                val profileId = householdProfileId(displayName)
                val added = runCatching {
                    householdDirectory.upsertProfile(HouseholdProfile(profileId, displayName, selectedKind))
                    check(persistHouseholdDirectory()) { "Could not save room profiles on this device" }
                }
                added.onSuccess {
                    renderHouseholdPanel()
                    dialog.dismiss()
                    toast("$displayName profile added")
                }.onFailure {
                    nameInput.error = it.message ?: "Profile name is not valid"
                }
            }
        }
        dialog.show()
    }

    private fun householdProfileId(displayName: String): String {
        val base = displayName.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(48)
            .ifBlank { "profile" }
        val existing = householdDirectory.snapshot().profiles.map { it.profileId }.toSet()
        var candidate = base
        var suffix = 2
        while (candidate in existing) {
            candidate = "$base-$suffix"
            suffix += 1
        }
        return candidate
    }

    private fun confirmRemoveHouseholdProfile(profile: HouseholdProfile) {
        AlertDialog.Builder(this)
            .setTitle("Remove ${profile.displayName}?")
            .setMessage("Device selections for this profile will be cleared. This does not delete playback history outside the household directory.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Remove") { _, _ ->
                val wasActive = activeHouseholdProfileId() == profile.profileId
                runCatching {
                    householdDirectory.removeProfile(profile.profileId)
                    check(persistHouseholdDirectory()) { "Could not save room profiles on this device" }
                    if (wasActive) {
                        watchAuthority = WatchAuthority.LOCAL
                    }
                    renderHouseholdPanel()
                    if (::watchAuthorityButton.isInitialized) watchAuthorityButton.text = watchAuthorityLabel()
                }.onFailure { toast(it.message ?: "Profile could not be removed") }
            }
            .show()
    }

    private fun revokeHouseholdDevice(device: HouseholdDevice) {
        AlertDialog.Builder(this)
            .setTitle("Revoke ${device.displayName}?")
            .setMessage("This device will remain visible but will no longer be allowed to sync.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Revoke") { _, _ ->
                runCatching {
                    householdDirectory.revokeDevice(device.deviceId)
                    check(persistHouseholdDirectory()) { "Could not save room profiles on this device" }
                    renderHouseholdPanel()
                }.onFailure { toast(it.message ?: "Device could not be revoked") }
            }
            .show()
    }

    private fun syncCompanionPlaybackState() {
        val endpoint = companionEndpoint ?: return
        val channel = currentMediaTitle ?: currentChannel?.name ?: return
        val state = runCatching {
            CompanionPlaybackState(
                channel = channel,
                isPlaying = player.playbackState == Player.STATE_READY && player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L)
            )
        }.getOrNull() ?: return
        executeNetwork {
            runCatching {
                companionDeviceGrant?.let { grant ->
                    CompanionClient(endpoint).updatePlayback(state, grant)
                } ?: CompanionClient(endpoint).updatePlayback(state)
            }
        }
    }

    private fun roomTitle(): String = when (activeRoom.id) {
        "classic" -> "SundayRoom  //"
        "league" -> "SundayRoom  //  Doo Doo & Chuckles"
        else -> "SundayRoom  //  ${activeRoom.id}"
    }

    // Bind only app-owned colors. No rebuilding views, resetting inputs, or reattaching the player.
    private fun View.themed(paint: () -> Unit) {
        setTag(R.id.room_theme_paint, Runnable { paint() })
        paint()
    }

    private fun repaintRoom(view: View) {
        if (view === playerHost) return
        (view.getTag(R.id.room_theme_paint) as? Runnable)?.run()
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) repaintRoom(view.getChildAt(index))
        }
    }

    private fun stylePlaybackControls() {
        playerView.setShutterBackgroundColor(backgroundColor)
        val timeBar = playerView.findViewById<View>(androidx.media3.ui.R.id.exo_progress) as? DefaultTimeBar
        timeBar?.setPlayedColor(accentColor())
        timeBar?.setScrubberColor(Color.WHITE)
    }

    private fun applyRoomTheme(room: RoomTheme) {
        if (room == activeRoom) return
        activeRoom = room
        saveLocalPreference(LOCAL_THEME, KEY_THEME, room.id)
        window.statusBarColor = backgroundColor
        window.navigationBarColor = backgroundColor
        roomWordmark.text = roomTitle()
        themeButton.text = room.name
        repaintRoom(root)
        stylePlaybackControls()
    }

    private fun watchAuthorityLabel(): String = when (watchAuthority) {
        WatchAuthority.LOCAL -> "Authority: Local (default)"
        WatchAuthority.TRAKT -> "Authority: Trakt (connection not configured)"
        WatchAuthority.SIMKL -> "Authority: SIMKL (connection not configured)"
    }

    private fun cycleWatchAuthority() {
        watchAuthority = when (watchAuthority) {
            WatchAuthority.LOCAL -> WatchAuthority.TRAKT
            WatchAuthority.TRAKT -> WatchAuthority.SIMKL
            WatchAuthority.SIMKL -> WatchAuthority.LOCAL
        }
        val selection = WatchAuthoritySelection(
            profileId = activeHouseholdProfileId(),
            authority = watchAuthority,
            changedAtMs = System.currentTimeMillis().coerceAtLeast(0L)
        )
        val saved = runCatching { watchAuthorityStore.save(selection) }.isSuccess
        if (!saved) {
            saveLocalPreference(LOCAL_WATCH_AUTHORITY, KEY_WATCH_AUTHORITY, watchAuthority.name)
        }
        watchAuthorityButton.text = watchAuthorityLabel()
        toast("${watchAuthority.name.lowercase().replaceFirstChar { it.uppercase() }} authority selected")
    }

    private fun bufferProfileLabel(): String = "Buffer profile: ${bufferProfile.label} · applies on next launch"

    private fun cycleBufferProfile() {
        bufferProfile = bufferProfile.next()
        saveLocalPreference(LOCAL_BUFFER_PROFILE, KEY_BUFFER_PROFILE, bufferProfile.key)
        bufferProfileButton.text = bufferProfileLabel()
        toast("${bufferProfile.label} buffering profile saved for next launch")
    }

    private fun inputField(hint: String, secret: Boolean = false): EditText = EditText(this).apply {
        this.hint = hint
        setHintTextColor(mutedColor())
        setTextColor(textColor())
        setTextSize(15f)
        setSingleLine(true)
        inputType = if (secret) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        setPadding(dp(14), 0, dp(14), 0)
        minHeight = dp(52)
        themed { background = rounded(surfaceAltColor, dp(8)) }
    }

    private fun renderWatchNext() {
        if (!::watchNextList.isInitialized) return
        watchNextList.removeAllViews()
        val matchup = fantasyDataSource.currentMatchup()
        val fantasyTargets = FantasyWatchNextSelector.select(
            FantasyWatchTargetBuilder.fromMatchup(matchup),
            limit = 3
        )
        if (fantasyTargets.isNotEmpty()) {
            val row = LinearLayout(this).apply { orientation = if (isWideGameDay()) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
            fantasyTargets.forEachIndexed { index, target ->
                val status = target.gameStatus.name.lowercase().replaceFirstChar { it.uppercase() }
                val displayStatus = if (matchup.status == FantasyDataStatus.SAMPLE) "Sample · $status" else status
                val feed = target.authorizedChannelName ?: "No authorized feed"
                val side = if (target.team == com.sundayroom.app.data.FantasyRecapTeam.MY_TEAM) "Your player" else "Opponent"
                val tile = button("${target.title}\n${target.playerName} · $side\n$displayStatus · $feed") {
                    playFantasyWatchTarget(target)
                }.apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    setTextSize(14f)
                    text = SpannableString(text).apply {
                        setSpan(RelativeSizeSpan(1.28f), 0, target.title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    maxLines = 4
                    ellipsize = TextUtils.TruncateAt.END
                    contentDescription = "${matchup.status.label} · ${fantasyWatchNextTitle(target)}"
                }
                val params = if (isWideGameDay()) LinearLayout.LayoutParams(0, dp(100), 1f).apply {
                    if (index > 0) marginStart = dp(8)
                } else LinearLayout.LayoutParams(-1, dp(82)).apply { topMargin = dp(6) }
                row.addView(tile, params)
            }
            watchNextList.addView(row)
            watchNextList.addView(space(8))
        }
        val cards = if (providerLibraryLoaded) libraryMovies + librarySeries else MediaFixtures.movies + MediaFixtures.series
        val items = WatchNextSelector.select(cards, mediaWatchStates)
        if (items.isEmpty()) {
            if (fantasyTargets.isEmpty()) {
                watchNextList.addView(label("Nothing is waiting locally yet.", 13f, mutedColor, false))
            } else {
                watchNextList.addView(label("No local movie or series progress yet.", 13f, mutedColor, false))
            }
            return
        }
        watchNextList.addView(label("Continue watching", 18f, textColor, true))
        items.forEach { item ->
            val action = when {
                item.media.playbackUrl != null -> { { playMedia(item.media) } }
                item.media.kind == MediaKind.SERIES && item.media.providerSeriesId != null -> { { loadSeriesEpisodes(item.media) } }
                else -> { { showScreen(if (item.media.kind == MediaKind.MOVIE) Screen.MOVIES else Screen.SERIES) } }
            }
            watchNextList.addView(
                button(watchNextTitle(item), action = action).apply {
                    contentDescription = "Open ${item.media.title} from Watch Next"
                },
                LinearLayout.LayoutParams(-1, dp(54))
            )
            watchNextList.addView(space(6))
        }
    }

    private fun fantasyWatchNextTitle(target: FantasyWatchTarget): String {
        val status = target.gameStatus.name.lowercase().replaceFirstChar { it.uppercase() }
        val feed = target.authorizedChannelName ?: "No authorized feed"
        return "${target.title}  ·  ${target.playerName}  ·  $status  ·  $feed"
    }

    private fun playFantasyWatchTarget(target: FantasyWatchTarget) {
        val channel = target.authorizedChannelId?.let { id ->
            playlistChannels.firstOrNull { it.id.equals(id, ignoreCase = true) }
        } ?: target.authorizedChannelName?.let { name ->
            playlistChannels.firstOrNull { it.name.equals(name, ignoreCase = true) } ?:
                playlistChannels.firstOrNull { it.name.contains(name, ignoreCase = true) }
        }
        if (channel == null) {
            toast("No authorized feed for ${target.title}")
            return
        }
        playChannel(channel)
    }

    private fun watchNextTitle(item: WatchNextItem): String {
        val progress = item.state?.takeIf { it.positionMs > 0L }?.let { "Resume at ${formatWatchPosition(it.positionMs)}" }
            ?: item.media.progressLabel
            ?: "Continue"
        return "${item.media.title}  ·  $progress"
    }

    private fun isWideGameDay(): Boolean = resources.configuration.screenWidthDp >= 800

    private fun scoreLabel(score: Double): String = "%.2f".format(java.util.Locale.US, score)

    private fun matchupMarginLabel(myScore: Double, opponentScore: Double): String {
        val margin = myScore - opponentScore
        return when (MatchupStateResolver.resolve(myScore, opponentScore)) {
            MatchupState.LEADING -> "Leading by ${scoreLabel(margin)}"
            MatchupState.TRAILING -> "Trailing by ${scoreLabel(-margin)}"
            MatchupState.TIED -> "Tied at ${scoreLabel(myScore)}"
        }
    }

    private fun matchupScorecard(matchup: FantasyMatchup): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(label(matchup.status.label, 12f, warmColor, true))
        matchup.snapshotLabel?.let { addView(label(it, 10f, mutedColor, false)) }
        val teams = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(matchup.myTeam to myTeamColor, matchup.opponent to opponentColor).forEachIndexed { index, (team, ink) ->
            val cell = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(6), dp(4), dp(6), dp(4))
                if (index == 1) gravity = Gravity.END
                addView(label(team.name, 15f, textColor, true).apply {
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                })
                addView(label(scoreLabel(team.score), 30f, ink, true).apply {
                    maxLines = 1
                    gravity = if (index == 1) Gravity.END or Gravity.CENTER_VERTICAL else Gravity.START or Gravity.CENTER_VERTICAL
                    if (Build.VERSION.SDK_INT >= 26) setAutoSizeTextTypeUniformWithConfiguration(16, 30, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                }, LinearLayout.LayoutParams(-1, dp(43)))
                if (matchup.status == FantasyDataStatus.SAMPLE) {
                    addView(label("Proj. ${scoreLabel(team.projectedScore)}", 11f, mutedColor, false))
                } else if (matchup.forecastLabel != null && team.projectedScore.isFinite()) {
                    addView(label("${matchup.forecastLabel} ${scoreLabel(team.projectedScore)}", 11f, mutedColor, false))
                }
            }
            teams.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
        }
        addView(teams)
        matchup.myWinProbability?.let { addView(label("Yahoo win estimate · You ${(it * 100).toInt()}%", 11f, mutedColor, false)) }
        // This bar visualizes only the displayed points, never win odds.
        val share = com.sundayroom.app.data.GameDayPresentation.scoreShare(matchup.myTeam.score, matchup.opponent.score)
        if (share != null) {
            addView(label("Current point share", 10f, mutedColor, false))
            val bar = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                addView(View(this@MainActivity).apply {
                    themed { background = rounded(myTeamColor(), dp(4)) }
                }, LinearLayout.LayoutParams(0, -1, share))
                addView(View(this@MainActivity).apply {
                    themed { background = rounded(opponentColor(), dp(4)) }
                }, LinearLayout.LayoutParams(0, -1, 1f - share))
            }
            addView(bar, LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(4); bottomMargin = dp(4) })
        }
        addView(label(matchupMarginLabel(matchup.myTeam.score, matchup.opponent.score), 15f, textColor, true))
    }

    private fun roster(team: FantasyTeam, nameColor: () -> Int, limit: Int = Int.MAX_VALUE): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(9), dp(6), dp(9), dp(6))
        themed { background = roomPanel(surfaceAltColor, 10) }
        addView(label(team.name, 13f, nameColor, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        team.players.take(limit).forEach { player ->
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(label(player.position, 11f, nameColor, true), LinearLayout.LayoutParams(dp(26), -2))
            val playerInfo = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
            playerInfo.addView(label(player.name, 13f, textColor, true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            if (limit == Int.MAX_VALUE) playerInfo.addView(label(player.matchup, 11f, mutedColor, false).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            row.addView(playerInfo, LinearLayout.LayoutParams(0, -2, 1f))
            val points = player.gameState.currentPoints?.takeIf { it.isFinite() }?.let(::scoreLabel)
            if (points != null) row.addView(label(points, 14f, nameColor, true))
            addView(row)
        }
    }

    private fun showFullMatchupRosters() {
        val matchup = fantasyDataSource.currentMatchup()
        val scroll = ScrollView(this)
        val rows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            addView(matchupScorecard(matchup))
            addView(roster(matchup.myTeam, myTeamColor))
            addView(space(8))
            addView(roster(matchup.opponent, opponentColor))
        }
        scroll.addView(rows)
        AlertDialog.Builder(this).setTitle("Both rosters").setView(scroll)
            .setPositiveButton("Close", null).show()
    }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(18), dp(20), dp(20))
        themed { background = roomPanel(surfaceColor, 14) }
    }

    private fun navButton(title: String, action: () -> Unit): Button = button(title, action = action).apply {
        setTextSize(if (isWideGameDay()) 14f else 11f)
        setPadding(dp(if (isWideGameDay()) 14 else 2), 0, dp(if (isWideGameDay()) 14 else 2), 0)
        maxLines = 2
        themed {
            background = android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), rounded(accentColor(), dp(8)))
                addState(intArrayOf(android.R.attr.state_selected), roomPanel(surfaceAltColor, 8, selected = true))
                addState(intArrayOf(), rounded(Color.TRANSPARENT, dp(8)))
            }
            setTextColor(ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf(android.R.attr.state_selected), intArrayOf()),
                intArrayOf(color("#090E18"), accentColor(), mutedColor())
            ))
        }
    }

    private fun button(title: String, stableId: Int? = null, action: () -> Unit): Button = Button(this).apply {
        stableId?.let { id = it }
        text = title
        setTextColor(textColor())
        setTextSize(14f)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        isAllCaps = false
        isFocusable = true
        isFocusableInTouchMode = true
        minHeight = dp(48)
        minimumHeight = dp(48)
        stateListAnimator = null
        themed {
            background = controlBackground(surfaceAltColor, accentColor())
            setTextColor(ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                intArrayOf(color("#090E18"), textColor())
            ))
        }
        setOnClickListener { action() }
    }

    private fun primaryButton(title: String, action: () -> Unit): Button = button(title, action = action).apply {
        themed {
            background = android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), rounded(Color.WHITE, dp(8)))
                addState(intArrayOf(), rounded(accentColor(), dp(8)))
            }
            setTextColor(color("#090E18"))
        }
    }

    private fun label(text: String, size: Float, color: () -> Int, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        themed { setTextColor(color()) }
        setTextSize(size)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        includeFontPadding = false
        setPadding(0, dp(2), 0, dp(2))
    }

    private fun progressOverlay(): View = ProgressBar(this).apply {
        isIndeterminate = true
        visibility = View.GONE
    }

    private fun space(size: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(size, size)
    }

    private fun navButtonParams() = LinearLayout.LayoutParams(-2, -1).apply { marginStart = dp(6) }

    private fun rounded(fill: Int, radius: Int): android.graphics.drawable.GradientDrawable = android.graphics.drawable.GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radius.toFloat()
    }

    private fun roomPanel(fill: Int, radius: Int, selected: Boolean = false): android.graphics.drawable.GradientDrawable =
        rounded(fill, dp(radius)).apply {
            setStroke(dp(1).coerceAtLeast(1), if (selected) accentColor() else Color.argb(38, 255, 255, 255))
        }

    private fun controlBackground(normal: Int, focused: Int): android.graphics.drawable.StateListDrawable = android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), rounded(focused, dp(8)))
        addState(intArrayOf(), roomPanel(normal, 8))
    }

    private fun clockLabel(value: String): String {
        val digits = value.filter { it.isDigit() }
        return if (digits.length >= 12) "${digits.substring(8, 10)}:${digits.substring(10, 12)}" else "--:--"
    }

    private fun formatWatchPosition(positionMs: Long): String {
        val totalSeconds = positionMs.coerceAtLeast(0L) / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    private fun readAsset(name: String): String = assets.open(name).bufferedReader().use { it.readText() }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun color(value: String): Int = Color.parseColor(value)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        activityDestroyed = true
        clearYahooSignIn()
        clearScoreAlert()
        cancelBufferingWatchdog()
        mainHandler.removeCallbacks(mediaWatchTicker)
        mainHandler.removeCallbacks(externalCaptionTicker)
        externalCaptionTickerScheduled = false
        companionRequestGate.begin()
        companionDeviceGrant?.clear()
        companionDeviceGrant = null
        mediaDetailsDialog?.dismiss()
        mediaDetailsDialog = null
        clearTmdbSession(updateControls = false)
        openSubtitlesSessionKey?.fill('\u0000')
        openSubtitlesSessionKey = null
        clearGeminiSessionKey(updateControls = false)
        subtitleRequestId += 1
        saveCurrentMediaWatchState()
        networkExecutor.shutdownNow()
        localStateDatabase.close()
        player.release()
        super.onDestroy()
    }

    private class BroadcastVideoSlot(context: Context) : FrameLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val width = View.MeasureSpec.getSize(widthMeasureSpec)
            val height = (width * 9 / 16).coerceAtLeast(1)
            super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        }
    }

    private class BroadcastFocusFrame(context: Context) : FrameLayout(context) {
        var onSelect: (() -> Unit)? = null
        var focusStrokeColor: Int = Color.WHITE
            set(value) {
                field = value
                if (hasFocus()) foreground = roundedForeground(value)
            }

        init {
            isFocusable = true
            isFocusableInTouchMode = true
            descendantFocusability = FOCUS_BLOCK_DESCENDANTS
            setOnFocusChangeListener { _, focused ->
                foreground = if (focused) roundedForeground(focusStrokeColor) else null
            }
            setOnClickListener { onSelect?.invoke() }
        }

        override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
            if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) && event.repeatCount == 0) {
                onSelect?.invoke()
                return true
            }
            return super.onKeyUp(keyCode, event)
        }

        private fun roundedForeground(stroke: Int): android.graphics.drawable.GradientDrawable = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke((3 * resources.displayMetrics.density).toInt().coerceAtLeast(2), stroke)
            cornerRadius = 12 * resources.displayMetrics.density
        }
    }

    companion object {
        private const val REQUEST_IMPORT = 4101
        private const val REQUEST_EXPORT = 4102
        private const val KEY_PLAYLIST = "playlist"
        private const val KEY_FAVORITE_URL = "favorite_url"
        private const val KEY_FAVORITE_NAME = "favorite_name"
        private const val KEY_FAVORITE_URLS = "favorite_urls"
        private const val LOCAL_FAVORITE_URL_ID = "favorite_url"
        private const val LOCAL_FAVORITE_NAME_ID = "favorite_name"
        private const val LOCAL_FAVORITE_URLS_ID = "favorite_urls"
        private const val LOCAL_SCORE_ALERT_MODE = "fantasy_score_alert_mode"
        private const val KEY_SCORE_ALERT_MODE = "fantasy_score_alert_mode"
        private const val LOCAL_ISLAND_SETTINGS = "fantasy_island_settings"
        private const val KEY_ISLAND_SETTINGS = "fantasy_island_settings"
        private const val LOCAL_THEME = "theme"
        private const val LOCAL_RESIZE_MODE = "resize_mode"
        private const val LOCAL_EXCLUDE_ADULT = "exclude_adult_channels"
        private const val KEY_THEME = "doo_doo_theme"
        private const val KEY_RESIZE_MODE = "resize_mode"
        private const val KEY_EXCLUDE_ADULT = "exclude_adult_channels"
        private const val KEY_MEDIA_WATCH_STATE = "media_watch_state"
        private const val LOCAL_WATCH_STATE_ID = "media"
        private const val KEY_GUIDE_MATCHES = "guide_matches"
        private const val LOCAL_GUIDE_MATCHES_ID = "guide_matches"
        private const val KEY_PREFERRED_AUDIO_LANGUAGE = "preferred_audio_language"
        private const val KEY_PREFERRED_CAPTION_LANGUAGE = "preferred_caption_language"
        private const val KEY_ALLOW_OPEN_SUBTITLES = "allow_open_subtitles"
        private const val KEY_ALLOW_AI_TRANSLATION = "allow_ai_translation"
        private const val KEY_ALLOW_REMOTE_AI = "allow_remote_ai"
        private const val KEY_COMPANION_URL = "companion_url"
        private const val KEY_BUFFER_PROFILE = "buffer_profile"
        private const val KEY_WATCH_AUTHORITY = "watch_authority"
        private const val LOCAL_WATCH_AUTHORITY = "watch_authority"
        private const val DEFAULT_PROFILE_ID = "home"
        private const val ACTION_PREVIEW_SCORE_ALERT = "com.sundayroom.app.action.PREVIEW_SCORE_ALERT"
        private const val ACTION_IMPORT_YAHOO_SNAPSHOT = "com.sundayroom.app.action.IMPORT_YAHOO_SNAPSHOT"
        private const val ACTION_SAVE_PLAYBACK_DIAGNOSTICS = "com.sundayroom.app.action.SAVE_PLAYBACK_DIAGNOSTICS"
        private const val PLAYBACK_TIMELINE_DEBUG_FILE = "sundayroom-playback-timeline.txt"
        private const val LOCAL_PREFERRED_AUDIO_LANGUAGE = "preferred_audio_language"
        private const val LOCAL_PREFERRED_CAPTION_LANGUAGE = "preferred_caption_language"
        private const val LOCAL_ALLOW_OPEN_SUBTITLES = "allow_open_subtitles"
        private const val LOCAL_ALLOW_AI_TRANSLATION = "allow_ai_translation"
        private const val LOCAL_ALLOW_REMOTE_AI = "allow_remote_ai"
        private const val LOCAL_COMPANION_URL = "companion_url"
        private const val LOCAL_BUFFER_PROFILE = "buffer_profile"
        private const val KEY_XTREAM_REMEMBER = "xtream_remember"
        private const val KEY_XTREAM_ACTIVE = "xtream_active"
        private const val LOCAL_XTREAM_REMEMBER = "xtream_remember"
        private const val LOCAL_XTREAM_ACTIVE = "xtream_active"
        private const val KEY_SLEEPER_LEAGUE_ID = "sleeper_league_id"
        private const val KEY_SLEEPER_ROSTER_ID = "sleeper_roster_id"
        private const val LOCAL_SLEEPER_LEAGUE_ID = "sleeper_league_id"
        private const val LOCAL_SLEEPER_ROSTER_ID = "sleeper_roster_id"
        private const val KEY_LAST_PROVIDER_STREAM_ID = "last_provider_stream_id"
        private const val KEY_LAST_PROVIDER_SERVER = "last_provider_server"
        private const val KEY_LAST_PROVIDER_USERNAME = "last_provider_username"
        private const val LOCAL_LAST_PROVIDER_STREAM_ID = "last_provider_stream_id"
        private const val LOCAL_LAST_PROVIDER_SERVER = "last_provider_server"
        private const val LOCAL_LAST_PROVIDER_USERNAME = "last_provider_username"
        private const val PLAYLIST_CACHE_FILE = "playlist.cache"
        private const val GUIDE_CACHE_FILE = "guide.xmltv"
        private const val PROVIDER_LIBRARY_CACHE_FILE = "provider-library.json"
        private const val LOCAL_PLAYLIST_CACHE_ID = "playlist"
        private const val LOCAL_GUIDE_CACHE_ID = "guide"
        private const val GUIDE_FOCUS_DELAY_MS = 250L
        private const val SCREEN_FOCUS_DELAY_MS = 500L
        private const val MEDIA_WATCH_SAVE_INTERVAL_MS = 15_000L
        private const val EXTERNAL_CAPTION_TICK_MS = 250L
        private const val MAX_LOCAL_BACKUP_BYTES = 1_048_576
        private const val MAX_RENDERED_CHANNELS = 100
        private const val MAX_LIBRARY_CARDS = 100
        private const val MAX_LIBRARY_CATEGORIES = 80
        private const val MAX_METADATA_BATCH_SIZE = 20
        private const val MAX_SUBTITLE_CANDIDATES_TO_SHOW = 12
    }
}
