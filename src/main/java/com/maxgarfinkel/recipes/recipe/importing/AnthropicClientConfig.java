package com.maxgarfinkel.recipes.recipe.importing;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Locale;

/**
 * Picks the {@link AnthropicClient} from {@code anthropic.mode} (env {@code ANTHROPIC_MODE}):
 * <ul>
 *     <li>{@code real}: the Anthropic API, needs {@code ANTHROPIC_API_KEY}. The default, and the only mode
 *     allowed outside the {@code dev}/{@code e2e} profiles.</li>
 *     <li>{@code stub}: replays fixtures from {@code anthropic.stub.fixtures}. The default under {@code dev} and
 *     {@code e2e} ({@code application-dev.yaml}, {@code application-e2e.yaml}).</li>
 *     <li>{@code record}: the real API, also writing each response as a fixture into {@code anthropic.record.dir}.</li>
 * </ul>
 */
@Configuration
public class AnthropicClientConfig {

    public enum Mode { REAL, STUB, RECORD }

    static final String[] STUB_PROFILES = {"dev", "e2e"};

    @Bean
    AnthropicClient anthropicClient(@Value("${anthropic.mode:real}") String mode,
                                    @Value("${anthropic.api-key:}") String apiKey,
                                    @Value("${anthropic.stub.fixtures:classpath*:dev-fixtures/anthropic/*.json}") String fixtures,
                                    @Value("${anthropic.record.dir:build/anthropic-recordings}") String recordDir,
                                    RestClient.Builder restClientBuilder,
                                    ObjectMapper objectMapper,
                                    ResourcePatternResolver resources,
                                    Environment environment) throws IOException {
        Mode parsed = parseMode(mode);
        if (parsed != Mode.REAL && !environment.acceptsProfiles(Profiles.of(STUB_PROFILES))) {
            throw new IllegalStateException("anthropic.mode=" + mode + " is only allowed under the 'dev' or 'e2e'"
                    + " profile. Unset ANTHROPIC_MODE to use the real Anthropic API.");
        }
        return switch (parsed) {
            case REAL -> new HttpAnthropicClient(restClientBuilder, objectMapper, apiKey);
            case STUB -> new StubAnthropicClient(List.of(resources.getResources(fixtures)), objectMapper);
            case RECORD -> new RecordingAnthropicClient(
                    new HttpAnthropicClient(restClientBuilder, objectMapper, apiKey),
                    objectMapper, Path.of(recordDir), Clock.systemUTC());
        };
    }

    static Mode parseMode(String mode) {
        try {
            return Mode.valueOf(mode.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Unknown anthropic.mode '" + mode + "': use real, stub or record.");
        }
    }
}
