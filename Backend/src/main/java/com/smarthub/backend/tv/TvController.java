package com.smarthub.backend.tv;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tv")
@RequiredArgsConstructor
public class TvController {

    private final TvService tvService;

    public record WatchRequest(String channelId) {
    }

    public record AudioRequest(Integer volume, Boolean muted) {
    }

    @GetMapping("/channels")
    public List<TvChannel> listChannels(@RequestParam(defaultValue = "all") String category) {
        return tvService.getChannels(category);
    }

    @GetMapping("/state")
    public TvState getState() {
        return tvService.getState();
    }

    @PostMapping("/watch")
    public TvState watch(@RequestBody(required = false) WatchRequest body) {
        return tvService.watch(body != null ? body.channelId() : null);
    }

    @PostMapping("/stop")
    public TvState stop() {
        return tvService.stop();
    }

    @PatchMapping("/audio")
    public TvState updateAudio(@RequestBody AudioRequest body) {
        if (body == null) return tvService.getState();
        return tvService.updateAudio(body.volume(), body.muted());
    }
}
