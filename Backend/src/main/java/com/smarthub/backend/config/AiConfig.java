package com.smarthub.backend.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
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
            @Value("${hub.ai.default-provider:openAiChatModel}") String preferredBean
    ) {
        ChatModel selected = chatModels.getOrDefault(
                preferredBean,
                chatModels.values().stream().findFirst()
                        .orElseThrow(() -> new IllegalStateException("No ChatModel bean configured"))
        );

        return ChatClient.builder(selected)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    /**
     * Klient JDK zamiast Reactor Netty: Netty bral z puli polaczenia, ktore Ollama juz zamknela
     * ("The connection observed an error") - kazde polecenie AI trwalo dluzej albo konczylo sie bledem.
     */
    @Bean
    public RestClient.Builder restClientBuilder() {
        return RestClient.builder().requestFactory(new JdkClientHttpRequestFactory());
    }
}
