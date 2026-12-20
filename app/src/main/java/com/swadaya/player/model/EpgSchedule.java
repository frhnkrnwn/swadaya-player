package com.swadaya.player.model;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

public final class EpgSchedule {
    public static final EpgSchedule EMPTY = new EpgSchedule(Collections.emptyMap(), Collections.emptyMap());

    private final Map<String, List<EpgProgram>> programsByChannelKey;
    private final Map<String, String> displayNameToChannelKey;
    private final int totalProgramCount;

    public EpgSchedule(
            Map<String, List<EpgProgram>> programsByChannelId,
            Map<String, String> displayNameAliases) {
        Map<String, List<EpgProgram>> normalized = new HashMap<>();
        int total = 0;
        if (programsByChannelId != null) {
            for (Map.Entry<String, List<EpgProgram>> entry : programsByChannelId.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue().isEmpty()) {
                    continue;
                }
                String key = normalizeKey(entry.getKey());
                List<EpgProgram> copy = new ArrayList<>(entry.getValue());
                Collections.sort(copy);
                normalized.put(key, Collections.unmodifiableList(copy));
                total += copy.size();
            }
        }
        Map<String, String> aliases = new HashMap<>();
        if (displayNameAliases != null) {
            for (Map.Entry<String, String> entry : displayNameAliases.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    aliases.put(normalizeKey(entry.getKey()), normalizeKey(entry.getValue()));
                }
            }
        }
        this.programsByChannelKey = Collections.unmodifiableMap(normalized);
        this.displayNameToChannelKey = Collections.unmodifiableMap(aliases);
        this.totalProgramCount = total;
    }

    public boolean isEmpty() {
        return totalProgramCount == 0;
    }

    public int getTotalProgramCount() {
        return totalProgramCount;
    }

    public int getChannelCount() {
        return programsByChannelKey.size();
    }

    public List<EpgProgram> getProgramsForChannel(String tvgId, String channelName) {
        if (programsByChannelKey.isEmpty()) {
            return Collections.emptyList();
        }
        if (tvgId != null && !tvgId.trim().isEmpty()) {
            String key = normalizeKey(tvgId);
            List<EpgProgram> direct = programsByChannelKey.get(key);
            if (direct != null) {
                return direct;
            }
            String aliased = displayNameToChannelKey.get(key);
            if (aliased != null) {
                List<EpgProgram> viaAlias = programsByChannelKey.get(aliased);
                if (viaAlias != null) {
                    return viaAlias;
                }
            }
        }
        if (channelName != null && !channelName.trim().isEmpty()) {
            String nameKey = normalizeKey(channelName);
            List<EpgProgram> directByName = programsByChannelKey.get(nameKey);
            if (directByName != null) {
                return directByName;
            }
            String aliased = displayNameToChannelKey.get(nameKey);
            if (aliased != null) {
                List<EpgProgram> viaAlias = programsByChannelKey.get(aliased);
                if (viaAlias != null) {
                    return viaAlias;
                }
            }
        }
        return Collections.emptyList();
    }

    public NowNextEpg getNowNext(Channel channel, long nowEpochMs) {
        if (channel == null) {
            return new NowNextEpg(null, null);
        }
        return getNowNext(channel.getTvgId(), channel.getName(), nowEpochMs);
    }

    public NowNextEpg getNowNext(String tvgId, String channelName, long nowEpochMs) {
        List<EpgProgram> list = getProgramsForChannel(tvgId, channelName);
        if (list.isEmpty()) {
            return new NowNextEpg(null, null);
        }
        EpgProgram now = null;
        EpgProgram next = null;
        for (int i = 0; i < list.size(); i++) {
            EpgProgram p = list.get(i);
            if (p.isAiringAt(nowEpochMs)) {
                now = p;
                if (i + 1 < list.size()) {
                    next = list.get(i + 1);
                }
                break;
            } else if (p.getStartMs() > nowEpochMs) {
                next = p;
                break;
            }
        }
        return new NowNextEpg(now, next);
    }

    public List<EpgProgram> getTodaySchedule(Channel channel, long nowEpochMs, TimeZone timeZone) {
        if (channel == null) {
            return Collections.emptyList();
        }
        return getTodaySchedule(channel.getTvgId(), channel.getName(), nowEpochMs, timeZone);
    }

    public List<EpgProgram> getTodaySchedule(String tvgId, String channelName, long nowEpochMs, TimeZone timeZone) {
        List<EpgProgram> list = getProgramsForChannel(tvgId, channelName);
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        TimeZone tz = timeZone != null ? timeZone : TimeZone.getDefault();
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(nowEpochMs);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long dayStart = cal.getTimeInMillis();
        cal.add(Calendar.DAY_OF_MONTH, 1);
        long dayEnd = cal.getTimeInMillis();

        List<EpgProgram> result = new ArrayList<>();
        for (EpgProgram p : list) {
            if (p.getEndMs() > dayStart && p.getStartMs() < dayEnd) {
                result.add(p);
            }
        }
        return result;
    }

    private static String normalizeKey(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }
}
