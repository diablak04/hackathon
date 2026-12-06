package com.smarthub.backend.music;

public record RadioStation(
        String id,
        String name,
        String mood,
        String moodLabel,
        String streamUrl,
        String codec,
        int bitrate,
        String tags,
        String source
) {
}
