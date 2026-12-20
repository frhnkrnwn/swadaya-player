package com.swadaya.player.model;

public final class EpgProgram implements Comparable<EpgProgram> {
    private final String channelId;
    private final String title;
    private final String description;
    private final long startMs;
    private final long endMs;

    public EpgProgram(String channelId, String title, String description, long startMs, long endMs) {
        this.channelId = channelId == null ? "" : channelId.trim();
        this.title = title == null || title.trim().isEmpty() ? "Program Tanpa Judul" : title.trim();
        this.description = description == null ? "" : description.trim();
        this.startMs = startMs;
        this.endMs = Math.max(startMs, endMs);
    }

    public String getChannelId() {
        return channelId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public long getStartMs() {
        return startMs;
    }

    public long getEndMs() {
        return endMs;
    }

    public boolean isAiringAt(long epochMs) {
        return epochMs >= startMs && epochMs < endMs;
    }

    public int getProgressPercent(long epochMs) {
        if (endMs <= startMs || epochMs <= startMs) {
            return 0;
        }
        if (epochMs >= endMs) {
            return 100;
        }
        return (int) (((epochMs - startMs) * 100L) / (endMs - startMs));
    }

    @Override
    public int compareTo(EpgProgram other) {
        return Long.compare(this.startMs, other.startMs);
    }
}
