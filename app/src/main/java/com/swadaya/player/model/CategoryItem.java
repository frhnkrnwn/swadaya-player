package com.swadaya.player.model;

public final class CategoryItem {
    private final String id;
    private final String label;
    private final int count;
    private final boolean special;
    private final boolean manuallyLocked;

    public CategoryItem(String id, String label, int count, boolean special, boolean manuallyLocked) {
        this.id = id;
        this.label = label;
        this.count = count;
        this.special = special;
        this.manuallyLocked = manuallyLocked;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public int getCount() {
        return count;
    }

    public boolean isSpecial() {
        return special;
    }

    public boolean isManuallyLocked() {
        return manuallyLocked;
    }
}
