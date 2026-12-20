package com.sundayroom.app

import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.Context
import android.content.res.Configuration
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
import android.util.Rational
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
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
import com.sundayroom.app.data.ChannelCustomization
import com.sundayroom.app.data.ChannelCustomizationCodec
import com.sundayroom.app.data.ChannelGuideMapping
import com.sundayroom.app.data.ChannelOrdering
import com.sundayroom.app.data.CompanionClient
import com.sundayroom.app.data.CompanionDeviceGrant
import com.sundayroom.app.data.CompanionEndpoint
import com.sundayroom.app.data.CompanionEndpointParser
import com.sundayroom.app.data.CompanionPlaybackState
import com.sundayroom.app.data.FantasyDataSource
import com.sundayroom.app.data.FantasyDataStatus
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
import com.sundayroom.app.data.PlaylistLanguageMode
import com.sundayroom.app.data.PlaylistRules
import com.sundayroom.app.data.PlaylistRulesCodec
import com.sundayroom.app.data.PlaylistSort
import com.sundayroom.app.data.PlaybackBufferProfile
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
import com.sundayroom.app.data.MediaWatchlistCodec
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
import com.sundayroom.app.data.CloudClient
import com.sundayroom.app.data.CloudClientException
import com.sundayroom.app.data.CloudSession
import com.sundayroom.app.data.CloudSessionSyncTransport
import com.sundayroom.app.data.DurableOfflineSyncQueue
import com.sundayroom.app.data.HistoryReset
import com.sundayroom.app.data.HistoryResetScope
import com.sundayroom.app.data.SqliteSyncQueueStorage
import com.sundayroom.app.data.StableContentId
import com.sundayroom.app.data.UserStateSyncCoordinator
import com.sundayroom.app.data.UserStateSyncSnapshot
import com.sundayroom.app.data.UserStateSyncStringPayloadCodec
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
    private enum class Screen { GAME_DAY, GUIDE, MOVIES, SERIES, SETTINGS, EXPANDED, MEDIA_PLAYER }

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
    private var favoriteContentIds = emptySet<StableContentId>()
    private var mediaWatchlistIds = emptySet<StableContentId>()
    private var channelCustomizations = emptyMap<StableContentId, ChannelCustomization>()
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
    private var cloudClient: CloudClient? = null
    private var cloudSession: CloudSession? = null
    private var bufferProfile = PlaybackBufferProfile.BALANCED
    private var fantasyDataSource: FantasyDataSource = FixtureFantasyDataSource()
    private var fantasySourceLabel = "Sample fixtures"
    private var fantasySourceStatus = "Sample fantasy data active"
    private var recapFilter = FantasyRecapFilter.ALL
    private var recapMode = FantasyRecapMode.LIVE
    private var expandedTab = GameDayTab.MATCHUP

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var externalSubtitleView: SubtitleView
    private lateinit var root: LinearLayout
    private lateinit var content: FrameLayout
    private lateinit var nav: View
    private lateinit var gameScreen: View
    private lateinit var guideScreen: View
    private lateinit var moviesScreen: View
    private lateinit var seriesScreen: View
    private lateinit var settingsScreen: View
    private lateinit var expandedScreen: View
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
    private lateinit var mediaPlayerMenuButton: Button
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
    private lateinit var cloudEndpointInput: EditText
    private lateinit var cloudEmailInput: EditText
    private lateinit var cloudPasswordInput: EditText
    private lateinit var cloudLoginButton: Button
    private lateinit var cloudHouseholdButton: Button
    private lateinit var cloudCatalogButton: Button
    private lateinit var cloudSyncButton: Button
    private lateinit var cloudLogoutButton: Button
    private lateinit var cloudStatus: TextView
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
    private lateinit var playlistRulesButton: Button
    private lateinit var excludeAdultCheckBox: CheckBox
    private var selectedChannelGroup = ChannelFilter.ALL_GROUP
    private var excludeAdultChannels = true
    private var playlistRules = PlaylistRules()
    private var playerHostTarget: FrameLayout? = null
    private val externalCaptionTimeline = CaptionCueTimeline()
    private var externalCaptionLanguage: SubtitleLanguage? = null
    private var externalCaptionTickerScheduled = false
    private var pendingImport: ImportType? = null
    private var pendingTextExport: PendingTextExport? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var networkExecutor = Executors.newSingleThreadExecutor()
    private var systemBackCallback: OnBackInvokedCallback? = null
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

    private enum class ImportType { M3U, XMLTV, EXTERNAL_CAPTIONS, LOCAL_WATCH_STATE, LOCAL_METADATA, HOUSEHOLD_BACKUP }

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
        loadProfilePlaylistState()
        subtitleConsent = SubtitleConsent(
            allowOpenSubtitles = readLocalBoolean(LOCAL_ALLOW_OPEN_SUBTITLES, KEY_ALLOW_OPEN_SUBTITLES, false),
            allowAiTranslation = readLocalBoolean(LOCAL_ALLOW_AI_TRANSLATION, KEY_ALLOW_AI_TRANSLATION, false),
            allowRemoteAi = readLocalBoolean(LOCAL_ALLOW_REMOTE_AI, KEY_ALLOW_REMOTE_AI, false)
        )
        val savedWatchState = readProfileWatchState()
        mediaWatchStates = WatchStateCodec.decode(savedWatchState)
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
        buildUi()
        showScreen(Screen.GAME_DAY)
        registerSystemBackCallback()
        restoreXtreamSession()
        restoreSleeperConnection()
        handleAutomationIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAutomationIntent(intent)
    }

    private fun createPlayer() {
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
                            if (bufferingStartedAtMs == 0L) bufferingStartedAtMs = SystemClock.elapsedRealtime()
                            setPlaybackStatus("Connecting to ${playbackTargetName()}…")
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
                    if (tryAutomaticFailover("Feed unavailable")) return
                    setPlaybackStatus("Unavailable · check the URL or try another feed")
                    if (currentMediaId != null && ::mediaPlayerRetryButton.isInitialized) {
                        mediaPlayerRetryButton.visibility = View.VISIBLE
                    } else {
                        retryButton.text = retryActionLabel()
                        retryButton.visibility = View.VISIBLE
                    }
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
        favoriteUrls = readProfilePreference(LOCAL_FAVORITE_URLS_ID, KEY_FAVORITE_URLS)
            .orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .toSet()
        favoriteContentIds = readProfilePreference(LOCAL_FAVORITE_IDS_ID, KEY_FAVORITE_IDS)
            .orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() && !it.contains("://") }
            .mapNotNull { runCatching { StableContentId(it) }.getOrNull() }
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
        val migratedFavoriteUrls = loadedPlaylist
            .filter { stableChannelId(it) in favoriteContentIds }
            .map { it.url }
            .toSet()
        if (migratedFavoriteUrls.isNotEmpty()) {
            favoriteUrls = favoriteUrls + migratedFavoriteUrls
        }
        val legacyFavoriteIds = loadedPlaylist
            .filter { it.url in favoriteUrls }
            .mapNotNull(::stableChannelId)
            .toSet()
        if (legacyFavoriteIds.isNotEmpty()) {
            favoriteContentIds = favoriteContentIds + legacyFavoriteIds
            saveProfilePreference(
                LOCAL_FAVORITE_IDS_ID,
                KEY_FAVORITE_IDS,
                favoriteContentIds.joinToString("\n") { it.value }
            )
        }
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

    private fun profileScopedEntity(base: String): String = "$base:${activeHouseholdProfileId()}"

    private fun profileScopedKey(base: String): String = "$base:${activeHouseholdProfileId()}"

    private fun readProfilePreference(baseEntity: String, baseKey: String): String? {
        readLocalPreference(profileScopedEntity(baseEntity), profileScopedKey(baseKey))?.let { return it }
        val legacy = readLocalPreference(baseEntity, baseKey) ?: return null
        saveLocalPreference(profileScopedEntity(baseEntity), profileScopedKey(baseKey), legacy)
        clearLocalPreference(baseEntity, baseKey)
        return legacy
    }

    private fun readProfileBoolean(baseEntity: String, baseKey: String, default: Boolean): Boolean =
        when (readProfilePreference(baseEntity, baseKey)?.lowercase()) {
            "true" -> true
            "false" -> false
            else -> default
        }

    private fun saveProfilePreference(baseEntity: String, baseKey: String, value: String) {
        saveLocalPreference(profileScopedEntity(baseEntity), profileScopedKey(baseKey), value)
    }

    private fun saveProfileBoolean(baseEntity: String, baseKey: String, value: Boolean) {
        saveProfilePreference(baseEntity, baseKey, value.toString())
    }

    private fun profileWatchStateEntity(): String = "$LOCAL_WATCH_STATE_ID:${activeHouseholdProfileId()}"

    private fun profileWatchStateKey(): String = "$KEY_MEDIA_WATCH_STATE:${activeHouseholdProfileId()}"

    private fun readProfileWatchState(): String {
        runCatching { localWatchStateRepository.get(profileWatchStateEntity()) }
            .getOrNull()
            ?.let { return it }
        preferences.getString(profileWatchStateKey(), null)?.let { return it }

        val legacy = runCatching { localWatchStateRepository.get(LOCAL_WATCH_STATE_ID) }
            .getOrNull()
            ?: preferences.getString(KEY_MEDIA_WATCH_STATE, null)
            ?: return ""
        saveProfileWatchState(legacy)
        runCatching { localWatchStateRepository.delete(LOCAL_WATCH_STATE_ID, System.currentTimeMillis()) }
        preferences.edit().remove(KEY_MEDIA_WATCH_STATE).apply()
        return legacy
    }

    private fun saveProfileWatchState(encoded: String) {
        preferences.edit().putString(profileWatchStateKey(), encoded).apply()
        LocalStateAccess.write(
            canonical = {
                localWatchStateRepository.put(profileWatchStateEntity(), encoded, System.currentTimeMillis())
            },
            fallback = {}
        )
    }

    private fun loadProfilePlaylistState() {
        excludeAdultChannels = readProfileBoolean(LOCAL_EXCLUDE_ADULT, KEY_EXCLUDE_ADULT, true)
        playlistRules = PlaylistRulesCodec.decode(
            readProfilePreference(LOCAL_PLAYLIST_RULES, KEY_PLAYLIST_RULES).orEmpty()
        ).copy(excludeAdult = excludeAdultChannels)
        channelCustomizations = ChannelCustomizationCodec.decode(
            readProfilePreference(LOCAL_CHANNEL_CUSTOMIZATIONS, KEY_CHANNEL_CUSTOMIZATIONS).orEmpty()
        )
        guideMappings = GuideMatchCodec.decode(
            readProfilePreference(LOCAL_GUIDE_MATCHES_ID, KEY_GUIDE_MATCHES).orEmpty()
        )
        mediaWatchlistIds = MediaWatchlistCodec.decode(
            readProfilePreference(LOCAL_MEDIA_WATCHLIST, KEY_MEDIA_WATCHLIST).orEmpty()
        )
    }

    private fun loadProfileFavorites() {
        favoriteUrls = readProfilePreference(LOCAL_FAVORITE_URLS_ID, KEY_FAVORITE_URLS)
            .orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() }
            .toSet()
        favoriteContentIds = readProfilePreference(LOCAL_FAVORITE_IDS_ID, KEY_FAVORITE_IDS)
            .orEmpty()
            .lineSequence()
            .filter { it.isNotBlank() && !it.contains("://") }
            .mapNotNull { runCatching { StableContentId(it) }.getOrNull() }
            .toSet()
    }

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
                        saveProfileWatchState(encoded)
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
                        preferences.edit().putString(watchStateLegacyKey(record.entityId), record.payload).apply()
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
        mediaWatchStates = WatchStateCodec.decode(readProfileWatchState())
        renderWatchNext()
        refreshLibraryScreens()
    }

    private fun legacyPreferenceKey(entityId: String): String = when (entityId) {
        LOCAL_THEME -> KEY_THEME
        else -> entityId
    }

    private fun watchStateLegacyKey(entityId: String): String =
        if (entityId.startsWith("$LOCAL_WATCH_STATE_ID:")) {
            "$KEY_MEDIA_WATCH_STATE:${entityId.substringAfter(':')}"
        } else {
            KEY_MEDIA_WATCH_STATE
        }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            themed { setBackgroundColor(backgroundColor) }
        }
        nav = buildNavigation()
        root.addView(nav, LinearLayout.LayoutParams(-1, dp(76)))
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
        mediaPlayerScreen = buildMediaPlayerScreen()
        listOf(gameScreen, guideScreen, moviesScreen, seriesScreen, settingsScreen, expandedScreen, mediaPlayerScreen).forEach { view ->
            content.addView(view, FrameLayout.LayoutParams(-1, -1))
        }
        playerHost = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isFocusable = false
            isFocusableInTouchMode = false
            isClickable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            addView(playerView, FrameLayout.LayoutParams(-1, -1))
            addView(externalSubtitleView, FrameLayout.LayoutParams(-1, -1))
        }
        content.addView(playerHost, FrameLayout.LayoutParams(1, 1))
    }

    private fun buildNavigation(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(if (isMobileTarget) dp(12) else dp(28), dp(10), if (isMobileTarget) dp(12) else dp(28), dp(10))
            themed { setBackgroundColor(surfaceColor) }
            addView(View(this@MainActivity).apply {
                themed { setBackgroundColor(activeRoom.primary) }
            }, LinearLayout.LayoutParams(dp(6), dp(22)))
            addView(View(this@MainActivity).apply {
                themed { setBackgroundColor(activeRoom.secondary) }
            }, LinearLayout.LayoutParams(dp(6), dp(22)).apply { marginStart = dp(3); marginEnd = dp(9) })
            roomWordmark = label(roomTitle(), 18f, accentColor, true)
            addView(roomWordmark, if (isMobileTarget) LinearLayout.LayoutParams(-2, -1) else LinearLayout.LayoutParams(0, -1, 1f))
            addView(navButton("Game Day") { showScreen(Screen.GAME_DAY) }, navButtonParams())
            addView(navButton("Live Guide") { openGuide() }, navButtonParams())
            addView(navButton("Movies") { showScreen(Screen.MOVIES) }, navButtonParams())
            addView(navButton("Series") { showScreen(Screen.SERIES) }, navButtonParams())
            addView(navButton("Settings") { showScreen(Screen.SETTINGS) }, navButtonParams())
        }
        return if (isMobileTarget) {
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                isFillViewport = true
                themed { setBackgroundColor(surfaceColor) }
                addView(row, ViewGroup.LayoutParams(-2, -1))
            }
        } else {
            row
        }
    }

    private fun buildGameScreen(): View {
        val matchup = fantasyDataSource.currentMatchup()
        val scroll = ScrollView(this).apply { isFillViewport = true }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> schedulePlayerHostLayout() }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(if (isMobileTarget) dp(16) else dp(36), dp(20), if (isMobileTarget) dp(16) else dp(36), dp(30))
        }
        scroll.addView(column)

        val heading = LinearLayout(this).apply {
            orientation = if (isMobileTarget) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (isMobileTarget) Gravity.START else Gravity.CENTER_VERTICAL
        }
        val headingText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headingText.addView(label(matchup.weekLabel, 11f, mutedColor, true))
        headingText.addView(label("Game Day", 34f, textColor, true))
        heading.addView(
            headingText,
            if (isMobileTarget) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, 1f)
        )
        heading.addView(
            button("Open Live Guide", R.id.shield_open_live_guide) { openGuide() },
            if (isMobileTarget) LinearLayout.LayoutParams(-1, dp(52)) else LinearLayout.LayoutParams(-2, dp(52))
        )
        column.addView(heading)
        column.addView(space(16))

        val dashboard = LinearLayout(this).apply {
            orientation = if (isMobileTarget) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            themed { background = rounded(surfaceColor, dp(18)) }
        }
        val cardHeading = LinearLayout(this).apply {
            orientation = if (isMobileTarget) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (isMobileTarget) Gravity.START else Gravity.CENTER_VERTICAL
        }
        val matchupTitle = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        matchupTitle.addView(label("MY MATCHUP", 11f, mutedColor, true))
        matchupTitle.addView(label(matchup.myTeam.name, 25f, myTeamColor, true))
        matchupTitle.addView(label("vs. ${matchup.opponent.name}", 15f, opponentColor, false))
        cardHeading.addView(matchupTitle, LinearLayout.LayoutParams(0, -2, 1f))
        val score = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isMobileTarget) Gravity.START else Gravity.END
        }
        score.addView(label(if (matchup.status == FantasyDataStatus.SAMPLE) "SAMPLE SCORES" else "${matchup.status.label.uppercase()} SCORES", 10f, warmColor, true))
        score.addView(label("${scoreLabel(matchup.myTeam.score)}  /  ${scoreLabel(matchup.opponent.score)}", 21f, textColor, true))
        score.addView(label(matchupMarginLabel(matchup.myTeam.score, matchup.opponent.score), 12f, warmColor, true))
        score.addView(label("${matchup.leagueName} · $fantasySourceLabel", 11f, mutedColor, false))
        cardHeading.addView(score)

        val broadcastColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        broadcastColumn.addView(label("CURRENT BROADCAST", 11f, mutedColor, true))
        broadcastColumn.addView(label("RedZone", 22f, textColor, true))
        broadcastColumn.addView(space(8))

        broadcastFocus = BroadcastFocusFrame(this).apply {
            id = R.id.shield_broadcast_surface
            setPadding(dp(4), dp(4), dp(4), dp(4))
            onSelect = { enterExpanded() }
            contentDescription = "RedZone broadcast. Press Select to expand."
        }
        cardVideoSlot = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(progressOverlay(), FrameLayout.LayoutParams(-1, -1))
        }
        val cardVideoHeight = if (isMobileTarget) dp(220) else dp(360)
        broadcastFocus.addView(cardVideoSlot, FrameLayout.LayoutParams(-1, cardVideoHeight))
        broadcastColumn.addView(broadcastFocus, LinearLayout.LayoutParams(-1, cardVideoHeight + dp(8)))
        broadcastColumn.addView(space(6))
        val selectHint = label("SELECT TO EXPAND  ·  SAME PLAYER / ONE PROVIDER CONNECTION", 10f, mutedColor, true)
        selectHint.gravity = Gravity.CENTER
        broadcastColumn.addView(selectHint, LinearLayout.LayoutParams(-1, dp(32)))
        broadcastColumn.addView(space(4))

        val sourceRow = LinearLayout(this).apply {
            orientation = if (isMobileTarget) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (isMobileTarget) Gravity.START else Gravity.CENTER_VERTICAL
        }
        gameStatus = label("Ready to play", 13f, mutedColor, false)
        sourceRow.addView(gameStatus, LinearLayout.LayoutParams(0, -2, 1f))
        retryButton = button("Retry feed") { retryCurrentOrNextFeed() }.apply { visibility = View.GONE }
        sourceRow.addView(retryButton, if (isMobileTarget) LinearLayout.LayoutParams(-1, dp(50)) else LinearLayout.LayoutParams(-2, dp(50)))
        broadcastColumn.addView(sourceRow)
        broadcastColumn.addView(space(6))

        val actions = LinearLayout(this).apply {
            orientation = if (isMobileTarget) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = if (isMobileTarget) Gravity.START else Gravity.CENTER_VERTICAL
        }
        val actionWidth = if (isMobileTarget) -1 else -2
        actions.addView(button("▶  Play RedZone") { currentChannel?.let(::playChannel) }, LinearLayout.LayoutParams(actionWidth, dp(54)))
        actions.addView(space(if (isMobileTarget) 6 else 10))
        actions.addView(button("Import M3U") { launchImport(ImportType.M3U) }, LinearLayout.LayoutParams(actionWidth, dp(54)))
        actions.addView(space(if (isMobileTarget) 6 else 10))
        actions.addView(button("Settings") { showScreen(Screen.SETTINGS) }, LinearLayout.LayoutParams(actionWidth, dp(54)))
        broadcastColumn.addView(actions)
        dashboard.addView(
            broadcastColumn,
            if (isMobileTarget) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, 0.68f)
        )

        val matchupSidebar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(2), dp(4), dp(2))
        }
        matchupSidebar.addView(label("MATCHUP", 11f, mutedColor, true))
        matchupSidebar.addView(label(matchup.myTeam.name, 25f, myTeamColor, true).apply {
            setSingleLine(true)
        })
        matchupSidebar.addView(label("vs. ${matchup.opponent.name}", 15f, opponentColor, false).apply {
            setSingleLine(true)
        })
        matchupSidebar.addView(space(10))
        matchupSidebar.addView(roster(matchup.myTeam.name, myTeamColor, scoreLabel(matchup.myTeam.score), matchup.myTeam.players.map(::fantasyPlayerLabel)))
        matchupSidebar.addView(space(8))
        matchupSidebar.addView(roster(matchup.opponent.name, opponentColor, scoreLabel(matchup.opponent.score), matchup.opponent.players.map(::fantasyPlayerLabel)))
        matchupSidebar.addView(space(10))
        matchupSidebar.addView(label("${matchup.status.label} · $fantasySourceStatus", 12f, warmColor, true))
        matchupSidebar.addView(space(6))
        matchupSidebar.addView(button("What do I need?") { showWhatDoINeed() }, LinearLayout.LayoutParams(-1, dp(50)))
        matchupSidebar.addView(space(6))
        matchupSidebar.addView(button("Recap relevant plays") { showFantasyRecap() }, LinearLayout.LayoutParams(-1, dp(50)))
        dashboard.addView(
            matchupSidebar,
            if (isMobileTarget) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, 0.32f)
        )

        column.addView(dashboard)
        column.addView(space(20))

        val watchNextPanel = panel()
        watchNextPanel.addView(label("WATCH NEXT", 11f, mutedColor, true))
        watchNextPanel.addView(label("Fantasy games and local media without leaving Game Day", 20f, textColor, true))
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
        filterRow.orientation = if (isMobileTarget) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        filterRow.addView(
            channelSearchInput,
            if (isMobileTarget) LinearLayout.LayoutParams(-1, dp(56)) else LinearLayout.LayoutParams(0, dp(56), 1f)
        )
        filterRow.addView(space(8))
        channelGroupButton = button(selectedChannelGroup) { showGroupPicker() }.apply {
            contentDescription = "Filter channels by group"
            setTextSize(12f)
        }
        filterRow.addView(channelGroupButton, if (isMobileTarget) LinearLayout.LayoutParams(-1, dp(56)) else LinearLayout.LayoutParams(dp(180), dp(56)))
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
            setPadding(dp(36), dp(26), dp(36), dp(42))
        }
        scroll.addView(column)
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val headingText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headingText.addView(label("SUNDAY  ·  SAMPLE XMLTV", 11f, mutedColor, true))
        headingText.addView(label("Live Guide", 34f, textColor, true))
        heading.addView(headingText, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button("Import XMLTV") { launchImport(ImportType.XMLTV) }, LinearLayout.LayoutParams(-2, dp(52)))
        column.addView(heading)
        column.addView(space(14))

        val preview = panel()
        preview.addView(label("PLAYING NOW", 10f, mutedColor, true))
        guideStatus = label("Browsing the guide will not retune the current channel.", 14f, textColor, false)
        preview.addView(guideStatus)
        guideVideoSlot = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        preview.addView(guideVideoSlot, LinearLayout.LayoutParams(-1, dp(190)))
        column.addView(preview)
        column.addView(space(16))

        val guidePanel = panel()
        guidePanel.addView(label("CHANNEL-BY-TIME", 11f, mutedColor, true))
        guidePanel.addView(label("Move focus to browse. Press Select to tune.", 19f, textColor, true))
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

        val cloudPanel = panel()
        cloudPanel.addView(label("OPTIONAL SUNDAYROOM CLOUD", 11f, mutedColor, true))
        cloudPanel.addView(label("Sync metadata without touching playback", 22f, textColor, true))
        cloudPanel.addView(label("Cloud is optional and runtime-only on this Shield. The account endpoint, password, bearer token, and provider playback URLs are never saved here.", 14f, mutedColor, false))
        cloudEndpointInput = inputField("https://cloud.example.test:3010")
        cloudEmailInput = inputField("Account email")
        cloudPasswordInput = inputField("Account password", secret = true)
        cloudPanel.addView(cloudEndpointInput, LinearLayout.LayoutParams(-1, dp(56)))
        cloudPanel.addView(space(8))
        cloudPanel.addView(cloudEmailInput, LinearLayout.LayoutParams(-1, dp(56)))
        cloudPanel.addView(space(8))
        cloudPanel.addView(cloudPasswordInput, LinearLayout.LayoutParams(-1, dp(56)))
        cloudPanel.addView(space(10))
        cloudLoginButton = button("Sign in to SundayRoom Cloud") { signInToCloud() }
        cloudPanel.addView(cloudLoginButton, LinearLayout.LayoutParams(-1, dp(54)))
        cloudPanel.addView(space(6))
        cloudHouseholdButton = button("Refresh household devices") { refreshCloudHousehold() }.apply { isEnabled = false }
        cloudPanel.addView(cloudHouseholdButton, LinearLayout.LayoutParams(-1, dp(54)))
        cloudPanel.addView(space(6))
        cloudCatalogButton = button("Check cloud metadata") { checkCloudMetadata() }.apply { isEnabled = false }
        cloudPanel.addView(cloudCatalogButton, LinearLayout.LayoutParams(-1, dp(54)))
        cloudPanel.addView(space(6))
        cloudSyncButton = button("Sync this profile") { syncCloudProfile() }.apply { isEnabled = false }
        cloudPanel.addView(cloudSyncButton, LinearLayout.LayoutParams(-1, dp(54)))
        cloudPanel.addView(space(6))
        cloudLogoutButton = button("Sign out and clear session") { signOutOfCloud() }.apply { isEnabled = false }
        cloudPanel.addView(cloudLogoutButton, LinearLayout.LayoutParams(-1, dp(54)))
        cloudStatus = label("Not connected · local playback remains available", 13f, mutedColor, false)
        cloudPanel.addView(cloudStatus)
        column.addView(cloudPanel)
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
        inputPanel.addView(button("Reset this profile's local watch history") { confirmResetLocalWatchHistory() }, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(button("Export safe local metadata backup") { exportLocalMetadata() }, LinearLayout.LayoutParams(-1, dp(54)))
        inputPanel.addView(button("Import safe local metadata backup") { launchImport(ImportType.LOCAL_METADATA) }, LinearLayout.LayoutParams(-1, dp(54)))
        playlistRulesButton = button(playlistRulesLabel()) { showPlaylistRulesPicker() }
        inputPanel.addView(playlistRulesButton, LinearLayout.LayoutParams(-1, dp(54)))
        excludeAdultCheckBox = CheckBox(this).apply {
            text = "Exclude adult categories from search and guide"
            setTextColor(textColor())
            setTextSize(14f)
            isChecked = excludeAdultChannels
            setOnCheckedChangeListener { _, checked ->
                excludeAdultChannels = checked
                playlistRules = playlistRules.copy(excludeAdult = checked)
                saveProfileBoolean(LOCAL_EXCLUDE_ADULT, KEY_EXCLUDE_ADULT, checked)
                savePlaylistRules()
                renderChannelList()
                renderGuideRows()
                toast(if (checked) "Adult categories hidden" else "Adult categories visible")
            }
        }
        inputPanel.addView(excludeAdultCheckBox, LinearLayout.LayoutParams(-1, dp(52)))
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
        fantasyPanel.addView(label("Yahoo Fantasy requires an approved OAuth app; no Yahoo credentials are stored by this milestone.", 13f, mutedColor, false))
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

    private fun signInToCloud() {
        val endpointText = cloudEndpointInput.text.toString().trim()
        val email = cloudEmailInput.text.toString().trim()
        val password = cloudPasswordInput.text.toString().toCharArray()
        if (endpointText.isBlank() || email.isBlank() || password.isEmpty()) {
            password.fill('\u0000')
            cloudStatus.text = "Enter a cloud endpoint, email, and password."
            return
        }
        val client = runCatching { CloudClient(URL(endpointText)) }.getOrElse {
            password.fill('\u0000')
            cloudStatus.text = "Cloud endpoint must be a credential-free HTTP or HTTPS URL."
            return
        }
        cloudLoginButton.isEnabled = false
        cloudStatus.text = "Signing in… local playback remains available."
        executeNetwork {
            try {
                val accountSession = client.login(email, password)
                val localDeviceId = currentHouseholdDeviceId()
                val localDeviceActive = householdDirectory.canSync(localDeviceId)
                val deviceLabel = Build.MODEL.trim().ifBlank { "Sunday Room Shield" }.take(120)
                val pairedSession = if (localDeviceActive) {
                    runCatching {
                        client.pairDevice(accountSession, localDeviceId, deviceLabel)
                    }.getOrNull()
                } else {
                    null
                }
                pairedSession?.let { accountSession.clear() }
                val session = pairedSession ?: accountSession
                mainHandler.post {
                    if (activityDestroyed) {
                        session.clear()
                        return@post
                    }
                    cloudClient = client
                    cloudSession = session
                    cloudPasswordInput.setText("")
                    cloudLoginButton.isEnabled = true
                    cloudHouseholdButton.isEnabled = true
                    cloudCatalogButton.isEnabled = true
                    cloudSyncButton.isEnabled = true
                    cloudLogoutButton.isEnabled = true
                    cloudStatus.text = when {
                        session.deviceId != null ->
                            "Signed in · Shield paired · household ${session.householdId} · playback remains local."
                        !localDeviceActive ->
                            "Signed in · local device is revoked; cloud sync is disabled."
                        else ->
                            "Signed in · device pairing unavailable; playback remains local."
                    }
                }
            } catch (error: CloudClientException) {
                mainHandler.post {
                    if (activityDestroyed) return@post
                    cloudLoginButton.isEnabled = true
                    cloudStatus.text = if (error.code == null) {
                        "Cloud sign-in unavailable; local playback remains available."
                    } else {
                        "Cloud sign-in failed · ${error.code}."
                    }
                }
            } finally {
                password.fill('\u0000')
            }
        }
    }

    private fun checkCloudMetadata() {
        val client = cloudClient
        val session = cloudSession
        if (client == null || session == null) {
            cloudStatus.text = "Sign in to Cloud first."
            return
        }
        cloudCatalogButton.isEnabled = false
        cloudStatus.text = "Checking cloud metadata… playback remains local."
        executeNetwork {
            try {
                val catalog = client.catalog(session)
                mainHandler.post {
                    if (activityDestroyed) return@post
                    cloudCatalogButton.isEnabled = true
                    cloudStatus.text = "Cloud metadata v${catalog.revision} · ${catalog.channels.size} channels · playback remained local."
                }
            } catch (error: CloudClientException) {
                mainHandler.post {
                    if (activityDestroyed) return@post
                    cloudCatalogButton.isEnabled = true
                    cloudStatus.text = if (error.code == null) {
                        "Cloud metadata unavailable · local playback remains available."
                    } else {
                        "Cloud metadata unavailable · ${error.code}."
                    }
                }
            }
        }
    }

    private fun refreshCloudHousehold() {
        val client = cloudClient
        val session = cloudSession
        if (client == null || session == null) {
            cloudStatus.text = "Sign in to Cloud first."
            return
        }
        cloudHouseholdButton.isEnabled = false
        cloudStatus.text = "Refreshing household devices… playback remains local."
        executeNetwork {
            try {
                val household = client.household(session)
                val deviceId = currentHouseholdDeviceId()
                val cloudDevice = household.devices.firstOrNull { it.deviceId == deviceId }
                val cloudRevoked = cloudDevice?.revoked == true ||
                    (session.deviceId != null && cloudDevice == null)
                mainHandler.post {
                    if (activityDestroyed) return@post
                    if (cloudRevoked && householdDirectory.canSync(deviceId)) {
                        runCatching {
                            householdDirectory.revokeDevice(deviceId)
                            persistHouseholdDirectory()
                            renderHouseholdPanel()
                        }
                    }
                    cloudHouseholdButton.isEnabled = true
                    cloudSyncButton.isEnabled = !cloudRevoked && householdDirectory.canSync(deviceId)
                    cloudStatus.text = if (cloudRevoked) {
                        "Cloud device revoked · sync disabled; playback remains local."
                    } else {
                        "Household refreshed · ${household.profiles.size} profiles · ${household.devices.size} devices · playback remained local."
                    }
                }
            } catch (error: CloudClientException) {
                mainHandler.post {
                    if (activityDestroyed) return@post
                    cloudHouseholdButton.isEnabled = true
                    cloudStatus.text = if (error.code == null) {
                        "Household unavailable · local playback remains available."
                    } else {
                        "Household unavailable · ${error.code}."
                    }
                }
            }
        }
    }

    private fun signOutOfCloud() {
        val client = cloudClient
        val session = cloudSession
        cloudClient = null
        cloudSession = null
        cloudPasswordInput.setText("")
        cloudHouseholdButton.isEnabled = false
        cloudCatalogButton.isEnabled = false
        cloudSyncButton.isEnabled = false
        cloudLogoutButton.isEnabled = false
        cloudLoginButton.isEnabled = true
        cloudStatus.text = "Signed out · cloud credentials and token cleared; playback remains local."
        if (client != null && session != null) {
            executeNetwork { runCatching { client.logout(session) } }
        }
    }

    private fun syncCloudProfile() {
        val client = cloudClient
        val session = cloudSession
        if (client == null || session == null) {
            cloudStatus.text = "Sign in to Cloud first."
            return
        }
        val profileId = activeHouseholdProfileId()
        val deviceId = currentHouseholdDeviceId()
        if (!householdDirectory.canSync(deviceId)) {
            cloudStatus.text = "Cloud sync disabled · this local device is revoked."
            return
        }
        val localSnapshot = currentUserStateSyncSnapshot()
        cloudSyncButton.isEnabled = false
        cloudStatus.text = "Syncing profile metadata… playback remains local."
        executeNetwork {
            try {
                val queue = DurableOfflineSyncQueue(
                    profileId = profileId,
                    deviceId = deviceId,
                    storage = SqliteSyncQueueStorage(localStateDatabase, UserStateSyncStringPayloadCodec)
                )
                val transport = CloudSessionSyncTransport(
                    endpoint = client.syncEndpoint(session, UserStateSyncStringPayloadCodec),
                    session = session
                )
                val result = UserStateSyncCoordinator(
                    profileId = profileId,
                    deviceId = deviceId,
                    queue = queue,
                    transport = transport,
                    mergeLocalSnapshot = { previous, local ->
                        previous.copy(
                            favorites = local.favorites,
                            watchlist = local.watchlist,
                            watchStates = local.watchStates,
                            channelCustomizations = local.channelCustomizations,
                            playlistRules = local.playlistRules
                        )
                    }
                ).synchronize(localSnapshot)
                mainHandler.post {
                    if (activityDestroyed) return@post
                    applyUserStateSyncSnapshot(result.snapshot)
                    cloudSyncButton.isEnabled = true
                    cloudStatus.text = if (result.cycle.skippedBecauseRevoked) {
                        "Cloud sync skipped · this profile is revoked; playback remains local."
                    } else {
                        "Cloud sync complete · ${result.cycle.uploadedChanges} uploaded · ${result.cycle.pulledChanges} received · playback remained local."
                    }
                }
            } catch (_: Exception) {
                mainHandler.post {
                    if (activityDestroyed) return@post
                    cloudSyncButton.isEnabled = true
                    cloudStatus.text = "Cloud sync unavailable · local changes remain queued; playback remains local."
                }
            }
        }
    }

    private fun currentUserStateSyncSnapshot(): UserStateSyncSnapshot {
        val watchStates = mediaWatchStates.mapNotNull { (contentId, state) ->
            if (contentId.isBlank() || contentId.contains("://")) return@mapNotNull null
            runCatching { StableContentId(contentId) to state }.getOrNull()
        }.toMap()
        val stableFavorites = favoriteContentIds + playlistChannels
            .filter { it.url in favoriteUrls }
            .mapNotNull(::stableChannelId)
        return UserStateSyncSnapshot(
            favorites = stableFavorites,
            watchlist = mediaWatchlistIds,
            watchStates = watchStates,
            channelCustomizations = channelCustomizations,
            playlistRules = playlistRules
        )
    }

    private fun applyUserStateSyncSnapshot(snapshot: UserStateSyncSnapshot) {
        favoriteContentIds = snapshot.favorites
        favoriteUrls = playlistChannels
            .filter { stableChannelId(it) in favoriteContentIds }
            .map { it.url }
            .toSet()
        saveProfilePreference(LOCAL_FAVORITE_IDS_ID, KEY_FAVORITE_IDS, favoriteContentIds.joinToString("\n") { it.value })
        saveProfilePreference(LOCAL_FAVORITE_URLS_ID, KEY_FAVORITE_URLS, favoriteUrls.joinToString("\n"))
        mediaWatchlistIds = snapshot.watchlist
        saveProfilePreference(LOCAL_MEDIA_WATCHLIST, KEY_MEDIA_WATCHLIST, MediaWatchlistCodec.encode(mediaWatchlistIds))
        mediaWatchStates = snapshot.watchStates.mapKeys { it.key.value }
        channelCustomizations = snapshot.channelCustomizations
        saveChannelCustomizations()
        playlistRules = snapshot.playlistRules
        excludeAdultChannels = playlistRules.excludeAdult
        savePlaylistRules()
        val encoded = WatchStateCodec.encode(mediaWatchStates)
        saveProfileWatchState(encoded)
        renderWatchNext()
        refreshLibraryScreens()
        renderChannelList()
        renderGuideRows()
    }

    private fun stableChannelId(channel: PlaylistChannel): StableContentId? {
        val sourceId = channel.providerStreamId ?: channel.id
        return runCatching {
            StableContentIds.channel(channel.providerKind.name, sourceId)
        }.getOrNull()
    }

    private fun stableMediaId(card: MediaCard): StableContentId? = card.id
        .trim()
        .takeIf { it.isNotBlank() && !it.contains("://") }
        ?.let(::StableContentId)

    private fun toggleMediaWatchlist(card: MediaCard) {
        val contentId = stableMediaId(card) ?: run {
            toast("This title has no safe stable ID for My List")
            return
        }
        val isRemoving = contentId in mediaWatchlistIds
        mediaWatchlistIds = if (isRemoving) {
            mediaWatchlistIds - contentId
        } else {
            mediaWatchlistIds + contentId
        }
        saveProfilePreference(
            LOCAL_MEDIA_WATCHLIST,
            KEY_MEDIA_WATCHLIST,
            MediaWatchlistCodec.encode(mediaWatchlistIds)
        )
        renderWatchNext()
        refreshLibraryScreens()
        toast(if (isRemoving) "Removed ${card.title} from My List" else "Added ${card.title} to My List")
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
        val conflicts = RecordingPlanner.conflicts(requests)
        val selected = RecordingPlanner.choose(requests, maxTuners = 1)
        val titlesById = requests.associateBy { it.id }
        val selectedText = selected.take(8).joinToString("\n") { "• ${it.title} · ${it.sourceGroup}" }
        val conflictText = conflicts.take(5).joinToString("\n") { conflict ->
            val first = titlesById[conflict.requestId]?.title ?: conflict.requestId
            val second = titlesById[conflict.conflictingRequestId]?.title ?: conflict.conflictingRequestId
            "• $first ↔ $second"
        }
        val details = buildString {
            append("${requests.size} guide windows in the next 24 hours.\n")
            append("One-tuner preview selects ${selected.size} window(s) and finds ${conflicts.size} conflict(s).\n\n")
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
        val eyebrow = if (kind == MediaKind.MOVIE) "SUNDAY ROOM  /  MOVIE SHELF" else "SUNDAY ROOM  /  SERIES SHELF"
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(36), dp(26), dp(36), dp(42))
        }
        scroll.addView(column)

        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val headingText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headingText.addView(label(eyebrow, 11f, mutedColor, true))
        headingText.addView(label(title, 34f, textColor, true))
        heading.addView(headingText, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(button("Game Day") { showScreen(Screen.GAME_DAY) }, LinearLayout.LayoutParams(-2, dp(52)))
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
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val queryInput = EditText(this).apply {
            hint = if (kind == MediaKind.MOVIE) "Search movies" else "Search series"
            setSingleLine(true)
            setText(query)
            setTextColor(textColor())
            setHintTextColor(mutedColor())
            textSize = 16f
            isFocusable = true
            isFocusableInTouchMode = true
        }
        searchRow.addView(queryInput, LinearLayout.LayoutParams(0, dp(54), 1f))
        searchRow.addView(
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
        searchRow.addView(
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
        browsePanel.addView(searchRow)
        browsePanel.addView(space(8))
        browsePanel.addView(
            button(category) { showLibraryCategoryPicker(kind, categories) },
            LinearLayout.LayoutParams(-1, dp(54))
        )
        if (cards.isNotEmpty()) {
            when (kind) {
                MediaKind.SERIES -> {
                    browsePanel.addView(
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
                    browsePanel.addView(
                        label(
                            "Opt-in refresh · up to $MAX_METADATA_BATCH_SIZE visible titles · cached locally",
                            13f,
                            mutedColor,
                            false
                        )
                    )
                }
                MediaKind.MOVIE -> {
                    browsePanel.addView(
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
                    browsePanel.addView(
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

        if (xtreamSessionActive) {
            val providerPanel = panel()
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
            column.addView(providerPanel)
            column.addView(space(14))
        }

        if (cards.isEmpty()) {
            column.addView(label("No titles match this search and category.", 16f, mutedColor, false))
            column.addView(space(12))
        }

        cards.forEach { card ->
            val cardPanel = panel()
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            copy.addView(label(if (card.kind == MediaKind.MOVIE) "MOVIE" else "SERIES", 10f, warmColor, true))
            copy.addView(label(card.title, 24f, accentColor, true))
            copy.addView(label(card.subtitle, 14f, textColor, false))
            copy.addView(label("${card.runtimeLabel}${card.seasonLabel?.let { "  ·  $it" }.orEmpty()}", 13f, mutedColor, false))
            val watchState = mediaWatchStates[card.id]
            val localStateLabel = when {
                watchState?.watched == true -> "Watched on this Shield"
                watchState != null && watchState.positionMs > 0L -> "Local progress at ${formatWatchPosition(watchState.positionMs)}"
                card.progressLabel != null -> card.progressLabel
                else -> "Not started"
            }
            copy.addView(label(localStateLabel, 13f, warmColor, true))
            row.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
            val detailsButton = button("Open details") { showMediaDetails(card) }
            detailsButton.tag = card.id
            row.addView(detailsButton, LinearLayout.LayoutParams(-2, dp(54)))
            cardPanel.addView(row)
            column.addView(cardPanel)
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
        return scroll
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
        val mediaId = stableMediaId(card)
        val isInWatchlist = mediaId?.let { it in mediaWatchlistIds } == true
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
            append(if (isInWatchlist) "\nOn My List" else "\nNot on My List")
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
                addView(
                    button(if (isInWatchlist) "Remove from My List" else "Add to My List") {
                        toggleMediaWatchlist(card)
                        mediaDetailsDialog?.dismiss()
                    },
                    LinearLayout.LayoutParams(-1, dp(54))
                )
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
        saveProfileWatchState(WatchStateCodec.encode(mediaWatchStates))
        renderWatchNext()
        refreshLibraryScreens()
        toast(if (state?.watched == true) "Marked ${card.title} watched" else "Local watch state updated")
    }

    private fun confirmResetLocalWatchHistory() {
        val profile = householdDirectory.snapshot().profiles.firstOrNull { it.profileId == activeHouseholdProfileId() }
        val profileName = profile?.displayName ?: "this profile"
        AlertDialog.Builder(this)
            .setTitle("Reset $profileName watch history?")
            .setMessage("This clears local movie and series progress and watched marks for $profileName only. It does not affect other profiles, favorites, backups, or the current live player.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Reset history") { _, _ -> resetLocalWatchHistory() }
            .show()
    }

    private fun resetLocalWatchHistory() {
        val resetAtMs = System.currentTimeMillis().coerceAtLeast(0L)
        mediaWatchStates = emptyMap()
        saveProfileWatchState(WatchStateCodec.encode(mediaWatchStates))
        val resetQueued = runCatching {
            DurableOfflineSyncQueue(
                profileId = activeHouseholdProfileId(),
                deviceId = currentHouseholdDeviceId(),
                storage = SqliteSyncQueueStorage(localStateDatabase, UserStateSyncStringPayloadCodec)
            ).enqueueReset(
                HistoryReset(
                    profileId = activeHouseholdProfileId(),
                    scope = HistoryResetScope.ALL_PROFILE_HISTORY,
                    resetAtMs = resetAtMs,
                    issuedAtMs = resetAtMs,
                    deviceId = currentHouseholdDeviceId()
                )
            )
        }.getOrDefault(false)
        renderWatchNext()
        refreshLibraryScreens()
        toast(
            if (resetQueued) {
                "Local watch history reset · sync reset queued for this profile"
            } else {
                "Local watch history reset for this profile · sync marker unavailable"
            }
        )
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
        saveProfileWatchState(WatchStateCodec.encode(mediaWatchStates))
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
        mediaPlayerMenuButton = button("Playback menu") { showPlaybackOptions() }
        heading.addView(mediaPlayerMenuButton, LinearLayout.LayoutParams(-2, dp(52)))
        heading.addView(space(10))
        heading.addView(button("Back to library") { showScreen(mediaPlayerReturnScreen) }, LinearLayout.LayoutParams(-2, dp(52)))
        frame.addView(heading)
        frame.addView(space(14))
        mediaPlayerSlot = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        frame.addView(mediaPlayerSlot, LinearLayout.LayoutParams(-1, 0, 1f))
        frame.addView(space(10))
        mediaPlayerRetryButton = button("Retry playback") {
            if (player.currentMediaItem != null) {
                lastPlaybackError = null
                mediaPlayerRetryButton.visibility = View.GONE
                playbackTimeline.recordPrepare()
                player.prepare()
                player.playWhenReady = true
            }
        }.apply { visibility = View.GONE }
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
            orientation = if (isMobileTarget) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            themed { setBackgroundColor(backgroundColor) }
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(if (isMobileTarget) dp(16) else dp(30), dp(20), if (isMobileTarget) dp(16) else dp(16), dp(20))
        }
        left.addView(label("GAME DAY  /  REDZONE", 12f, accentColor, true))
        left.addView(label("Broadcast expanded", 27f, textColor, true))
        expandedVideoSlot = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        left.addView(expandedVideoSlot, LinearLayout.LayoutParams(-1, 0, 1f))
        left.addView(space(10))
        left.addView(label("BACK returns to the Saquon Dis card · playback stays on the same player", 12f, mutedColor, false))
        frame.addView(
            left,
            if (isMobileTarget) LinearLayout.LayoutParams(-1, 0, 0.58f) else LinearLayout.LayoutParams(0, -1, 0.68f)
        )

        val sidebarScroll = ScrollView(this)
        val sidebar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), if (isMobileTarget) dp(16) else dp(30), dp(18))
        }
        sidebar.addView(label("MATCHUP SIDEBAR", 11f, mutedColor, true))
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        listOf(
            GameDayTab.MATCHUP to "Matchup",
            GameDayTab.GUIDE to "Guide",
            GameDayTab.PARTY to "Party"
        ).forEach { (tab, title) ->
            tabs.addView(
                button(title) {
                    expandedTab = tab
                    renderExpandedSidebarTab()
                },
                LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(6) }
            )
        }
        sidebar.addView(tabs)
        sidebar.addView(space(10))
        expandedSidebarContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sidebar.addView(expandedSidebarContent)
        renderExpandedSidebarTab()
        sidebarScroll.addView(sidebar)
        frame.addView(
            sidebarScroll,
            if (isMobileTarget) LinearLayout.LayoutParams(-1, 0, 0.42f) else LinearLayout.LayoutParams(0, -1, 0.32f)
        )
        return frame
    }

    private fun renderExpandedSidebarTab() {
        if (!::expandedSidebarContent.isInitialized) return
        val matchup = fantasyDataSource.currentMatchup()
        expandedSidebarContent.removeAllViews()
        expandedFocusView = null
        when (expandedTab) {
            GameDayTab.MATCHUP -> {
                expandedSidebarContent.addView(label(matchup.myTeam.name, 27f, myTeamColor, true))
                expandedSidebarContent.addView(label(scoreLabel(matchup.myTeam.score), 24f, textColor, true))
                expandedSidebarContent.addView(label(matchupMarginLabel(matchup.myTeam.score, matchup.opponent.score), 13f, warmColor, true))
                expandedSidebarContent.addView(label("Your active players", 13f, mutedColor, false))
                expandedSidebarContent.addView(roster(matchup.myTeam.name, myTeamColor, scoreLabel(matchup.myTeam.score), matchup.myTeam.players.map(::fantasyPlayerLabel)))
                expandedSidebarContent.addView(space(18))
                expandedSidebarContent.addView(roster(matchup.opponent.name, opponentColor, scoreLabel(matchup.opponent.score), matchup.opponent.players.map(::fantasyPlayerLabel)))
                expandedSidebarContent.addView(space(18))
                expandedSidebarContent.addView(label("${matchup.status.label} · $fantasySourceStatus", 13f, mutedColor, false))
                expandedSidebarContent.addView(space(14))
                expandedGuideButton = button("Open Live Guide", R.id.shield_open_live_guide) { openGuide() }
                expandedFocusView = expandedGuideButton
                expandedSidebarContent.addView(expandedGuideButton, LinearLayout.LayoutParams(-1, dp(54)))
                expandedSidebarContent.addView(space(8))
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
        if (screen == Screen.MEDIA_PLAYER && next != Screen.MEDIA_PLAYER) {
            mainHandler.removeCallbacks(mediaWatchTicker)
            saveCurrentMediaWatchState()
        }
        screen = next
        gameScreen.visibility = if (next == Screen.GAME_DAY) View.VISIBLE else View.GONE
        guideScreen.visibility = if (next == Screen.GUIDE) View.VISIBLE else View.GONE
        moviesScreen.visibility = if (next == Screen.MOVIES) View.VISIBLE else View.GONE
        seriesScreen.visibility = if (next == Screen.SERIES) View.VISIBLE else View.GONE
        settingsScreen.visibility = if (next == Screen.SETTINGS) View.VISIBLE else View.GONE
        expandedScreen.visibility = if (next == Screen.EXPANDED) View.VISIBLE else View.GONE
        mediaPlayerScreen.visibility = if (next == Screen.MEDIA_PLAYER) View.VISIBLE else View.GONE
        nav.visibility = if (next == Screen.EXPANDED || next == Screen.MEDIA_PLAYER) View.GONE else View.VISIBLE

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
                attachPlayer(expandedVideoSlot, expanded = true)
                scheduleExpandedFocus()
            }
            Screen.MEDIA_PLAYER -> {
                attachPlayer(mediaPlayerSlot, expanded = true)
                mediaPlayerScreen.post {
                    if (::mediaPlayerMenuButton.isInitialized) mediaPlayerMenuButton.requestFocus()
                }
            }
        }
    }

    private fun scheduleExpandedFocus() {
        val target = expandedFocusView ?: return
        listOf(0L, 250L, 750L, 1500L, 3000L, 5000L).forEach { delayMs ->
            mainHandler.postDelayed({
                if (screen == Screen.EXPANDED && target.isShown && !target.hasFocus()) {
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
        content.addView(button("Refresh recap") { refreshFantasyRecap { redraw() } }, LinearLayout.LayoutParams(-1, dp(54)))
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

    private fun handleBackNavigation() {
        when (screen) {
            Screen.EXPANDED -> showScreen(Screen.GAME_DAY)
            Screen.GUIDE -> showScreen(guideReturnScreen)
            Screen.MOVIES, Screen.SERIES, Screen.SETTINGS -> showScreen(Screen.GAME_DAY)
            Screen.MEDIA_PLAYER -> showScreen(mediaPlayerReturnScreen)
            Screen.GAME_DAY -> super.onBackPressed()
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() = handleBackNavigation()

    private fun registerSystemBackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val callback = OnBackInvokedCallback { handleBackNavigation() }
        systemBackCallback = callback
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            callback
        )
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isMobileTarget || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (screen != Screen.MEDIA_PLAYER || !player.playWhenReady || player.playbackState == Player.STATE_IDLE) return
        runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
            )
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (::nav.isInitialized) nav.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (screen == Screen.MEDIA_PLAYER && event.action == KeyEvent.ACTION_UP) {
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
        val channelUsesXtream = isXtreamChannel(channel)
        if (!automaticFailover && !confirmedConnectionInterrupt) {
            if (currentPlaybackChannel?.url == channel.url) {
                renderChannelList(focusUrl = channel.url.takeIf { restoreFocus })
                return
            }
            if (channelUsesXtream) {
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
        currentPlaybackUsesXtream = channelUsesXtream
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
        if (channelUsesXtream) {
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
        retryButton.visibility = View.GONE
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
        mainHandler.postDelayed(bufferingWatchdog, BUFFERING_WATCHDOG_MS)
    }

    private fun cancelBufferingWatchdog() {
        mainHandler.removeCallbacks(bufferingWatchdog)
    }

    private fun handleBufferingStall() {
        if (player.playbackState != Player.STATE_BUFFERING) return
        bufferingStallChecks += 1
        playbackTimeline.recordStall()
        if (tryAutomaticFailover("Feed stalled")) return
        setPlaybackStatus("Still buffering · provider feed may be overloaded")
        retryButton.text = retryActionLabel()
        retryButton.visibility = View.VISIBLE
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
            automaticFailoverUrls.clear()
            bufferingStallChecks = 0
            playChannel(current)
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
        val providerId = if (channel.providerKind == ProviderSourceKind.XTREAM) "xtream" else "m3u"
        return runCatching {
            SourceFailoverCandidate(
                sourceId = sourceId,
                providerId = providerId,
                contentId = StableContentIds.channel(providerId, sourceId),
                kind = channel.providerKind
            )
        }.getOrNull()
    }

    private fun isXtreamChannel(channel: PlaylistChannel): Boolean =
        xtreamSessionActive && activeXtreamCredentials != null && channel.providerKind == ProviderSourceKind.XTREAM

    private fun showPlaybackOptions() {
        val options = arrayOf(
            "Audio: ${selectedTrackLabel(C.TRACK_TYPE_AUDIO, "Auto")}",
            "Captions: ${selectedTrackLabel(C.TRACK_TYPE_TEXT, "Off")}",
            "Video size: ${resizeModeLabel(playerView.resizeMode)}",
            "Stream info",
            "Search OpenSubtitles",
            "Load SRT/VTT file",
            "Translate loaded captions",
            "Clear loaded subtitles"
        )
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
        if (!isDebuggable || intent?.action != ACTION_SAVE_PLAYBACK_DIAGNOSTICS) return
        mainHandler.post { savePlaybackDiagnosticsForAdb() }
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
        if (::mediaPlayerStatus.isInitialized && currentMediaTitle != null) mediaPlayerStatus.text = status
        if (::guideStatus.isInitialized && currentChannel != null && status.contains("playing", ignoreCase = true)) {
            guideStatus.text = "${currentChannel?.name} · playing. Browse guide cells without retuning."
        }
    }

    private fun playbackTargetName(): String = currentMediaTitle ?: currentChannel?.name ?: "Feed"

    private fun renderChannelList(focusUrl: String? = null) {
        if (!::channelList.isInitialized) return
        channelList.removeAllViews()
        if (playlistChannels.isEmpty()) {
            channelList.addView(label("No playlist channels yet. Import an M3U source in Settings.", 14f, mutedColor, false))
            return
        }
        val customizedPlaylist = customizedChannels(playlistChannels)
        val availableGroups = ChannelFilter.groups(
            ChannelFilter.filterByRules(customizedPlaylist, "", ChannelFilter.ALL_GROUP, playlistRules)
        )
        if (selectedChannelGroup !in availableGroups) {
            selectedChannelGroup = ChannelFilter.ALL_GROUP
            if (::channelGroupButton.isInitialized) channelGroupButton.text = selectedChannelGroup
        }
        val filteredChannels = ChannelFilter.filterByRules(
            customizedPlaylist,
            if (::channelSearchInput.isInitialized) channelSearchInput.text?.toString().orEmpty() else "",
            selectedChannelGroup,
            playlistRules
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
            row.addView(button("Edit") { showChannelCustomizationDialog(channel) }, LinearLayout.LayoutParams(dp(84), dp(54)))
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
        val customizedPlaylist = customizedChannels(playlistChannels)
        val groups = ChannelFilter.groups(
            ChannelFilter.filterByRules(customizedPlaylist, "", ChannelFilter.ALL_GROUP, playlistRules)
        )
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
        val currentlyFavorite = channel.url in favoriteUrls ||
            stableChannelId(channel)?.let { it in favoriteContentIds } == true
        stableChannelId(channel)?.let { contentId ->
            favoriteContentIds = if (currentlyFavorite) {
                favoriteContentIds - contentId
            } else {
                favoriteContentIds + contentId
            }
            saveProfilePreference(LOCAL_FAVORITE_IDS_ID, KEY_FAVORITE_IDS, favoriteContentIds.joinToString("\n") { it.value })
        }
        favoriteUrls = if (channel.url in favoriteUrls) {
            favoriteUrls - channel.url
        } else {
            favoriteUrls + channel.url
        }
        saveProfilePreference(LOCAL_FAVORITE_URLS_ID, KEY_FAVORITE_URLS, favoriteUrls.joinToString("\n"))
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
            val mappedChannelId = ChannelGuideMapping.resolve(channel, channelCustomizations, guideMappings)
            val currentProgram = guide.currentProgramFor(channel, mappedChannelId = mappedChannelId)
            val nextProgram = guide.nextProgramFor(channel, mappedChannelId = mappedChannelId)
            val guideState = when {
                currentProgram != null -> "NOW  ·  ${currentProgram.title}"
                nextProgram != null -> "NEXT  ·  ${nextProgram.title}"
                else -> "No current programme"
            }
            val channelLabel = label("${channel.name}  ·  $guideState", 16f, accentColor, true)
            channelLabel.setPadding(0, dp(14), 0, dp(6))
            guideRows.addView(channelLabel)
            guideRows.addView(
                button(if (mappedChannelId == null) "Match guide" else "Change guide") {
                    showGuideMatcher(channel)
                },
                LinearLayout.LayoutParams(-1, dp(50))
            )
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val programs = guide.programsFor(channel, mappedChannelId)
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
                row.addView(tuneButton, LinearLayout.LayoutParams(-1, dp(54)))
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
                    firstGuideCell = firstGuideCell ?: programButton
                    if (channel.url == guideFocusedChannelUrl && program.title == guideFocusedProgramTitle) focusedGuideCell = programButton
                    row.addView(programButton, LinearLayout.LayoutParams(0, dp(68), 1f))
                    row.addView(space(8))
                }
            }
            guideRows.addView(row)
            guideRows.addView(space(10))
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
        val mappedChannelId = ChannelGuideMapping.resolve(channel, channelCustomizations, guideMappings)
        val checked = if (mappedChannelId == null) {
            0
        } else {
            guideEntries.indexOfFirst { it.key == mappedChannelId }.let { if (it < 0) 0 else it + 1 }
        }
        AlertDialog.Builder(this)
            .setTitle("Match guide for ${channel.name}")
            .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, which ->
                val guideId = guideEntries.getOrNull(which - 1)?.key
                val contentId = stableChannelId(channel)
                if (contentId == null) {
                    guideMappings = if (guideId == null) guideMappings - channel.url else guideMappings + (channel.url to guideId)
                    saveProfilePreference(LOCAL_GUIDE_MATCHES_ID, KEY_GUIDE_MATCHES, GuideMatchCodec.encode(guideMappings))
                } else {
                    guideMappings = guideMappings - channel.url
                saveProfilePreference(LOCAL_GUIDE_MATCHES_ID, KEY_GUIDE_MATCHES, GuideMatchCodec.encode(guideMappings))
                    val existing = channelCustomizations[contentId]
                    channelCustomizations = channelCustomizations + (contentId to ChannelCustomization(
                        contentId = contentId,
                        customName = existing?.customName,
                        customGroup = existing?.customGroup,
                        customLogoUrl = existing?.customLogoUrl,
                        guideChannelId = guideId,
                        hidden = existing?.hidden == true,
                        favorite = existing?.favorite == true,
                        updatedAtMs = System.currentTimeMillis()
                    ))
                    saveChannelCustomizations()
                }
                dialog.dismiss()
                renderGuideRows()
                toast("Guide matching updated for ${channel.name}")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun channelsForUi(): List<PlaylistChannel> {
        val safeChannels = ChannelFilter.filterByRules(
            customizedChannels(playlistChannels),
            "",
            ChannelFilter.ALL_GROUP,
            playlistRules
        )
        return ChannelOrdering.prioritize(safeChannels, favoriteUrls, MAX_RENDERED_CHANNELS)
    }

    private fun customizedChannels(channels: List<PlaylistChannel>): List<PlaylistChannel> = channels.mapNotNull { channel ->
        val customization = stableChannelId(channel)?.let(channelCustomizations::get) ?: return@mapNotNull channel
        if (customization.hidden) return@mapNotNull null
        channel.copy(
            name = customization.customName?.trim().takeUnless { it.isNullOrBlank() } ?: channel.name,
            group = customization.customGroup?.trim().takeUnless { it.isNullOrBlank() } ?: channel.group,
            logoUrl = customization.customLogoUrl?.trim().takeUnless { it.isNullOrBlank() } ?: channel.logoUrl
        )
    }

    private fun saveChannelCustomizations() {
        saveProfilePreference(
            LOCAL_CHANNEL_CUSTOMIZATIONS,
            KEY_CHANNEL_CUSTOMIZATIONS,
            ChannelCustomizationCodec.encode(channelCustomizations)
        )
    }

    private fun showChannelCustomizationDialog(channel: PlaylistChannel) {
        val contentId = stableChannelId(channel) ?: run {
            toast("This channel has no stable ID to customize")
            return
        }
        val existing = channelCustomizations[contentId]
        val nameInput = inputField("Custom channel name").apply { setText(existing?.customName.orEmpty()) }
        val groupInput = inputField("Custom group").apply { setText(existing?.customGroup.orEmpty()) }
        val hiddenCheck = CheckBox(this).apply {
            text = "Hide this channel from playlist and guide"
            setTextColor(textColor())
            isChecked = existing?.hidden == true
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(label("Only the stable channel ID and overlay are saved. The provider URL remains outside the customization record.", 14f, mutedColor, false))
            addView(nameInput, LinearLayout.LayoutParams(-1, dp(56)))
            addView(space(8))
            addView(groupInput, LinearLayout.LayoutParams(-1, dp(56)))
            addView(hiddenCheck, LinearLayout.LayoutParams(-1, dp(52)))
        }
        AlertDialog.Builder(this)
            .setTitle("Customize ${channel.name}")
            .setView(body)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Clear") { _, _ ->
                channelCustomizations = channelCustomizations - contentId
                saveChannelCustomizations()
                renderChannelList(focusUrl = channel.url)
                renderGuideRows()
                toast("Channel customization cleared")
            }
            .setPositiveButton("Save") { _, _ ->
                channelCustomizations = channelCustomizations + (contentId to ChannelCustomization(
                    contentId = contentId,
                    customName = nameInput.text?.toString()?.trim()?.takeUnless { it.isNullOrBlank() },
                    customGroup = groupInput.text?.toString()?.trim()?.takeUnless { it.isNullOrBlank() },
                    customLogoUrl = existing?.customLogoUrl,
                    guideChannelId = existing?.guideChannelId,
                    hidden = hiddenCheck.isChecked,
                    favorite = existing?.favorite == true,
                    updatedAtMs = System.currentTimeMillis()
                ))
                saveChannelCustomizations()
                renderChannelList(focusUrl = channel.url)
                renderGuideRows()
                toast("Channel customization saved locally")
            }
            .show()
    }

    private fun playlistRulesLabel(): String = buildString {
        append("Playlist rules: ")
        append(playlistRules.languageMode.name.lowercase().replace('_', ' '))
        append(" · ")
        append(if (playlistRules.excludeAdult) "safe" else "adult visible")
        append(" · ")
        append(if (playlistRules.deduplicate) "dedupe" else "duplicates")
        append(" · ")
        append(playlistRules.sort.name.lowercase().replace('_', ' '))
    }

    private fun savePlaylistRules() {
        saveProfilePreference(LOCAL_PLAYLIST_RULES, KEY_PLAYLIST_RULES, PlaylistRulesCodec.encode(playlistRules))
        if (::playlistRulesButton.isInitialized) playlistRulesButton.text = playlistRulesLabel()
    }

    private fun showPlaylistRulesPicker() {
        val languageModes = PlaylistLanguageMode.values()
        val languageLabels = languageModes.map { it.name.lowercase().replace('_', ' ') }
        val languageButton = Button(this).apply { text = "Language: ${languageLabels[languageModes.indexOf(playlistRules.languageMode)]}" }
        val sortModes = PlaylistSort.values()
        val sortLabels = sortModes.map { it.name.lowercase().replace('_', ' ') }
        val sortButton = Button(this).apply { text = "Sort: ${sortLabels[sortModes.indexOf(playlistRules.sort)]}" }
        val adultCheck = CheckBox(this).apply {
            text = "Exclude adult categories"
            setTextColor(textColor())
            isChecked = playlistRules.excludeAdult
        }
        val dedupeCheck = CheckBox(this).apply {
            text = "Deduplicate matching name/group rows"
            setTextColor(textColor())
            isChecked = playlistRules.deduplicate
        }
        var selectedLanguage = playlistRules.languageMode
        var selectedSort = playlistRules.sort
        languageButton.setOnClickListener {
            selectedLanguage = languageModes[(languageModes.indexOf(selectedLanguage) + 1) % languageModes.size]
            languageButton.text = "Language: ${selectedLanguage.name.lowercase().replace('_', ' ')}"
        }
        sortButton.setOnClickListener {
            selectedSort = sortModes[(sortModes.indexOf(selectedSort) + 1) % sortModes.size]
            sortButton.text = "Sort: ${selectedSort.name.lowercase().replace('_', ' ')}"
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(label("These rules change only visible playlist and guide rows. Playback stays on the current Media3 player until you select a channel.", 14f, mutedColor, false))
            addView(languageButton, LinearLayout.LayoutParams(-1, dp(54)))
            addView(sortButton, LinearLayout.LayoutParams(-1, dp(54)))
            addView(adultCheck, LinearLayout.LayoutParams(-1, dp(52)))
            addView(dedupeCheck, LinearLayout.LayoutParams(-1, dp(52)))
        }
        AlertDialog.Builder(this)
            .setTitle("Playlist rules")
            .setView(body)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Apply") { _, _ ->
                playlistRules = PlaylistRules(
                    languageMode = selectedLanguage,
                    excludeAdult = adultCheck.isChecked,
                    deduplicate = dedupeCheck.isChecked,
                    sort = selectedSort
                )
                excludeAdultChannels = playlistRules.excludeAdult
                savePlaylistRules()
                renderChannelList()
                renderGuideRows()
                toast("Playlist rules saved locally")
            }
            .show()
    }

    private fun launchImport(type: ImportType) {
        pendingImport = type
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            this.type = if (type == ImportType.LOCAL_WATCH_STATE ||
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
                    fantasyStatusLabel.text = "Sleeper unavailable · sample fixtures remain active"
                    toast("Could not load Sleeper matchup; sample fixtures remain active")
                }
            }
        }
    }

    private fun useSampleFantasyFixtures() {
        fantasyRequestGate.begin()
        fantasyDataSource = FixtureFantasyDataSource()
        fantasySourceLabel = "Sample fixtures"
        fantasySourceStatus = "Sample fantasy data active"
        rebuildUiForFantasy()
        toast("Sample fantasy fixtures active")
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
            loadProfilePlaylistState()
            loadProfileFavorites()
            mediaWatchStates = WatchStateCodec.decode(readProfileWatchState())
            watchAuthority = runCatching { watchAuthorityStore.load(profileId)?.authority }
                .getOrNull() ?: WatchAuthority.LOCAL
            if (::watchAuthorityButton.isInitialized) watchAuthorityButton.text = watchAuthorityLabel()
            if (::playlistRulesButton.isInitialized) playlistRulesButton.text = playlistRulesLabel()
            if (::excludeAdultCheckBox.isInitialized) excludeAdultCheckBox.isChecked = excludeAdultChannels
            renderChannelList()
            renderGuideRows()
            renderWatchNext()
            refreshLibraryScreens()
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
        "classic" -> "SUNDAY ROOM"
        "league" -> "SUNDAY ROOM · DOO DOO & CHUCKLES"
        else -> "SUNDAY ROOM · ${activeRoom.id}"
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
        val fantasyTargets = FantasyWatchNextSelector.select(
            FantasyWatchTargetBuilder.fromMatchup(fantasyDataSource.currentMatchup()),
            limit = 3
        )
        if (fantasyTargets.isNotEmpty()) {
            watchNextList.addView(label("FANTASY WATCH NEXT", 10f, mutedColor, true))
            watchNextList.addView(label("Follow active players and opponent threats.", 13f, mutedColor, false))
            watchNextList.addView(space(6))
            fantasyTargets.forEach { target ->
                watchNextList.addView(
                    button(fantasyWatchNextTitle(target)) { playFantasyWatchTarget(target) },
                    LinearLayout.LayoutParams(-1, dp(54))
                )
                watchNextList.addView(space(6))
            }
            watchNextList.addView(space(8))
        }
        val cards = if (providerLibraryLoaded) libraryMovies + librarySeries else MediaFixtures.movies + MediaFixtures.series
        val watchlistCards = cards
            .filter { stableMediaId(it)?.let(mediaWatchlistIds::contains) == true }
            .take(6)
        if (watchlistCards.isNotEmpty()) {
            watchNextList.addView(label("MY LIST", 10f, mutedColor, true))
            watchNextList.addView(label("Saved for this profile", 13f, mutedColor, false))
            watchNextList.addView(space(6))
            watchlistCards.forEach { card ->
                watchNextList.addView(
                    button("${card.title}  ·  ${if (card.kind == MediaKind.MOVIE) "Movie" else "Series"}") {
                        showMediaDetails(card)
                    },
                    LinearLayout.LayoutParams(-1, dp(54))
                )
                watchNextList.addView(space(6))
            }
            watchNextList.addView(space(8))
        }
        val items = WatchNextSelector.select(cards, mediaWatchStates)
        if (items.isEmpty()) {
            if (fantasyTargets.isEmpty() && watchlistCards.isEmpty()) {
                watchNextList.addView(label("Nothing is waiting locally yet.", 13f, mutedColor, false))
            } else if (watchlistCards.isEmpty()) {
                watchNextList.addView(label("No local movie or series progress yet.", 13f, mutedColor, false))
            }
            return
        }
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

    private fun fantasyPlayerLabel(player: com.sundayroom.app.data.FantasyPlayer): String =
        "${player.position}  ${player.name}  ${player.matchup}  ${player.impactLabel}"

    private fun scoreLabel(score: Double): String = "%.2f".format(score)

    private fun matchupMarginLabel(myScore: Double, opponentScore: Double): String {
        val margin = myScore - opponentScore
        return when (MatchupStateResolver.resolve(myScore, opponentScore)) {
            MatchupState.LEADING -> "Leading by ${scoreLabel(margin)}"
            MatchupState.TRAILING -> "Trailing by ${scoreLabel(-margin)}"
            MatchupState.TIED -> "Tied at ${scoreLabel(myScore)}"
        }
    }

    private fun roster(name: String, nameColor: () -> Int, score: String, players: List<String>): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        themed { background = rounded(surfaceAltColor, dp(12)) }
        addView(label(name, 12f, nameColor, true))
        addView(label(score, 27f, nameColor, true))
        players.forEach { playerLine -> addView(label(playerLine, 12f, mutedColor, false)) }
    }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(18), dp(20), dp(20))
        themed { background = rounded(surfaceColor, dp(16)) }
    }

    private fun navButton(title: String, action: () -> Unit): Button = button(title, action = action).apply {
        setTextSize(13f)
        setPadding(dp(16), 0, dp(16), 0)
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

    private fun label(text: String, size: Float, color: () -> Int, bold: Boolean): TextView = TextView(this).apply {
        this.text = text
        themed { setTextColor(color()) }
        setTextSize(size)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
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

    private fun controlBackground(normal: Int, focused: Int): android.graphics.drawable.StateListDrawable = android.graphics.drawable.StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_focused), rounded(focused, dp(8)))
        addState(intArrayOf(), rounded(normal, dp(8)))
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

    private val isMobileTarget: Boolean
        get() = packageName.endsWith(".mobile")

    override fun onDestroy() {
        activityDestroyed = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            systemBackCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        systemBackCallback = null
        cancelBufferingWatchdog()
        mainHandler.removeCallbacks(mediaWatchTicker)
        mainHandler.removeCallbacks(externalCaptionTicker)
        externalCaptionTickerScheduled = false
        companionRequestGate.begin()
        companionDeviceGrant?.clear()
        companionDeviceGrant = null
        cloudSession?.clear()
        cloudSession = null
        cloudClient = null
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

    private class BroadcastFocusFrame(context: Context) : FrameLayout(context) {
        var onSelect: (() -> Unit)? = null

        init {
            isFocusable = true
            isFocusableInTouchMode = true
            descendantFocusability = FOCUS_BLOCK_DESCENDANTS
            setOnFocusChangeListener { _, focused ->
                foreground = if (focused) roundedForeground(Color.WHITE) else null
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
            setStroke(4, stroke)
            cornerRadius = 18f
        }
    }

    companion object {
        private const val REQUEST_IMPORT = 4101
        private const val REQUEST_EXPORT = 4102
        private const val KEY_PLAYLIST = "playlist"
        private const val KEY_FAVORITE_URL = "favorite_url"
        private const val KEY_FAVORITE_NAME = "favorite_name"
        private const val KEY_FAVORITE_URLS = "favorite_urls"
        private const val KEY_FAVORITE_IDS = "favorite_content_ids"
        private const val KEY_MEDIA_WATCHLIST = "media_watchlist"
        private const val LOCAL_FAVORITE_URL_ID = "favorite_url"
        private const val LOCAL_FAVORITE_NAME_ID = "favorite_name"
        private const val LOCAL_FAVORITE_URLS_ID = "favorite_urls"
        private const val LOCAL_FAVORITE_IDS_ID = "favorite_content_ids"
        private const val LOCAL_MEDIA_WATCHLIST = "media_watchlist"
        private const val LOCAL_THEME = "theme"
        private const val LOCAL_RESIZE_MODE = "resize_mode"
        private const val LOCAL_EXCLUDE_ADULT = "exclude_adult_channels"
        private const val LOCAL_PLAYLIST_RULES = "playlist_rules"
        private const val LOCAL_CHANNEL_CUSTOMIZATIONS = "channel_customizations"
        private const val KEY_THEME = "doo_doo_theme"
        private const val KEY_RESIZE_MODE = "resize_mode"
        private const val KEY_EXCLUDE_ADULT = "exclude_adult_channels"
        private const val KEY_PLAYLIST_RULES = "playlist_rules"
        private const val KEY_CHANNEL_CUSTOMIZATIONS = "channel_customizations"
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
        private const val BUFFERING_WATCHDOG_MS = 12_000L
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
