package com.swadaya.player.model;

public final class PlaylistMeta {
    public static final String SOURCE_URL = "URL";
    public static final String SOURCE_FILE = "FILE";
    public static final String SOURCE_QR = "QR";
    public static final String SOURCE_SAMPLE = "SAMPLE";

    private final String id;
    private final String name;
    private final String sourceType;
    private final String sourceUri;
    private final String customEpgUrl;
    private final String detectedEpgUrl;
    private final int channelCount;
    private final long lastUpdatedMs;

    public PlaylistMeta(
            String id,
            String name,
            String sourceType,
            String sourceUri,
            String customEpgUrl,
            String detectedEpgUrl,
            int channelCount,
            long lastUpdatedMs) {
        this.id = id == null ? "" : id;
        this.name = name == null || name.trim().isEmpty() ? "Playlist Saya" : name.trim();
        this.sourceType = sourceType == null ? SOURCE_URL : sourceType;
        this.sourceUri = sourceUri == null ? "" : sourceUri.trim();
        this.customEpgUrl = customEpgUrl == null ? "" : customEpgUrl.trim();
        this.detectedEpgUrl = detectedEpgUrl == null ? "" : detectedEpgUrl.trim();
        this.channelCount = Math.max(0, channelCount);
        this.lastUpdatedMs = lastUpdatedMs;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSourceType() {
        return sourceType;
    }

    public String getSourceUri() {
        return sourceUri;
    }

    public String getCustomEpgUrl() {
        return customEpgUrl;
    }

    public String getDetectedEpgUrl() {
        return detectedEpgUrl;
    }

    public String getEffectiveEpgUrl() {
        if (!customEpgUrl.isEmpty()) {
            return customEpgUrl;
        }
        return detectedEpgUrl;
    }

    public int getChannelCount() {
        return channelCount;
    }

    public long getLastUpdatedMs() {
        return lastUpdatedMs;
    }

    public boolean isRemoteUrl() {
        return (SOURCE_URL.equals(sourceType) || SOURCE_QR.equals(sourceType))
                && (sourceUri.startsWith("http://") || sourceUri.startsWith("https://"));
    }

    public boolean isSample() {
        return SOURCE_SAMPLE.equals(sourceType);
    }

    public String getSourceBadgeLabel() {
        switch (sourceType) {
            case SOURCE_SAMPLE:
                return "Contoh Tes Publik";
            case SOURCE_FILE:
                return "Berkas Lokal";
            case SOURCE_QR:
                return "Kiriman QR HP";
            case SOURCE_URL:
            default:
                return "Tautan URL";
        }
    }

    public PlaylistMeta withUpdatedStats(String detectedEpg, int count, long updatedMs) {
        return new PlaylistMeta(
                id,
                name,
                sourceType,
                sourceUri,
                customEpgUrl,
                detectedEpg != null && !detectedEpg.trim().isEmpty() ? detectedEpg.trim() : detectedEpgUrl,
                count,
                updatedMs);
    }

    public PlaylistMeta withNameAndEpg(String newName, String newCustomEpgUrl) {
        return new PlaylistMeta(
                id,
                newName,
                sourceType,
                sourceUri,
                newCustomEpgUrl,
                detectedEpgUrl,
                channelCount,
                lastUpdatedMs);
    }
}
