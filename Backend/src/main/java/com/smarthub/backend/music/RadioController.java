package com.smarthub.backend.music;

import com.smarthub.backend.household.HubGuard;
import com.smarthub.backend.household.Permission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/radio")
@RequiredArgsConstructor
public class RadioController {

    private final RadioService radioService;
    private final HubGuard guard;

    public record PlayRequest(String stationId, String mood, String name, String streamUrl) {
    }

    public record VolumeRequest(Integer volume) {
    }

    @GetMapping("/state")
    public RadioState getState() {
        return radioService.getState();
    }

    @GetMapping("/stations")
    public List<RadioStation> listStations(@RequestParam(defaultValue = "all") String mood) {
        return radioService.getStations(mood);
    }

    @PostMapping("/play")
    public RadioState play(@RequestHeader(value = HubGuard.HEADER, required = false) String token, @RequestBody(required = false) PlayRequest body) {
        guard.require(token, Permission.PLAY_MUSIC);
        if (body == null) {
            return radioService.playByMood("lofi");
        }
        return radioService.play(body.stationId(), body.mood(), body.name(), body.streamUrl());
    }

    @PostMapping("/stop")
    public RadioState stop(@RequestHeader(value = HubGuard.HEADER, required = false) String token) {
        guard.require(token, null);
        return radioService.stop();
    }

    @PatchMapping("/volume")
    public RadioState setVolume(@RequestHeader(value = HubGuard.HEADER, required = false) String token, @RequestBody VolumeRequest body) {
        guard.require(token, null);
        int vol = (body != null && body.volume() != null) ? body.volume() : 70;
        return radioService.setVolume(vol);
    }
}
