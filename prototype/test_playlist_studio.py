import re
import unittest
from pathlib import Path


STUDIO = Path(__file__).with_name("PlaylistStudio.html")


class PlaylistStudioTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.html = STUDIO.read_text(encoding="utf-8")

    def test_history_controls_are_present(self):
        for control in ("versionSelect", "undo", "redo", "restoreVersion", "versionStatus"):
            self.assertIn(f'id="{control}"', self.html)

    def test_roadmap_status_discovers_redacted_client_foundations(self):
        self.assertIn("const loadCapabilities = async () =>", self.html)
        self.assertIn("fetch('/api/capabilities', { cache: 'no-store' })", self.html)
        self.assertIn("native client foundations", self.html)
        self.assertIn("platform.delivery === 'local' || platform.delivery === 'reference'", self.html)

    def test_mutations_record_reversible_versions(self):
        self.assertIn("const history = { entries: [], cursor: -1, restoring: false };", self.html)
        self.assertIn("const recordVersion = label =>", self.html)
        self.assertIn("history.entries.splice(history.cursor + 1)", self.html)
        self.assertIn("restoreSnapshot(target.snapshot)", self.html)
        self.assertGreaterEqual(len(re.findall(r"recordVersion\(", self.html)), 7)

    def test_source_refresh_preserves_custom_overlay_contract(self):
        self.assertIn("const previous = new Map(state.channels.map(row => [row.id, row]));", self.html)
        self.assertIn("const incomingProviders = new Set(next.map(row => row.providerId));", self.html)
        self.assertIn("const retained = state.channels.filter(row => !incomingProviders.has(row.providerId));", self.html)
        self.assertIn("state.channels = [...retained, ...refreshed];", self.html)
        self.assertIn("applyM3u(m3u, 'sample.m3u', false);", self.html)
        self.assertIn("recordVersion('Load sample fixtures');", self.html)
        self.assertIn('id="refreshM3u"', self.html)
        self.assertIn('let lastM3uFile = null;', self.html)
        self.assertIn('const refreshM3u = (recordHistory = true) =>', self.html)
        self.assertIn('id="refreshSchedule"', self.html)
        self.assertIn('const configureScheduledRefresh = () =>', self.html)
        self.assertIn('overlays were reapplied', self.html)

    def test_m3u_url_import_stays_browser_local_and_has_file_fallback(self):
        for control in ('m3uUrl', 'loadM3uUrl'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn('const loadM3uUrl = async () =>', self.html)
        self.assertIn("const fetchRemoteText = async value =>", self.html)
        self.assertIn("fetch(parsed.href, { cache: 'no-store' })", self.html)
        self.assertIn('Download the M3U file and choose it above.', self.html)
        self.assertIn("$('m3uUrl').value = '';", self.html)

    def test_xtream_metadata_import_ignores_playback_urls(self):
        self.assertIn('id="xtreamFile"', self.html)
        self.assertIn('const parseXtream = (text, source) =>', self.html)
        self.assertIn("const applyXtream = (text, label, saveVersion = true) =>", self.html)
        self.assertIn("xtreamStreamId: streamId", self.html)
        self.assertIn("url: ''", self.html)
        xtream_section = self.html.split('const parseXtream', 1)[1].split('const parseM3u', 1)[0]
        self.assertNotIn('stream_url', xtream_section)
        self.assertIn('stream URLs were ignored', self.html)
        self.assertIn('parseXtream, parseXmltv', self.html)

    def test_xmltv_url_import_and_stale_catalog_responses_are_guarded(self):
        for control in ('xmltvUrl', 'loadXmltvUrl'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn('id="refreshXmltv"', self.html)
        self.assertIn('let lastXmltvFile = null;', self.html)
        self.assertIn('const applyXmltv = (text, label, saveVersion = true) =>', self.html)
        self.assertIn('const refreshXmltv = (recordHistory = true) =>', self.html)
        self.assertIn('playback remains untouched.', self.html)
        self.assertIn('const loadXmltvUrl = async () =>', self.html)
        self.assertIn('catalogRequestSerial', self.html)
        self.assertIn('if (requestSerial !== companion.catalogRequestSerial) return;', self.html)
        self.assertIn('expectedRevision: companion.catalogRevision', self.html)
        self.assertIn('Catalog changed on the companion.', self.html)

    def test_optional_companion_catalog_controls_are_metadata_only(self):
        for control in ('companionNotice', 'loadCatalog', 'publishCatalog', 'companionStatus'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn('>Load metadata</button>', self.html)
        self.assertIn("const catalogPayload = () =>", self.html)
        self.assertIn("fetch(apiPath('/api/catalog'))", self.html)
        self.assertIn("Metadata only; stream URLs stayed local.", self.html)
        self.assertIn("const mergeCatalog = catalog =>", self.html)

    def test_catalog_history_controls_use_metadata_only_restore(self):
        for control in ('catalogVersion', 'loadCatalogHistory', 'restoreCatalog'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn("const loadCatalogHistory = async () =>", self.html)
        self.assertIn("fetch(apiPath('/api/catalog/history'))", self.html)
        self.assertIn("const restoreCatalog = async () =>", self.html)
        self.assertIn("fetch(apiPath('/api/catalog/restore')", self.html)
        self.assertIn("expectedRevision: companion.catalogRevision", self.html)
        self.assertIn("playback URLs remained local.", self.html)
        self.assertIn("render();\n          await loadCatalogHistory();", self.html)
        self.assertIn("$('companionStatus').textContent = 'Ready. Import a playlist, then publish or load metadata.';\n        loadCatalog();", self.html)

    def test_device_management_shows_tokens_once_and_lists_redacted_devices(self):
        for control in ('deviceId', 'deviceLabel', 'pairDevice', 'loadDevices', 'deviceSelect', 'revokeDevice', 'deviceToken'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn('<label for="deviceSelect">Active device</label>', self.html)
        self.assertIn("fetch(apiPath('/api/devices'))", self.html)
        self.assertIn("fetch(apiPath('/api/devices/pair')", self.html)
        self.assertIn("fetch(apiPath('/api/devices/revoke')", self.html)
        self.assertIn("$('deviceToken').value = String(paired.deviceToken || '')", self.html)
        self.assertIn("Tokens are not returned by this list.", self.html)
        self.assertIn("The companion stores only its hash.", self.html)

    def test_m3u_export_rejects_credential_bearing_playback_urls(self):
        self.assertIn("const exportSensitiveKeys = new Set", self.html)
        self.assertIn("const safeExportPlaybackUrl = value =>", self.html)
        self.assertIn("parsed.username || parsed.password", self.html)
        self.assertIn("exportSensitiveKeys.has(key.toLowerCase())", self.html)
        self.assertIn("pathSegments.length >= 4", self.html)
        self.assertIn("['live', 'movie', 'series']", self.html)
        self.assertIn("credential-bearing or invalid URL", self.html)
        self.assertIn("No visible channels had a safe export URL.", self.html)

    def test_private_companion_exports_are_expiring_and_revocable(self):
        for control in ('privateExportScope', 'privateExportTtl', 'createPrivateExport', 'loadPrivateExports', 'privateExportSelect', 'revokePrivateExport', 'privateExportLink', 'privateExportStatus'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn('value="CATALOG_METADATA"', self.html)
        self.assertIn('scope,', self.html)
        self.assertIn("let exportFormat = 'JSON'", self.html)
        self.assertIn("exportFormat = 'M3U'", self.html)
        self.assertIn("exportFormat = 'XMLTV'", self.html)
        self.assertIn('const buildM3uExport = () =>', self.html)
        self.assertIn('const buildXmltvExport = () =>', self.html)
        self.assertIn('content === undefined ? {} : { content }', self.html)
        self.assertIn("fetch(apiPath('/api/exports'))", self.html)
        self.assertIn("fetch(apiPath('/api/exports/revoke')", self.html)
        self.assertIn('stores only its token hash.', self.html)
        self.assertIn('discarded on restart.', self.html)

    def test_studio_ids_match_portable_catalog_contract(self):
        self.assertIn("const stableId = (source, tvgId, url) => `sr1:channel:${providerIdFor(source)}:${sourceIdFor(tvgId, url)}`;", self.html)
        self.assertIn("contentId: row.id", self.html)
        self.assertIn("const original = { ...pending, url: trimmed };", self.html)

    def test_bulk_edits_are_single_reversible_operations(self):
        for control in ('selectAll', 'bulkGroup', 'applyBulkGroup', 'bulkVisibility', 'applyBulkVisibility', 'bulkFavorite', 'applyBulkFavorite'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn("selectedIds: new Set()", self.html)
        self.assertIn("const selectedRows = () => visibleRows().filter(row => state.selectedIds.has(row.id));", self.html)
        self.assertIn("recordVersion(`Group ${rows.length} channels`);", self.html)
        self.assertIn("recordVersion(`${mode === 'hide' ? 'Hide' : 'Show'} ${rows.length} channels`);", self.html)
        self.assertIn("recordVersion(`${mode === 'on' ? 'Favorite' : 'Unfavorite'} ${rows.length} channels`);", self.html)
        self.assertIn("state.selectedIds.clear();", self.html)

    def test_visible_rows_support_local_deterministic_sorting(self):
        self.assertIn('id="sort"', self.html)
        for value in ('source', 'name', 'group', 'favorite'):
            self.assertIn(f'<option value="{value}"', self.html)
        self.assertIn("const filtered = candidates.filter(row =>", self.html)
        self.assertIn("left.name.localeCompare(right.name) || left.id.localeCompare(right.id)", self.html)
        self.assertIn("Number(right.favorite) - Number(left.favorite)", self.html)
        self.assertIn("['group', 'language', 'subtitles', 'sort', 'source', 'excludeAdult', 'dedupe', 'favoritesOnly']", self.html)

    def test_content_rules_track_language_subtitles_and_adult_flags(self):
        for control in ('language', 'subtitles', 'excludeAdult'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn('<option value="unknown">Unknown / review</option>', self.html)
        self.assertIn('<option value="english">English subtitles</option>', self.html)
        self.assertIn("const englishSubtitlePattern =", self.html)
        self.assertIn("const hasEnglishSubtitles = value =>", self.html)
        self.assertIn("hasEnglishSubtitles: hasEnglishSubtitles(", self.html)
        self.assertIn("isAdult: sensitivePattern.test(", self.html)
        self.assertIn("if (subtitles === 'english' && !row.hasEnglishSubtitles) return false;", self.html)
        self.assertIn("if (subtitles === 'none' && row.hasEnglishSubtitles) return false;", self.html)
        self.assertIn("if (row.language !== 'unknown') attributes.push", self.html)
        self.assertIn("tvg-subtitles=\"English\"", self.html)

    def test_content_rule_metadata_survives_history_refresh_and_catalog_publish(self):
        self.assertIn('hasEnglishSubtitles: row.hasEnglishSubtitles === true,', self.html)
        self.assertIn('isAdult: row.isAdult === true,', self.html)
        self.assertIn("subtitles: $('subtitles').value,", self.html)
        self.assertIn("$('subtitles').value = rules.subtitles;", self.html)
        self.assertIn("hasEnglishSubtitles: source.hasEnglishSubtitles === true,", self.html)
        self.assertIn("isAdult: source.isAdult === true", self.html)

    def test_source_health_is_local_and_orders_deduped_fallbacks(self):
        self.assertIn('id="sourceHealth"', self.html)
        self.assertIn("const sourceHealthStorageKey = 'sundayroom.studio.sourceHealth.v1';", self.html)
        self.assertIn("const sourceHealthValues = ['auto', 'healthy', 'degraded', 'offline'];", self.html)
        self.assertIn("const sourceHealthState = providerId =>", self.html)
        self.assertIn("const sourceHealthRank = providerId =>", self.html)
        self.assertIn("? 'ready' : 'attention'", self.html)
        self.assertIn("sourceHealthRank(left.providerId) - sourceHealthRank(right.providerId)", self.html)
        self.assertIn("recordVersion('Update source health');", self.html)
        self.assertIn('const sourceFailoverLabel = status =>', self.html)
        self.assertIn('Preferred failover', self.html)
        self.assertIn('Skipped on failover', self.html)
        self.assertIn('Failover #${failoverRank}', self.html)
        self.assertIn("sourceHealth: Object.fromEntries(sourceHealthOverrides)", self.html)
        self.assertNotIn("original.url", self.html.split("const saveSourceHealth = () =>", 1)[1].split("loadSmartPlaylists();", 1)[0])

    def test_custom_logo_is_an_overlay_not_provider_snapshot_data(self):
        self.assertIn("logo: ''", self.html)
        self.assertIn("logo: row.logo || ''", self.html)
        self.assertIn("logo: old.logo || ''", self.html)
        self.assertIn('class="logo" type="url"', self.html)
        self.assertIn("rowElement.querySelector('.logo').addEventListener", self.html)
        self.assertIn("const logo = row.logo || row.original.logo;", self.html)
        self.assertIn("row.logo = '';", self.html)

    def test_multi_source_and_favorite_filters_are_local(self):
        self.assertIn('id="source"', self.html)
        self.assertIn('id="favoritesOnly"', self.html)
        self.assertIn('const refreshSources = () =>', self.html)
        self.assertIn("if (providerId && row.providerId !== providerId) return false;", self.html)
        self.assertIn("if (favoritesOnly && !row.favorite) return false;", self.html)
        self.assertIn("['group', 'language', 'subtitles', 'sort', 'source', 'excludeAdult', 'dedupe', 'favoritesOnly']", self.html)

    def test_bulk_guide_mapping_is_reversible(self):
        for control in ('bulkGuide', 'applyBulkGuide'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn("$('applyBulkGuide').disabled = !hasSelection || !$('bulkGuide').value.trim();", self.html)
        self.assertIn("const applyBulkGuide = () =>", self.html)
        self.assertIn("rows.forEach(row => { row.guideId = guideId; });", self.html)
        self.assertIn("recordVersion(`Map ${rows.length} channels`);", self.html)

    def test_smart_playlists_store_only_filter_rules(self):
        for control in ('smartPlaylist', 'smartPlaylistName', 'saveSmartPlaylist', 'deleteSmartPlaylist'):
            self.assertIn(f'id="{control}"', self.html)
        self.assertIn("const smartPlaylistStorageKey = 'sundayroom.studio.smartPlaylists.v1';", self.html)
        self.assertIn("const currentSmartRules = () => ({", self.html)
        self.assertIn("const applySmartPlaylist = () =>", self.html)
        self.assertIn("const deleteSmartPlaylist = () =>", self.html)
        self.assertIn("filters only.", self.html)
        storage_section = self.html.split('const saveSmartPlaylists = () =>', 1)[1].split('loadSmartPlaylists();', 1)[0]
        self.assertNotIn("original.url", storage_section)


if __name__ == "__main__":
    unittest.main()
