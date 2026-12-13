package com.annixammu.sparksfullyrpg;

public final class AdEventTagsTest {
    private static void assertThat(boolean passed, String scenario) {
        if (!passed) throw new AssertionError(scenario);
    }

    public static void main(String[] args) {
        AdEventTags tags = new AdEventTags();
        long neverAllowed = tags.generation();
        tags.record(AdEventTags.Event.BANNER_IMPRESSION, neverAllowed);
        assertThat(tags.summary().isEmpty(), "default is off");

        tags.setAllowed(true);
        long first = tags.generation();
        tags.record(AdEventTags.Event.BANNER_IMPRESSION, neverAllowed);
        tags.record(AdEventTags.Event.REPLAY_IMPRESSION, first);
        tags.record(AdEventTags.Event.REWARD_EARNED, first);
        assertThat(tags.summary().contains("Banner impressions: 0"), "no old events counted");
        assertThat(tags.summary().contains("Replay impressions: 1"), "real callback count");
        assertThat(tags.summary().contains("Rewards earned: 1"), "real reward event");
        tags.setAllowed(false);
        tags.record(AdEventTags.Event.BANNER_IMPRESSION, first);
        assertThat(tags.summary().isEmpty(), "revocation hides and clears counters");

        tags.setAllowed(true);
        tags.record(AdEventTags.Event.REPLAY_IMPRESSION, first);
        assertThat(tags.summary().contains("Replay impressions: 0"), "stale callback cannot revive a counter");
        assertThat(tags.summary().contains("Rewards earned: 0"), "new opt-in starts empty");
        System.out.println("AdEventTags: deny by default, allow, revoke, re-allow and stale callback checks passed.");
    }
}
