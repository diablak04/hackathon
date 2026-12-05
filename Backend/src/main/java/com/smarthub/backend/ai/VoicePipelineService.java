package com.smarthub.backend.ai;

import com.smarthub.backend.ws.ClientSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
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

    private final ChatClient chatClient;
    private final AssistantTools assistantTools;

    public void processAudioTurn(ClientSession session, byte[] rawPcm16k) {
        if (rawPcm16k == null || rawPcm16k.length == 0) {
            session.sendState("IDLE");
            return;
        }
        byte[] wav = AudioWavUtils.pcmToWav(rawPcm16k, 16_000, 1, 16);
        String transcript = transcribeStubOrProvider(wav);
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

            String systemPrompt = """
                    You are a helpful smart home display assistant.
                    Respond concisely in the user's language (max 2-3 sentences, plain text without Markdown).
                    Current time: %s. Client room: %s.
                    """.formatted(LocalDateTime.now(), session.getRoom());

            Flux<String> tokenStream = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userText)
                    .tools(assistantTools)
                    .toolContext(Map.of(
                            "room", session.getRoom(),
                            "session", session
                    ))
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, session.getConversationId()))
                    .stream()
                    .content();

            StringBuilder sentenceBuffer = new StringBuilder();
            for (String token : tokenStream.toIterable()) {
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

    private String transcribeStubOrProvider(byte[] wavAudio) {
        // TODO: Wire Whisper / Groq / ElevenLabs / Google GenAI transcription client
        log.debug("Received {} bytes WAV for STT", wavAudio.length);
        return "";
    }

    private byte[] synthesizeStubOrProvider(String sentence) {
        // TODO: Wire ElevenLabs / OpenAI / Piper TTS synthesis returning PCM/MP3 bytes
        log.debug("TTS requested for sentence: {}", sentence);
        return new byte[0];
    }
}
