package com.swadaya.player.data;

import com.swadaya.player.model.CategoryItem;
import com.swadaya.player.model.Channel;
import com.swadaya.player.model.HistoryEntry;
import com.swadaya.player.security.PinManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class ChannelFilter {
    public static final String CATEGORY_ALL = "__ALL__";
    public static final String CATEGORY_FAVORITES = "__FAVORITES__";
    public static final String CATEGORY_HISTORY = "__HISTORY__";

    public enum SortMode {
        PLAYLIST_ORDER,
        NAME_ASC
    }

    private static final Locale LOCALE_ID = new Locale("id", "ID");

    private ChannelFilter() {
    }

    public static boolean isHiddenByParentalControl(
            Channel channel,
            boolean pinConfigured,
            boolean sessionUnlocked,
            Set<String> lockedCategories) {
        if (channel == null) {
            return true;
        }
        boolean manuallyLocked = lockedCategories != null && lockedCategories.contains(channel.getGroup());
        if (sessionUnlocked) {
            return false;
        }
        if (manuallyLocked) {
            return true;
        }
        return pinConfigured && PinManager.isAdultContent(channel.getGroup(), channel.getName());
    }

    public static List<Channel> filterAccessibleChannels(
            List<Channel> allChannels,
            boolean pinConfigured,
            boolean sessionUnlocked,
            Set<String> lockedCategories) {
        if (allChannels == null || allChannels.isEmpty()) {
            return Collections.emptyList();
        }
        List<Channel> accessible = new ArrayList<>(allChannels.size());
        for (Channel ch : allChannels) {
            if (!isHiddenByParentalControl(ch, pinConfigured, sessionUnlocked, lockedCategories)) {
                accessible.add(ch);
            }
        }
        return accessible;
    }

    public static List<CategoryItem> buildCategories(
            List<Channel> allChannels,
            Set<String> favoriteKeys,
            List<HistoryEntry> historyEntries,
            boolean pinConfigured,
            boolean sessionUnlocked,
            Set<String> lockedCategories) {
        List<Channel> accessible = filterAccessibleChannels(
                allChannels, pinConfigured, sessionUnlocked, lockedCategories);

        int favCount = 0;
        Map<String, Channel> accessibleByKey = new HashMap<>(accessible.size() * 2 + 1);
        Map<String, Integer> groupCounts = new LinkedHashMap<>();

        for (Channel ch : accessible) {
            accessibleByKey.put(ch.getStableKey(), ch);
            if (favoriteKeys != null && favoriteKeys.contains(ch.getStableKey())) {
                favCount++;
            }
            String grp = ch.getGroup();
            Integer c = groupCounts.get(grp);
            groupCounts.put(grp, c == null ? 1 : c + 1);
        }

        int historyCount = 0;
        if (historyEntries != null) {
            for (HistoryEntry entry : historyEntries) {
                if (accessibleByKey.containsKey(entry.getChannelKey())) {
                    historyCount++;
                }
            }
        }

        List<CategoryItem> categories = new ArrayList<>(groupCounts.size() + 3);
        categories.add(new CategoryItem(CATEGORY_ALL, "Semua", accessible.size(), true, false));
        categories.add(new CategoryItem(CATEGORY_FAVORITES, "Favorit", favCount, true, false));
        categories.add(new CategoryItem(CATEGORY_HISTORY, "Terakhir Ditonton", historyCount, true, false));

        for (Map.Entry<String, Integer> entry : groupCounts.entrySet()) {
            boolean locked = lockedCategories != null && lockedCategories.contains(entry.getKey());
            categories.add(new CategoryItem(
                    entry.getKey(),
                    entry.getKey(),
                    entry.getValue(),
                    false,
                    locked));
        }
        return categories;
    }

    public static List<Channel> filterAndSort(
            List<Channel> allChannels,
            String selectedCategoryId,
            String searchQuery,
            SortMode sortMode,
            Set<String> favoriteKeys,
            List<HistoryEntry> historyEntries,
            boolean pinConfigured,
            boolean sessionUnlocked,
            Set<String> lockedCategories) {
        List<Channel> accessible = filterAccessibleChannels(
                allChannels, pinConfigured, sessionUnlocked, lockedCategories);
        if (accessible.isEmpty()) {
            return Collections.emptyList();
        }

        String category = (selectedCategoryId == null || selectedCategoryId.isEmpty())
                ? CATEGORY_ALL
                : selectedCategoryId;

        List<Channel> categoryFiltered;
        if (CATEGORY_ALL.equals(category)) {
            categoryFiltered = new ArrayList<>(accessible);
        } else if (CATEGORY_FAVORITES.equals(category)) {
            categoryFiltered = new ArrayList<>();
            if (favoriteKeys != null && !favoriteKeys.isEmpty()) {
                for (Channel ch : accessible) {
                    if (favoriteKeys.contains(ch.getStableKey())) {
                        categoryFiltered.add(ch);
                    }
                }
            }
        } else if (CATEGORY_HISTORY.equals(category)) {
            categoryFiltered = new ArrayList<>();
            if (historyEntries != null && !historyEntries.isEmpty()) {
                Map<String, Channel> byKey = new HashMap<>(accessible.size() * 2 + 1);
                for (Channel ch : accessible) {
                    byKey.put(ch.getStableKey(), ch);
                }
                for (HistoryEntry entry : historyEntries) {
                    Channel match = byKey.get(entry.getChannelKey());
                    if (match != null) {
                        categoryFiltered.add(match);
                    }
                }
            }
        } else {
            categoryFiltered = new ArrayList<>();
            for (Channel ch : accessible) {
                if (category.equals(ch.getGroup())) {
                    categoryFiltered.add(ch);
                }
            }
        }

        List<Channel> searched = applySearchQuery(categoryFiltered, searchQuery);

        if (sortMode == SortMode.NAME_ASC) {
            Collections.sort(searched, new Comparator<Channel>() {
                @Override
                public int compare(Channel a, Channel b) {
                    int cmp = a.getName().toLowerCase(LOCALE_ID)
                            .compareTo(b.getName().toLowerCase(LOCALE_ID));
                    if (cmp != 0) {
                        return cmp;
                    }
                    return Integer.compare(a.getNumber(), b.getNumber());
                }
            });
        } else if (!CATEGORY_HISTORY.equals(category)) {
            Collections.sort(searched, new Comparator<Channel>() {
                @Override
                public int compare(Channel a, Channel b) {
                    return Integer.compare(a.getNumber(), b.getNumber());
                }
            });
        }

        return searched;
    }

    public static List<Channel> applySearchQuery(List<Channel> source, String searchQuery) {
        if (source == null || source.isEmpty()) {
            return new ArrayList<>();
        }
        if (searchQuery == null || searchQuery.trim().isEmpty()) {
            return new ArrayList<>(source);
        }
        String[] tokens = searchQuery.trim().toLowerCase(LOCALE_ID).split("\\s+");
        List<Channel> matched = new ArrayList<>();
        for (Channel ch : source) {
            if (matchesAllTokens(ch, tokens)) {
                matched.add(ch);
            }
        }
        return matched;
    }

    private static boolean matchesAllTokens(Channel ch, String[] tokens) {
        String nameLower = ch.getName().toLowerCase(LOCALE_ID);
        String groupLower = ch.getGroup().toLowerCase(LOCALE_ID);
        String tvgLower = ch.getTvgName().toLowerCase(LOCALE_ID);
        String numStr = String.valueOf(ch.getNumber());
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            boolean found = nameLower.contains(token)
                    || groupLower.contains(token)
                    || tvgLower.contains(token)
                    || numStr.equals(token);
            if (!found) {
                return false;
            }
        }
        return true;
    }
}
