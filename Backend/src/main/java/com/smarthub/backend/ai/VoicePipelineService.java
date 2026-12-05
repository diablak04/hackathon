package com.smarthub.backend.ai;

import com.smarthub.backend.ai.assistant.AssistantService;
import com.smarthub.backend.ai.assistant.SpeakerResolver;
import com.smarthub.backend.ws.ClientSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Glos / tekst z WebSocketu -> ten sam asystent co REST ({@link AssistantService}), z uprawnieniami z biletu
 * Face ID zapisanego w sesji WS (zdarzenie SESSION). Protokol zdarzen dla frontu bez zmian:
 * STATE (THINKING/IDLE), TRANSCRIPT, ASSISTANT_CHUNK, UI_CARD "AI_RESULT" (co dom zrobil / czego odmowiono).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VoicePipelineService {

    private final AssistantService assistant;
    private final SpeakerResolver speakers;
    private final SpeechToTextService stt;

    public void processAudioTurn(ClientSession session, byte[] rawPcm16k) {
        if (rawPcm16k == null || rawPcm16k.length == 0) {
            session.sendState("IDLE");
            return;
        }
        byte[] wav = AudioWavUtils.pcmToWav(rawPcm16k, 16_000, 1, 16);
        String transcript;
        try {
            session.sendState("THINKING");
            transcript = stt.transcribe(wav, "nagranie.wav", "audio/wav");
        } catch (Exception e) {
            log.warn("STT nie powiodlo sie: {}", e.getMessage());
            session.sendError("Nie udało się rozpoznać mowy: " + e.getMessage());
            session.sendState("IDLE");
            return;
        }
        processTextTurn(session, transcript);
    }

    public void processTextTurn(ClientSession session, String userText) {
        if (userText == null || userText.isBlank()) {
            session.sendState("IDLE");
            return;
        }
        AtomicBoolean cancelled = session.newTurnCancellationFlag();
        try {
            session.sendTranscript("user", userText);
            session.sendState("THINKING");
            AssistantService.Reply reply = assistant.handle(userText, speakers.resolve(session.getHubSession()), session.getRoom());
            if (cancelled.get()) return;
            session.sendAssistantChunk(reply.reply());
            session.sendUiCard("AI_RESULT", reply);
        } catch (Exception e) {
            log.error("Error processing assistant turn", e);
            session.sendError("Assistant processing failed: " + e.getMessage());
        } finally {
            session.sendState("IDLE");
        }
    }
}
