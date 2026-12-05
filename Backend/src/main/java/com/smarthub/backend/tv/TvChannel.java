package com.smarthub.backend.tv;

public record TvChannel(
        String id,
        String name,
        String category,
        String country,
        String streamUrl,
        String logoUrl,
        String quality
) {
}
