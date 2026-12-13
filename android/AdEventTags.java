package com.annixammu.sparksfullyrpg;

/** In-memory counts only. No identifiers, transport, or arbitrary event names. */
final class AdEventTags {
    enum Event {
        BANNER_IMPRESSION, APP_OPEN_IMPRESSION, REPLAY_IMPRESSION,
        REWARDED_IMPRESSION, REWARD_EARNED
    }

    private final long[] counts = new long[Event.values().length];
    private boolean allowed;
    private long generation;

    synchronized long generation() { return generation; }

    synchronized void setAllowed(boolean value) {
        if (value == allowed) return;
        allowed = value;
        generation++;
        if (!value) java.util.Arrays.fill(counts, 0L);
    }

    synchronized void record(Event event, long sourceGeneration) {
        if (!allowed || sourceGeneration != generation) return;
        int slot = event.ordinal();
        if (counts[slot] < Long.MAX_VALUE) counts[slot]++;
    }

    synchronized String summary() {
        if (!allowed) return "";
        return "Banner impressions: " + counts[0] +
            "\nApp-open impressions: " + counts[1] +
            "\nReplay impressions: " + counts[2] +
            "\nRewarded impressions: " + counts[3] +
            "\nRewards earned: " + counts[4];
    }
}
