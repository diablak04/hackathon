package com.smarthub.backend.music;

public record RadioState(
        boolean playing,
        String activeMood,
        RadioStation currentStation,
        int volume
) {
}
