package com.smarthub.backend.tv;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TvService {

    public record TvUpdatedEvent(TvState state) {
    }

    private final ApplicationEventPublisher eventPublisher;
    private final List<TvChannel> channels;

    private volatile boolean playing = false;
    private volatile TvChannel currentChannel;
    private volatile boolean muted = false;
    private volatile int volume = 75;

    public TvService(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
        this.channels = List.of(
                new TvChannel(
                        "euronews-pl",
                        "Euronews PL",
                        "Wiadomości",
                        "PL",
                        "https://cdn-euronews.akamaized.net/live/eds/euronews-pl/26382/index.m3u8",
                        "https://images-2.rakuten.tv/storage/global-live-channel/translation/artwork/bc84c3b7-6008-4ee3-8f6a-e4bb4365f082-width200-quality90.jpeg",
                        "720p"
                ),
                new TvChannel(
                        "bigtime-pl",
                        "Bigtime · Darmowe Filmy",
                        "Filmy",
                        "PL",
                        "https://103f01c3ff79408e83c9212f8a374ecc.mediatailor.us-east-1.amazonaws.com/v1/master/0fb304b2320b25f067414d481a779b77db81760d/RakutenTV-eu_BjgtjmeDarmoweFilmy/playlist.m3u8",
                        "https://images-3.rakuten.tv/storage/global-live-channel/translation/artwork/1fe37ff8-c6b7-4123-8c68-653d657b4c5f-width200-quality90.jpeg",
                        "720p"
                ),
                new TvChannel(
                        "4fun-tv",
                        "4Fun TV",
                        "Muzyka",
                        "PL",
                        "https://stream.4fun.tv:8888/hls/4f.m3u8",
                        "https://i.imgur.com/rI1wo2l.png",
                        "LIVE"
                ),
                new TvChannel(
                        "4fun-kids",
                        "4Fun Kids",
                        "Dla dzieci",
                        "PL",
                        "https://stream.4fun.tv:8889/hls/4fk.m3u8",
                        "https://i.imgur.com/2JO5Y8c.png",
                        "576i"
                ),
                new TvChannel(
                        "echo24-pl",
                        "Echo24 TV",
                        "Regionalna",
                        "PL",
                        "https://echo24new.pl/LiveAppStreamECHO24/streams/GL0VksiIgQUS1672825288490.m3u8",
                        "https://i.imgur.com/KPogWAG.png",
                        "720p"
                ),
                new TvChannel(
                        "dw-news",
                        "DW News",
                        "Wiadomości",
                        "EN",
                        "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/index.m3u8",
                        "",
                        "1080p"
                )
        );
        this.currentChannel = this.channels.getFirst();
    }

    public List<TvChannel> getChannels(String category) {
        if (category == null || category.isBlank() || "all".equalsIgnoreCase(category) || "Wszystkie".equalsIgnoreCase(category)) {
            return channels;
        }
        return channels.stream()
                .filter(c -> c.category().equalsIgnoreCase(category))
                .toList();
    }

    public TvState getState() {
        return new TvState(playing, currentChannel, muted, volume);
    }

    public TvState watch(String queryOrId) {
        if (queryOrId != null && !queryOrId.isBlank()) {
            String q = queryOrId.toLowerCase();
            channels.stream()
                    .filter(c -> c.id().equalsIgnoreCase(q)
                            || c.name().toLowerCase().contains(q)
                            || c.category().toLowerCase().contains(q))
                    .findFirst()
                    .ifPresent(found -> this.currentChannel = found);
        }
        this.playing = true;
        TvState state = getState();
        eventPublisher.publishEvent(new TvUpdatedEvent(state));
        return state;
    }

    public TvState stop() {
        this.playing = false;
        TvState state = getState();
        eventPublisher.publishEvent(new TvUpdatedEvent(state));
        return state;
    }

    public TvState updateAudio(Integer nextVolume, Boolean nextMuted) {
        if (nextVolume != null) {
            this.volume = Math.max(0, Math.min(100, nextVolume));
        }
        if (nextMuted != null) {
            this.muted = nextMuted;
        }
        TvState state = getState();
        eventPublisher.publishEvent(new TvUpdatedEvent(state));
        return state;
    }
}
