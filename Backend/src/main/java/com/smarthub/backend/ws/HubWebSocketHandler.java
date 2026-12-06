package com.smarthub.backend.ws;

import com.smarthub.backend.ai.VoicePipelineService;
import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.HouseholdService;
import com.smarthub.backend.household.HubGuard;
import com.smarthub.backend.household.Permission;
import com.smarthub.backend.music.RadioService;
import com.smarthub.backend.smarthome.SmartHomeService;
import com.smarthub.backend.tasks.TaskService;
import com.smarthub.backend.tv.TvService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class HubWebSocketHandler extends AbstractWebSocketHandler {

    private final VoicePipelineService voicePipeline;
    private final SmartHomeService smartHomeService;
    private final RadioService radioService;
    private final TvService tvService;
    private final TaskService taskService;
    private final ObjectMapper objectMapper;
    private final HubGuard guard;
    private final HouseholdService householdService;
    private final com.smarthub.backend.sensors.SensorService sensorService;
    private final Map<String, ClientSession> sessions = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession rawSession) {
        WebSocketSession safeSession = new ConcurrentWebSocketSessionDecorator(
                rawSession, 5_000, 512 * 1024
        );
        ClientSession clientSession = new ClientSession(safeSession, objectMapper);
        sessions.put(rawSession.getId(), clientSession);
        clientSession.sendEvent("DEVICES_SYNC", smartHomeService.getAllDevices());
        clientSession.sendEvent("RADIO_SYNC", radioService.getState());
        clientSession.sendEvent("TV_SYNC", tvService.getState());
        clientSession.sendEvent("TASKS_SYNC", taskService.getAllTasks());
        clientSession.sendEvent("MEMBERS_SYNC", householdService.listMembers());
        clientSession.sendEvent("SENSORS_SYNC", sensorService.all());
        log.info("Client connected: {}", rawSession.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession rawSession, TextMessage message) {
        ClientSession session = sessions.get(rawSession.getId());
        if (session == null) {
            return;
        }
        WsMessage.ClientEvent event = objectMapper.readValue(message.getPayload(), WsMessage.ClientEvent.class);
        if (event.type() == null) {
            return;
        }

        switch (event.type()) {
            // Klient po odblokowaniu Face ID (i przy kazdym odswiezeniu biletu): {"type":"SESSION","text":"<bilet>"}
            case "SESSION" -> session.setHubSession(event.text());
            case "AUDIO_START" -> session.startAudio(event.room());
            case "AUDIO_END" -> {
                byte[] pcmAudio = session.finishAndResetAudio();
                Thread.startVirtualThread(() -> voicePipeline.processAudioTurn(session, pcmAudio));
            }
            case "TEXT_QUERY" -> {
                if (event.room() != null && !event.room().isBlank()) {
                    session.startAudio(event.room());
                    session.finishAndResetAudio();
                }
                Thread.startVirtualThread(() -> voicePipeline.processTextTurn(session, event.text()));
            }
            case "TOGGLE_DEVICE" -> {
                if (event.deviceId() != null) {
                    smartHomeService.getAllDevices().stream().filter(d -> d.id().equals(event.deviceId())).findFirst()
                            .ifPresent(d -> {
                                boolean turningOn = event.isOn() != null ? event.isOn() : !d.isOn();
                                if (allowed(session, HubGuard.forDevice(d.type(), turningOn))) {
                                    smartHomeService.toggleDevice(event.deviceId(), event.isOn());
                                }
                            });
                }
            }
            case "SET_DEVICE_VALUE" -> {
                if (event.deviceId() != null && event.value() != null && allowed(session, Permission.CONTROL_DEVICES)) {
                    smartHomeService.setDeviceValue(event.deviceId(), event.value());
                }
            }
            case "CANCEL" -> session.cancelActiveResponse();
            default -> log.debug("Unhandled WebSocket event type: {}", event.type());
        }
    }

    /** Odmowa trafia do klienta jako ERROR z powodem po polsku; stan urzadzenia sie nie zmienia. */
    private boolean allowed(ClientSession session, Permission permission) {
        AccessDecision d = guard.decide(session.getHubSession(), permission);
        if (!d.allowed()) session.sendError(d.reason());
        return d.allowed();
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession rawSession, BinaryMessage message) {
        ClientSession session = sessions.get(rawSession.getId());
        if (session != null && session.isRecording()) {
            session.appendAudioChunk(message.getPayload());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession rawSession, CloseStatus status) {
        ClientSession session = sessions.remove(rawSession.getId());
        if (session != null) {
            session.cancelActiveResponse();
        }
        log.info("Client disconnected: {} ({})", rawSession.getId(), status);
    }

    @EventListener
    public void onDeviceUpdated(SmartHomeService.DeviceUpdatedEvent event) {
        sessions.values().forEach(session -> session.sendEvent("DEVICE_UPDATED", event.device()));
    }

    @EventListener
    public void onRadioUpdated(RadioService.RadioUpdatedEvent event) {
        sessions.values().forEach(session -> session.sendEvent("RADIO_UPDATED", event.state()));
    }

    @EventListener
    public void onSensorsUpdated(com.smarthub.backend.sensors.SensorService.SensorsUpdatedEvent event) {
        sessions.values().forEach(session -> session.sendEvent("SENSORS_UPDATED", event.readings()));
    }

    @EventListener
    public void onTvUpdated(TvService.TvUpdatedEvent event) {
        sessions.values().forEach(session -> session.sendEvent("TV_UPDATED", event.state()));
    }

    /** Dodanie / usuniecie osoby, zmiana roli, nowe ujecie twarzy -> lista domownikow na wszystkich ekranach. */
    @EventListener
    public void onMembersUpdated(HouseholdService.MembersUpdatedEvent event) {
        sessions.values().forEach(session -> session.sendEvent("MEMBERS_UPDATED", event.members()));
    }

    @EventListener
    public void onTasksUpdated(TaskService.TasksUpdatedEvent event) {
        sessions.values().forEach(session -> session.sendEvent("TASKS_UPDATED", event.tasks()));
    }
}
