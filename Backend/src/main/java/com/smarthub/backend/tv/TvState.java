package com.smarthub.backend.tv;

public record TvState(
        boolean playing,
        TvChannel currentChannel,
        boolean muted,
        int volume
) {
}
