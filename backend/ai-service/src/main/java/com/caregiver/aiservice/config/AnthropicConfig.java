package com.caregiver.aiservice.config;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class AnthropicConfig {

    // The key comes from ANTHROPIC_API_KEY (backend/.env, never committed). Without it the client is still
    // built, so the service starts, but ClaudeSuggestionClient answers 503 instead of calling Claude.
    @Bean
    public AnthropicClient anthropicClient(@Value("${ai.anthropic.api-key:}") String apiKey) {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder()
                // A suggestion request takes roughly 10-30 s; give up well before the browser does
                .timeout(Duration.ofSeconds(90));
        if (!apiKey.isBlank()) {
            builder.apiKey(apiKey);
        }
        return builder.build();
    }
}
