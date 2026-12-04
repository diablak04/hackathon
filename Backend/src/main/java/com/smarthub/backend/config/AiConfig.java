package com.smarthub.backend.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Configuration
public class AiConfig {

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository repository) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)
                .maxMessages(14)
                .build();
    }

    @Bean
    public ChatClient chatClient(
            Map<String, ChatModel> chatModels,
            ChatMemory chatMemory,
            @Value("${hub.ai.default-provider:}") String preferredBean,
            @Value("${spring.ai.anthropic.api-key:}") String anthropicKey
    ) {
        // Domyslnie Claude, jesli jest klucz; inaczej OpenAI. HUB_AI_PROVIDER nadpisuje (np. ollamaChatModel).
        String wanted = !preferredBean.isBlank() ? preferredBean
                : !anthropicKey.isBlank() && !anthropicKey.startsWith("demo") ? "anthropicChatModel"
                : "openAiChatModel";
        ChatModel selected = chatModels.getOrDefault(
                wanted,
                chatModels.values().stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("No ChatModel bean configured"))
        );
        LoggerFactory.getLogger(AiConfig.class).info("Model AI: {} (dostepne: {})", wanted, chatModels.keySet());

        return ChatClient.builder(selected)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    @Bean
    public RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }
}
