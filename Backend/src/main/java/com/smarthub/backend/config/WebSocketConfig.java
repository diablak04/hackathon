package com.smarthub.backend.config;

import com.smarthub.backend.ws.HubWebSocketHandler;
import jakarta.websocket.server.ServerContainer;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final HubWebSocketHandler hubWebSocketHandler;
    private final com.smarthub.backend.ws.WakeWebSocketHandler wakeWebSocketHandler;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(hubWebSocketHandler, "/ws/hub", "/ws")
                .setAllowedOriginPatterns("*");
        // ciagly dzwiek do openWakeWord (slowo wybudzajace)
        registry.addHandler(wakeWebSocketHandler, "/ws/wake")
                .setAllowedOriginPatterns("*");
    }

    @Bean
    public ServletContextInitializer webSocketContainerInitializer() {
        return servletContext -> {
            Object attr = servletContext.getAttribute("jakarta.websocket.server.ServerContainer");
            if (attr instanceof ServerContainer container) {
                container.setDefaultMaxBinaryMessageBufferSize(512 * 1024);
                container.setDefaultMaxTextMessageBufferSize(64 * 1024);
            }
        };
    }
}
