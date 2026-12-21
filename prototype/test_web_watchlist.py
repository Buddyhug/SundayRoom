import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
HTML = (ROOT / "prototype" / "SundayRoom.html").read_text(encoding="utf-8")


class WebWatchlistContractTests(unittest.TestCase):
    def test_catalog_uses_stable_non_url_media_ids(self):
        self.assertIn("id:'sr1:media:'+type.toLowerCase()+':'+i", HTML)
        self.assertIn("const mediaByLegacyTitle=title=>catalog.find(item=>item.name===title)", HTML)

    def test_watchlist_is_profile_scoped_and_migrates_legacy_titles(self):
        self.assertIn("const profileStorageKey=(key,profileId=activeProfileId)=>'profile.'+profileId+'.'+key", HTML)
        self.assertIn("save(profileStorageKey('list'),migrated)", HTML)
        self.assertIn("save(profileStorageKey('list'),watchlist)", HTML)
        self.assertIn("const profiles=[['home','Home'],['guest','Guest'],['kids','Kids']]", HTML)

    def test_profile_switch_does_not_touch_playback(self):
        self.assertIn("function switchProfile(profileId)", HTML)
        self.assertIn("watchlist=loadProfileWatchlist()", HTML)
        self.assertIn("custom=normalizePersonalChannels(loadProfileValue('channels',[]))", HTML)
        self.assertIn("progress=loadProfileValue('progress',{})", HTML)
        self.assertIn("rebuildGuide()", HTML)
        self.assertNotIn("switchProfile(profileId);.*watch", HTML)

    def test_profile_progress_and_channels_use_profile_storage(self):
        self.assertIn("function saveProfileValue(key,value)", HTML)
        self.assertIn("saveProfileValue('progress',progress)", HTML)
        self.assertIn("saveProfileValue('channels',custom)", HTML)
        self.assertIn("const loadProfileValue=(key,fallback)=>", HTML)

    def test_optional_cloud_sync_uses_profile_safe_entities(self):
        self.assertIn("const webCloud={baseUrl:'',token:'',householdId:'',cursor:0", HTML)
        self.assertIn("entityType:'WATCHLIST'", HTML)
        self.assertIn("entityType:'WATCH_STATE'", HTML)
        self.assertIn("progressEntityId", HTML)
        self.assertIn("progressSyncPayload", HTML)
        self.assertIn("syncWebProgress", HTML)
        self.assertIn("/api/v1/sync/pull", HTML)
        self.assertIn("/api/v1/sync/push", HTML)
        self.assertIn("stable My List IDs, watch progress, reset markers, and personal channel definitions", HTML)
        self.assertIn("scope:'WATCH_PROGRESS'", HTML)
        self.assertIn("pendingProgressResetAtMs", HTML)
        self.assertIn("resetWebProgress", HTML)
        self.assertIn("entityType:'CHANNEL_CUSTOMIZATION'", HTML)
        self.assertIn("channelSyncPayload", HTML)
        self.assertIn("channelCursor", HTML)
        self.assertIn("channelFromRemoteChange", HTML)
        self.assertNotIn("channelSyncPayload=channel=>`sundayroom.v1|channel|${encodeSyncText(JSON.stringify({id:channel.id,name:channel.name,items:channel.items}))}`", HTML)
        self.assertIn("$('webCloudPassword').value=''", HTML)
        self.assertNotIn("save('webCloud", HTML)

    def test_cloud_endpoint_rejects_embedded_credentials_and_query(self):
        self.assertIn("parsed.username||parsed.password||parsed.search||parsed.hash", HTML)
        self.assertIn("normalizeWebCloudEndpoint", HTML)

    def test_cloud_household_inventory_is_runtime_only(self):
        self.assertIn("/api/v1/households", HTML)
        self.assertIn("webCloudRefreshHousehold", HTML)
        self.assertIn("/api/v1/devices/pair", HTML)
        self.assertIn("/api/v1/devices/revoke", HTML)
        self.assertIn("webCloud.paired=true", HTML)
        self.assertIn("webCloudPair", HTML)
        self.assertIn("webCloudHousehold", HTML)
        self.assertIn("household.profiles", HTML)
        self.assertIn("household.devices", HTML)
        self.assertIn("webCloud.household=null", HTML)

    def test_my_list_renders_stable_id_matches(self):
        self.assertIn("watchlist.forEach(id=>{const t=catalog.find(v=>v.id===id)", HTML)
        self.assertIn("My List, watch progress, and personal channels are saved per profile.", HTML)

    def test_progress_reset_is_profile_scoped_and_does_not_touch_player(self):
        self.assertIn("id=\"webResetProgress\"", HTML)
        self.assertIn("saveProfileValue('progress',progress)", HTML)
        self.assertIn("playback stayed local", HTML)
        self.assertNotIn("resetWebProgress();stopRedZone", HTML)


if __name__ == "__main__":
    unittest.main()
