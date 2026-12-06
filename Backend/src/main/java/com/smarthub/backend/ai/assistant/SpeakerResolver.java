package com.smarthub.backend.ai.assistant;

import com.smarthub.backend.household.HouseholdDtos.MemberDto;
import com.smarthub.backend.household.HouseholdService;
import com.smarthub.backend.household.HubSessionService;
import org.springframework.stereotype.Component;

/** Bilet Face ID -> kto mowi. Brak / wygasly bilet = {@link Speaker#LOCKED}. */
@Component
public class SpeakerResolver {

    private final HubSessionService sessions;
    private final HouseholdService household;

    public SpeakerResolver(HubSessionService sessions, HouseholdService household) {
        this.sessions = sessions;
        this.household = household;
    }

    public Speaker resolve(String token) {
        if (token == null || token.isBlank()) return Speaker.LOCKED;
        return sessions.get(token).map(s -> {
            MemberDto m = s.primary() == null ? null : household.getMember(s.primary());
            return new Speaker(s.primary(), m == null ? null : m.name(), m == null ? null : m.role(), s.present());
        }).orElse(Speaker.LOCKED);
    }
}
