package com.smarthub.backend.tv;

import com.smarthub.backend.ai.home.HomePort;
import com.smarthub.backend.ai.home.SmartDevice;
import com.smarthub.backend.tv.TvService.TvUpdatedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Telewizor w domu (urzadzenie "tv") = telewizja na hubie. "Wlacz telewizor" (AI, automatyzacja, przycisk)
 * uruchamia program, wylaczenie go zatrzymuje - i odwrotnie: wlaczenie kanalu na hubie zapala telewizor
 * na liscie urzadzen. Bez tego AI odpowiadalo "Telewizor wlaczony", a obrazu nie bylo.
 */
@Component
public class TvDeviceLink {

    private final HomePort home;
    private final TvService tv;

    public TvDeviceLink(HomePort home, TvService tv) {
        this.home = home;
        this.tv = tv;
        home.onChange(this::onDevice);
    }

    private void onDevice(SmartDevice d) {
        if (!"tv".equals(d.type)) return;
        boolean playing = tv.getState().playing();
        if (d.isOn && !playing) tv.watch(null);
        else if (!d.isOn && playing) tv.stop();
    }

    @EventListener
    public void onTv(TvUpdatedEvent e) {
        boolean playing = e.state().playing();
        home.devices().stream()
                .filter(d -> "tv".equals(d.type) && d.isOn != playing)
                .forEach(d -> home.apply(d.id, playing, null, "TV na hubie"));
    }
}
