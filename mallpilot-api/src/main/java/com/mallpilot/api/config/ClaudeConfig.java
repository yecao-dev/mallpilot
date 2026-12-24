package com.mallpilot.api.config;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.mallpilot.api.parse.ClaudeTripParser;
import com.mallpilot.api.parse.TripParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates the Claude-backed parser only when an API key is configured. Without one, /api/parse answers 503
 * and the form keeps working, so the demo never depends on a key.
 */
@Configuration
public class ClaudeConfig {

    @Bean
    @ConditionalOnExpression("!'${mallpilot.claude.api-key:}'.isBlank()")
    public TripParser claudeTripParser(@Value("${mallpilot.claude.api-key}") String apiKey,
                                       @Value("${mallpilot.claude.model}") String model) {
        AnthropicClient client = AnthropicOkHttpClient.builder().apiKey(apiKey).build();
        return new ClaudeTripParser(client, model);
    }
}
