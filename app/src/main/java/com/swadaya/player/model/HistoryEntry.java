package com.swadaya.player.model;

public final class HistoryEntry {
    private final String channelKey;
    private final String name;
    private final String group;
    private final String logoUrl;
    private final String streamUrl;
    private final String tvgId;
    private final long watchedAtMs;

    public HistoryEntry(
            String channelKey,
            String name,
            String group,
            String logoUrl,
            String streamUrl,
            String tvgId,
            long watchedAtMs) {
        this.channelKey = channelKey == null ? "" : channelKey;
        this.name = name == null ? "" : name;
        this.group = group == null ? "Lainnya" : group;
        this.logoUrl = logoUrl == null ? "" : logoUrl;
        this.streamUrl = streamUrl == null ? "" : streamUrl;
        this.tvgId = tvgId == null ? "" : tvgId;
        this.watchedAtMs = watchedAtMs;
    }

    public static HistoryEntry fromChannel(Channel channel, long watchedAtMs) {
        return new HistoryEntry(
                channel.getStableKey(),
                channel.getName(),
                channel.getGroup(),
                channel.getLogoUrl(),
                channel.getStreamUrl(),
                channel.getTvgId(),
                watchedAtMs);
    }

    public String getChannelKey() {
        return channelKey;
    }

    public String getName() {
        return name;
    }

    public String getGroup() {
        return group;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public String getStreamUrl() {
        return streamUrl;
    }

    public String getTvgId() {
        return tvgId;
    }

    public long getWatchedAtMs() {
        return watchedAtMs;
    }
}
