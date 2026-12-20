package com.swadaya.player.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.swadaya.player.model.HistoryEntry;
import com.swadaya.player.model.PlaylistMeta;
import com.swadaya.player.security.PinManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class AppPrefs {
    private static final String PREFS_NAME = "swadaya_player_prefs";

    private static final String KEY_PLAYLISTS_JSON = "playlists_json";
    private static final String KEY_ACTIVE_PLAYLIST_ID = "active_playlist_id";
    private static final String KEY_FAVORITES = "favorite_channel_keys";
    private static final String KEY_HISTORY_JSON = "watch_history_json";
    private static final String KEY_AUTO_REFRESH_HOURS = "auto_refresh_hours";
    private static final String KEY_BUFFER_MODE = "buffer_mode";
    private static final String KEY_ACCENT_THEME = "accent_theme";
    private static final String KEY_PIN_HASH = "parental_pin_hash";
    private static final String KEY_PIN_SALT = "parental_pin_salt";
    private static final String KEY_LOCKED_CATEGORIES = "locked_categories";
    private static final String KEY_SORT_MODE = "sort_mode";
    private static final String KEY_LAST_CHANNEL_KEY = "last_channel_key";
    private static final String KEY_PREV_CHANNEL_KEY = "prev_channel_key";

    public static final int MAX_HISTORY_ITEMS = 50;

    public static final String BUFFER_SMALL = "SMALL";
    public static final String BUFFER_NORMAL = "NORMAL";
    public static final String BUFFER_LARGE = "LARGE";

    public static final String THEME_SUNSET = "SUNSET";
    public static final String THEME_GOLD = "GOLD";
    public static final String THEME_MINT = "MINT";

    private final SharedPreferences prefs;

    public AppPrefs(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    // --- Playlists ---

    public List<PlaylistMeta> getPlaylists() {
        String raw = prefs.getString(KEY_PLAYLISTS_JSON, "");
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        List<PlaylistMeta> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String id = o.optString("id", "");
                if (id.isEmpty()) {
                    continue;
                }
                list.add(new PlaylistMeta(
                        id,
                        o.optString("name", "Playlist Saya"),
                        o.optString("sourceType", PlaylistMeta.SOURCE_URL),
                        o.optString("sourceUri", ""),
                        o.optString("customEpgUrl", ""),
                        o.optString("detectedEpgUrl", ""),
                        o.optInt("channelCount", 0),
                        o.optLong("lastUpdatedMs", 0L)));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void savePlaylists(List<PlaylistMeta> playlists) {
        JSONArray arr = new JSONArray();
        if (playlists != null) {
            for (PlaylistMeta m : playlists) {
                try {
                    JSONObject o = new JSONObject();
                    o.put("id", m.getId());
                    o.put("name", m.getName());
                    o.put("sourceType", m.getSourceType());
                    o.put("sourceUri", m.getSourceUri());
                    o.put("customEpgUrl", m.getCustomEpgUrl());
                    o.put("detectedEpgUrl", m.getDetectedEpgUrl());
                    o.put("channelCount", m.getChannelCount());
                    o.put("lastUpdatedMs", m.getLastUpdatedMs());
                    arr.put(o);
                } catch (Exception ignored) {
                }
            }
        }
        prefs.edit().putString(KEY_PLAYLISTS_JSON, arr.toString()).apply();
    }

    public String getActivePlaylistId() {
        return prefs.getString(KEY_ACTIVE_PLAYLIST_ID, "");
    }

    public void setActivePlaylistId(String id) {
        prefs.edit().putString(KEY_ACTIVE_PLAYLIST_ID, id == null ? "" : id).apply();
    }

    public PlaylistMeta getActivePlaylist() {
        String activeId = getActivePlaylistId();
        List<PlaylistMeta> all = getPlaylists();
        if (all.isEmpty()) {
            return null;
        }
        for (PlaylistMeta m : all) {
            if (m.getId().equals(activeId)) {
                return m;
            }
        }
        return all.get(0);
    }

    // --- Favorites ---

    public Set<String> getFavoriteKeys() {
        Set<String> stored = prefs.getStringSet(KEY_FAVORITES, null);
        if (stored == null) {
            return new HashSet<>();
        }
        return new HashSet<>(stored);
    }

    public boolean isFavorite(String channelKey) {
        if (channelKey == null || channelKey.isEmpty()) {
            return false;
        }
        return getFavoriteKeys().contains(channelKey);
    }

    public boolean toggleFavorite(String channelKey) {
        if (channelKey == null || channelKey.isEmpty()) {
            return false;
        }
        Set<String> copy = new HashSet<>(getFavoriteKeys());
        boolean nowFav;
        if (copy.contains(channelKey)) {
            copy.remove(channelKey);
            nowFav = false;
        } else {
            copy.add(channelKey);
            nowFav = true;
        }
        prefs.edit().putStringSet(KEY_FAVORITES, copy).apply();
        return nowFav;
    }

    // --- Watch History (max 50) ---

    public List<HistoryEntry> getHistory() {
        String raw = prefs.getString(KEY_HISTORY_JSON, "");
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        List<HistoryEntry> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String key = o.optString("key", "");
                if (key.isEmpty()) {
                    continue;
                }
                list.add(new HistoryEntry(
                        key,
                        o.optString("name", ""),
                        o.optString("group", "Lainnya"),
                        o.optString("logoUrl", ""),
                        o.optString("streamUrl", ""),
                        o.optString("tvgId", ""),
                        o.optLong("watchedAtMs", 0L)));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void recordWatched(HistoryEntry entry) {
        if (entry == null || entry.getChannelKey().isEmpty()) {
            return;
        }
        String currentLast = prefs.getString(KEY_LAST_CHANNEL_KEY, "");
        SharedPreferences.Editor editor = prefs.edit();
        if (currentLast != null && !currentLast.isEmpty() && !currentLast.equals(entry.getChannelKey())) {
            editor.putString(KEY_PREV_CHANNEL_KEY, currentLast);
        }
        editor.putString(KEY_LAST_CHANNEL_KEY, entry.getChannelKey());

        List<HistoryEntry> current = getHistory();
        List<HistoryEntry> updated = new ArrayList<>(MAX_HISTORY_ITEMS);
        updated.add(entry);
        for (HistoryEntry existing : current) {
            if (!existing.getChannelKey().equals(entry.getChannelKey())) {
                updated.add(existing);
                if (updated.size() >= MAX_HISTORY_ITEMS) {
                    break;
                }
            }
        }

        JSONArray arr = new JSONArray();
        for (HistoryEntry item : updated) {
            try {
                JSONObject o = new JSONObject();
                o.put("key", item.getChannelKey());
                o.put("name", item.getName());
                o.put("group", item.getGroup());
                o.put("logoUrl", item.getLogoUrl());
                o.put("streamUrl", item.getStreamUrl());
                o.put("tvgId", item.getTvgId());
                o.put("watchedAtMs", item.getWatchedAtMs());
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        editor.putString(KEY_HISTORY_JSON, arr.toString()).apply();
    }

    public String getPreviousChannelKey() {
        return prefs.getString(KEY_PREV_CHANNEL_KEY, "");
    }

    public String getLastChannelKey() {
        return prefs.getString(KEY_LAST_CHANNEL_KEY, "");
    }

    // --- Auto-Refresh Interval ---

    public int getAutoRefreshHours() {
        return prefs.getInt(KEY_AUTO_REFRESH_HOURS, 0);
    }

    public void setAutoRefreshHours(int hours) {
        int clean = (hours == 6 || hours == 12 || hours == 24) ? hours : 0;
        prefs.edit().putInt(KEY_AUTO_REFRESH_HOURS, clean).apply();
    }

    public String getAutoRefreshLabel() {
        switch (getAutoRefreshHours()) {
            case 6:
                return "Setiap 6 Jam";
            case 12:
                return "Setiap 12 Jam";
            case 24:
                return "Setiap 24 Jam";
            default:
                return "Mati";
        }
    }

    // --- Buffer Size ---

    public String getBufferMode() {
        String m = prefs.getString(KEY_BUFFER_MODE, BUFFER_NORMAL);
        if (BUFFER_SMALL.equals(m) || BUFFER_LARGE.equals(m)) {
            return m;
        }
        return BUFFER_NORMAL;
    }

    public void setBufferMode(String mode) {
        if (!BUFFER_SMALL.equals(mode) && !BUFFER_LARGE.equals(mode)) {
            mode = BUFFER_NORMAL;
        }
        prefs.edit().putString(KEY_BUFFER_MODE, mode).apply();
    }

    public String getBufferModeLabel() {
        switch (getBufferMode()) {
            case BUFFER_SMALL:
                return "Kecil (Mulai Cepat)";
            case BUFFER_LARGE:
                return "Besar (Jaringan Kurang Stabil)";
            default:
                return "Normal (Seimbang)";
        }
    }

    // --- Accent Theme ---

    public String getAccentTheme() {
        String t = prefs.getString(KEY_ACCENT_THEME, THEME_SUNSET);
        if (THEME_GOLD.equals(t) || THEME_MINT.equals(t)) {
            return t;
        }
        return THEME_SUNSET;
    }

    public void setAccentTheme(String theme) {
        if (!THEME_GOLD.equals(theme) && !THEME_MINT.equals(theme)) {
            theme = THEME_SUNSET;
        }
        prefs.edit().putString(KEY_ACCENT_THEME, theme).apply();
    }

    public String getAccentThemeLabel() {
        switch (getAccentTheme()) {
            case THEME_GOLD:
                return "Emas Lembut";
            case THEME_MINT:
                return "Mint Segar";
            default:
                return "Oranye Senja";
        }
    }

    // --- Sort Mode ---

    public ChannelFilter.SortMode getSortMode() {
        String s = prefs.getString(KEY_SORT_MODE, ChannelFilter.SortMode.PLAYLIST_ORDER.name());
        if (ChannelFilter.SortMode.NAME_ASC.name().equals(s)) {
            return ChannelFilter.SortMode.NAME_ASC;
        }
        return ChannelFilter.SortMode.PLAYLIST_ORDER;
    }

    public void setSortMode(ChannelFilter.SortMode mode) {
        prefs.edit().putString(KEY_SORT_MODE, mode.name()).apply();
    }

    // --- Parental PIN & Category Locks ---

    public boolean isPinConfigured() {
        String h = prefs.getString(KEY_PIN_HASH, "");
        String s = prefs.getString(KEY_PIN_SALT, "");
        return h != null && !h.isEmpty() && s != null && !s.isEmpty();
    }

    public void setNewPin(String fourDigitPin) {
        String salt = PinManager.generateSaltHex();
        String hash = PinManager.hashPin(fourDigitPin, salt);
        prefs.edit()
                .putString(KEY_PIN_SALT, salt)
                .putString(KEY_PIN_HASH, hash)
                .apply();
        PinManager.setSessionUnlocked(false);
    }

    public void clearPin() {
        prefs.edit()
                .remove(KEY_PIN_HASH)
                .remove(KEY_PIN_SALT)
                .remove(KEY_LOCKED_CATEGORIES)
                .apply();
        PinManager.setSessionUnlocked(false);
    }

    public boolean verifyPin(String candidatePin) {
        String h = prefs.getString(KEY_PIN_HASH, "");
        String s = prefs.getString(KEY_PIN_SALT, "");
        return PinManager.verifyPin(candidatePin, h, s);
    }

    public boolean unlockSession(String candidatePin) {
        String h = prefs.getString(KEY_PIN_HASH, "");
        String s = prefs.getString(KEY_PIN_SALT, "");
        return PinManager.unlockSessionWithPin(candidatePin, h, s);
    }

    public Set<String> getLockedCategories() {
        Set<String> set = prefs.getStringSet(KEY_LOCKED_CATEGORIES, null);
        if (set == null) {
            return Collections.emptySet();
        }
        return new LinkedHashSet<>(set);
    }

    public boolean isCategoryLocked(String categoryName) {
        if (categoryName == null || categoryName.isEmpty()) {
            return false;
        }
        return getLockedCategories().contains(categoryName);
    }

    public boolean toggleCategoryLock(String categoryName) {
        if (categoryName == null || categoryName.isEmpty()) {
            return false;
        }
        Set<String> copy = new LinkedHashSet<>(getLockedCategories());
        boolean lockedNow;
        if (copy.contains(categoryName)) {
            copy.remove(categoryName);
            lockedNow = false;
        } else {
            copy.add(categoryName);
            lockedNow = true;
        }
        prefs.edit().putStringSet(KEY_LOCKED_CATEGORIES, copy).apply();
        return lockedNow;
    }

    public void setLockedCategories(Set<String> categories) {
        Set<String> copy = categories == null ? Collections.emptySet() : new LinkedHashSet<>(categories);
        prefs.edit().putStringSet(KEY_LOCKED_CATEGORIES, copy).apply();
    }
}
