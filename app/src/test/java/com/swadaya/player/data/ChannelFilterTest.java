package com.swadaya.player.data;

import com.swadaya.player.model.CategoryItem;
import com.swadaya.player.model.Channel;
import com.swadaya.player.model.HistoryEntry;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;

public class ChannelFilterTest {

    private List<Channel> sampleChannels() {
        return Arrays.asList(
                new Channel(1, "ch.z", "Zona Berita", "Zona Berita HD", "", "Berita", "https://contoh.id/1.m3u8", null),
                new Channel(2, "ch.a", "Alam Raya", "Alam Raya 4K", "", "Dokumenter", "https://contoh.id/2.m3u8", null),
                new Channel(3, "ch.b", "Bola Utama", "Bola Utama FHD", "", "Olahraga", "https://contoh.id/3.m3u8", null),
                new Channel(4, "ch.x", "Dewasa Malam", "Film 18+ Malam", "", "Dewasa", "https://contoh.id/4.m3u8", null)
        );
    }

    @Test
    public void searchFilterMatchesNameGroupAndTokens() {
        List<Channel> all = sampleChannels();

        List<Channel> byMultiToken = ChannelFilter.filterAndSort(
                all,
                ChannelFilter.CATEGORY_ALL,
                "alam 4k",
                ChannelFilter.SortMode.PLAYLIST_ORDER,
                Collections.emptySet(),
                Collections.emptyList(),
                false,
                false,
                Collections.emptySet());
        assertEquals(1, byMultiToken.size());
        assertEquals("Alam Raya 4K", byMultiToken.get(0).getName());

        List<Channel> byGroup = ChannelFilter.filterAndSort(
                all,
                ChannelFilter.CATEGORY_ALL,
                "olahraga",
                ChannelFilter.SortMode.PLAYLIST_ORDER,
                Collections.emptySet(),
                Collections.emptyList(),
                false,
                false,
                Collections.emptySet());
        assertEquals(1, byGroup.size());
        assertEquals("Bola Utama FHD", byGroup.get(0).getName());
    }

    @Test
    public void parentalPinAndManualCategoryLockHideChannelsUntilUnlocked() {
        List<Channel> all = sampleChannels();
        Set<String> manualLocks = new HashSet<>(Collections.singletonList("Olahraga"));

        // PIN active and session locked: "Dewasa" (adult keyword) AND "Olahraga" (manual lock) are hidden
        List<Channel> lockedList = ChannelFilter.filterAndSort(
                all,
                ChannelFilter.CATEGORY_ALL,
                "",
                ChannelFilter.SortMode.NAME_ASC,
                Collections.emptySet(),
                Collections.emptyList(),
                true,
                false,
                manualLocks);
        assertEquals(2, lockedList.size());
        assertEquals("Alam Raya 4K", lockedList.get(0).getName());
        assertEquals("Zona Berita HD", lockedList.get(1).getName());

        List<CategoryItem> lockedCategories = ChannelFilter.buildCategories(
                all,
                Collections.emptySet(),
                Collections.emptyList(),
                true,
                false,
                manualLocks);
        // Semua, Favorit, Terakhir Ditonton + Berita, Dokumenter = 5
        assertEquals(5, lockedCategories.size());

        // Session unlocked: all 4 channels visible
        List<Channel> unlockedList = ChannelFilter.filterAndSort(
                all,
                ChannelFilter.CATEGORY_ALL,
                "",
                ChannelFilter.SortMode.PLAYLIST_ORDER,
                Collections.emptySet(),
                Collections.emptyList(),
                true,
                true,
                manualLocks);
        assertEquals(4, unlockedList.size());
    }

    @Test
    public void favoritesAndWatchHistoryOrderingWorkCorrectly() {
        List<Channel> all = sampleChannels();
        Channel ch1 = all.get(0);
        Channel ch3 = all.get(2);

        Set<String> favs = new HashSet<>(Collections.singletonList(ch3.getStableKey()));
        List<HistoryEntry> history = Arrays.asList(
                HistoryEntry.fromChannel(ch3, 2000L),
                HistoryEntry.fromChannel(ch1, 1000L)
        );

        List<Channel> favChannels = ChannelFilter.filterAndSort(
                all,
                ChannelFilter.CATEGORY_FAVORITES,
                "",
                ChannelFilter.SortMode.PLAYLIST_ORDER,
                favs,
                history,
                false,
                false,
                Collections.emptySet());
        assertEquals(1, favChannels.size());
        assertEquals("Bola Utama FHD", favChannels.get(0).getName());

        List<Channel> recentChannels = ChannelFilter.filterAndSort(
                all,
                ChannelFilter.CATEGORY_HISTORY,
                "",
                ChannelFilter.SortMode.PLAYLIST_ORDER,
                favs,
                history,
                false,
                false,
                Collections.emptySet());
        assertEquals(2, recentChannels.size());
        assertEquals("Bola Utama FHD", recentChannels.get(0).getName());
        assertEquals("Zona Berita HD", recentChannels.get(1).getName());
    }
}
