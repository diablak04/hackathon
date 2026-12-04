package com.smarthub.backend.ai;

import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.automation.HubClock;
import com.smarthub.backend.smarthome.SmartDevice;
import com.smarthub.backend.smarthome.SmartHomeService;
import com.smarthub.backend.ws.ClientSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Orchestrates STT -> Spring AI ChatClient (with @Tool calls) -> sentence-by-sentence TTS streaming.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VoicePipelineService {

    private static final String END_SENTINEL = "__HUB_STREAM_END__";

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.forLanguageTag("pl"));

    private final ChatClient chatClient;
    private final AssistantTools assistantTools;
    private final SpeechToTextService speechToText;
    private final SmartHomeService smartHome;
    private final AutomationService automations;
    private final HubClock clock;

    public void processAudioTurn(ClientSession session, byte[] rawPcm16k) {
        if (rawPcm16k == null || rawPcm16k.length == 0) {
            session.sendState("IDLE");
            return;
        }
        // < 0,4 s dzwieku (16 kHz, 16 bit) = przypadkowe dotkniecie przycisku
        if (rawPcm16k.length < 16_000 * 2 * 4 / 10) {
            session.sendError("Za krótko. Przytrzymaj przycisk i powiedz polecenie.");
            session.sendState("IDLE");
            return;
        }
        byte[] wav = AudioWavUtils.pcmToWav(rawPcm16k, 16_000, 1, 16);
        session.sendState("TRANSCRIBING");
        String transcript;
        try {
            transcript = speechToText.transcribe(wav, "nagranie.wav", "audio/wav");
        } catch (Exception e) {
            log.warn("STT nie dziala: {}", e.getMessage());
            session.sendError("Nie udało się rozpoznać mowy: " + e.getMessage());
            session.sendState("IDLE");
            return;
        }
        if (transcript.isBlank()) {
            session.sendError("Nic nie usłyszałem. Spróbuj jeszcze raz.");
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

            BlockingQueue<String> ttsQueue = new LinkedBlockingQueue<>();
            Future<?> ttsWorker = startTtsWorker(session, ttsQueue, cancelled);

            String systemPrompt = systemPrompt(session);

            Flux<String> tokenStream = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userText)
                    .tools(assistantTools)
                    .toolContext(Map.of(
                            "room", session.getRoom(),
                            "session", session,
                            "command", userText,
                            "source", "llm"
                    ))
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, session.getConversationId()))
                    .stream()
                    .content();

            StringBuilder sentenceBuffer = new StringBuilder();
            boolean anyOutput = false;
            Iterable<String> tokens;
            try {
                tokens = tokenStream.toIterable();
                java.util.Iterator<String> it = tokens.iterator();
                // pierwszy token: tu wychodza bledy typu brak klucza / brak sieci
                java.util.List<String> head = new java.util.ArrayList<>();
                if (it.hasNext()) head.add(it.next());
                tokens = () -> new java.util.Iterator<>() {
                    int i = 0;
                    public boolean hasNext() { return i < head.size() || it.hasNext(); }
                    public String next() { return i < head.size() ? head.get(i++) : it.next(); }
                };
            } catch (Exception e) {
                log.warn("Model AI niedostepny ({}), uzywam parsera zapasowego", e.getMessage());
                ttsQueue.put(END_SENTINEL);
                ttsWorker.get();
                fallback(session, userText);
                return;
            }
            for (String token : tokens) {
                anyOutput = true;
                if (cancelled.get()) {
                    break;
                }
                sentenceBuffer.append(token);
                String sentence = extractCompleteSentence(sentenceBuffer);
                if (sentence != null) {
                    ttsQueue.put(sentence);
                }
            }

            if (!cancelled.get() && !sentenceBuffer.isEmpty()) {
                String tail = sentenceBuffer.toString().trim();
                if (!tail.isEmpty()) {
                    ttsQueue.put(tail);
                }
            }
            ttsQueue.put(END_SENTINEL);
            ttsWorker.get();
            if (!anyOutput && !cancelled.get()) session.sendAssistantChunk("Gotowe.");
        } catch (Exception e) {
            log.error("Error processing assistant turn", e);
            session.sendError("Assistant processing failed: " + e.getMessage());
        } finally {
            session.sendState("IDLE");
        }
    }

    private Future<?> startTtsWorker(
            ClientSession session,
            BlockingQueue<String> ttsQueue,
            AtomicBoolean cancelled
    ) {
        return Executors.newVirtualThreadPerTaskExecutor().submit(() -> {
            boolean speakingSent = false;
            try {
                while (!cancelled.get()) {
                    String sentence = ttsQueue.take();
                    if (END_SENTINEL.equals(sentence)) {
                        break;
                    }
                    String clean = stripMarkdownForSpeech(sentence);
                    if (clean.isEmpty()) {
                        continue;
                    }
                    session.sendAssistantChunk(clean);

                    byte[] audio = synthesizeStubOrProvider(clean);
                    if (cancelled.get()) {
                        break;
                    }
                    if (!speakingSent) {
                        session.sendState("SPEAKING");
                        speakingSent = true;
                    }
                    session.sendAudioBinary(audio);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private String systemPrompt(ClientSession session) {
        String who = session.getUserName() == null
                ? "nierozpoznana osoba (gość, traktuj jak dorosłego)"
                : session.getUserName() + " (" + (session.isAdult() ? "dorosły" : "dziecko") + ")";
        return """
                Jesteś asystentem inteligentnego domu na tablecie (hub domowy). Mówisz po polsku, krótko \
                (1-2 zdania, zwykły tekst bez Markdown, bo odpowiedź jest czytana na głos).
                Teraz w domu jest: %s. Tablet stoi w pokoju: %s.
                Mówi: %s. Zwracaj się do tej osoby po imieniu, jeśli je znasz.

                Urządzenia (id: nazwa, pokój, typ, stan):
                %s

                Zasady:
                - Polecenie "na teraz" -> controlDevice. Polecenie z czasem ("o 19", "za 10 minut", "codziennie o 7") \
                -> scheduleAutomation (to jest automatyzacja, którą dom wykona sam). Nie wykonuj od razu tego, co ma być później.
                - "Wieczorem o 8" = 20:00. Godzina bez pory dnia = najbliższe jej wystąpienie.
                - Gdy nie podano pokoju, a pasuje kilka świateł, wybierz to w pokoju tabletu, a jeśli tam nie ma, w salonie.
                - "Wszystkie światła" = wszystkie urządzenia typu light (jedna automatyzacja z kilkoma akcjami).
                - lock: on=true zamknij, on=false otwórz. Dziecko nie może sterować urządzeniami "tylko dla dorosłych" \
                - wtedy grzecznie odmów.
                - Po wykonaniu narzędzia potwierdź jednym zdaniem, co i kiedy się stanie, \
                np. "Jasne, Michał, o 19:00 zgaszę lampę główną."
                - Jeśli polecenie jest niejasne, zadaj jedno krótkie pytanie.
                """.formatted(WHEN.format(clock.now()), session.getRoom(), who, smartHome.describeForPrompt());
    }

    /** Bez modelu (brak klucza/sieci): prosty parser polecen, zeby dom dalej reagowal. */
    private void fallback(ClientSession session, String text) {
        FallbackCommandParser.Result r = FallbackCommandParser.parse(text, session.getUserName(), smartHome.devices());
        String reply = r.reply();
        if (r.understood()) {
            String error = null;
            if (!session.isAdult()) {
                for (Automation.Action a : r.actions()) {
                    SmartDevice d = smartHome.byId(a.deviceId()).orElse(null);
                    if (d != null && d.adultsOnly) {
                        error = "Tylko dorośli mogą sterować: " + d.name + ".";
                        break;
                    }
                }
            }
            if (error == null && "now".equals(r.triggerType())) {
                for (Automation.Action a : r.actions()) {
                    smartHome.apply(a.deviceId(), a.on(), a.value(), "polecenie " + (session.getUserName() == null ? "gościa" : session.getUserName()));
                }
            } else if (error == null) {
                Automation a = new Automation();
                a.summary = r.summary();
                a.command = text;
                a.ownerName = session.getUserName();
                a.triggerType = r.triggerType();
                a.time = r.time();
                a.delaySeconds = r.delaySeconds();
                a.repeat = r.repeat();
                a.actions = new java.util.ArrayList<>(r.actions());
                a.source = "fallback";
                error = automations.create(a, session.isAdult());
            }
            if (error != null) reply = error;
        }
        session.sendAssistantChunk(reply);
    }

    static String extractCompleteSentence(StringBuilder buffer) {
        for (int i = 0; i < buffer.length(); i++) {
            char c = buffer.charAt(i);
            if (c == '.' || c == '!' || c == '?') {
                // Avoid splitting on decimal numbers like 14.5
                if (c == '.' && i > 0 && i + 1 < buffer.length()
                        && Character.isDigit(buffer.charAt(i - 1))
                        && Character.isDigit(buffer.charAt(i + 1))) {
                    continue;
                }
                String sentence = buffer.substring(0, i + 1).trim();
                buffer.delete(0, i + 1);
                return sentence.isEmpty() ? null : sentence;
            }
        }
        return null;
    }

    private static String stripMarkdownForSpeech(String text) {
        return text.replaceAll("[*`#_~]", "").trim();
    }


    private byte[] synthesizeStubOrProvider(String sentence) {
        // TODO: Wire ElevenLabs / OpenAI / Piper TTS synthesis returning PCM/MP3 bytes
        log.debug("TTS requested for sentence: {}", sentence);
        return new byte[0];
    }
}
