package com.swadaya.player.model;

public final class NowNextEpg {
    private final EpgProgram now;
    private final EpgProgram next;

    public NowNextEpg(EpgProgram now, EpgProgram next) {
        this.now = now;
        this.next = next;
    }

    public EpgProgram getNow() {
        return now;
    }

    public EpgProgram getNext() {
        return next;
    }

    public boolean isEmpty() {
        return now == null && next == null;
    }
}
