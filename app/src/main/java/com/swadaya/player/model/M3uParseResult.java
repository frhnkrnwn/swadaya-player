package com.swadaya.player.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class M3uParseResult {
    private final List<Channel> channels;
    private final String detectedEpgUrl;
    private final Map<String, Integer> groupCounts;

    public M3uParseResult(List<Channel> channels, String detectedEpgUrl) {
        this.channels = channels == null ? Collections.emptyList() : Collections.unmodifiableList(channels);
        this.detectedEpgUrl = detectedEpgUrl == null ? "" : detectedEpgUrl.trim();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Channel channel : this.channels) {
            String grp = channel.getGroup();
            Integer current = counts.get(grp);
            counts.put(grp, current == null ? 1 : current + 1);
        }
        this.groupCounts = Collections.unmodifiableMap(counts);
    }

    public List<Channel> getChannels() {
        return channels;
    }

    public String getDetectedEpgUrl() {
        return detectedEpgUrl;
    }

    public Map<String, Integer> getGroupCounts() {
        return groupCounts;
    }
}
