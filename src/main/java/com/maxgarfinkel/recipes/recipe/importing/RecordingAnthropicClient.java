package com.maxgarfinkel.recipes.recipe.importing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.extern.slf4j.Slf4j;

/**
 * Calls the real API through {@code delegate} and writes each successful response as a stub fixture into
 * {@code directory}, ready to copy into {@code src/main/resources/dev-fixtures/anthropic/}. Used under
 * {@code anthropic.mode=record}; every call costs money.
 */
@Slf4j
public class RecordingAnthropicClient implements AnthropicClient {

    /** Inputs up to this length are matched whole; longer ones by their first characters. */
    static final int MAX_MATCH_LENGTH = 200;

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private final AnthropicClient delegate;
    private final ObjectMapper objectMapper;
    private final Path directory;
    private final Clock clock;
    private final AtomicInteger counter = new AtomicInteger();

    public RecordingAnthropicClient(AnthropicClient delegate, ObjectMapper objectMapper, Path directory, Clock clock) {
        this.delegate = delegate;
        this.objectMapper = objectMapper;
        this.directory = directory;
        this.clock = clock;
    }

    @Override
    public boolean isConfigured() {
        return delegate.isConfigured();
    }

    @Override
    public JsonNode sendMessages(AnthropicCall call, Object requestBody) {
        JsonNode response = delegate.sendMessages(call, requestBody);
        try {
            write(call, response);
        } catch (IOException e) {
            log.warn("Could not record Anthropic response: {}", e.getMessage());
        }
        return response;
    }

    private void write(AnthropicCall call, JsonNode response) throws IOException {
        Files.createDirectories(directory);
        String input = call.input() == null ? "" : call.input();
        ObjectNode fixture = objectMapper.createObjectNode();
        fixture.put("description", "Recorded " + clock.instant() + " from the real API; edit before committing.");
        fixture.put("purpose", call.purpose().name());
        if (!input.isEmpty()) {
            fixture.put(
                    "inputContains", input.length() <= MAX_MATCH_LENGTH ? input : input.substring(0, MAX_MATCH_LENGTH));
        }
        fixture.set("response", response);
        String fileName = "%s-%s-%d.json"
                .formatted(
                        call.purpose().name().toLowerCase().replace('_', '-'),
                        STAMP.format(clock.instant()),
                        counter.incrementAndGet());
        Path file = directory.resolve(fileName);
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), fixture);
        log.info("Recorded Anthropic {} response to {}", call.purpose(), file.toAbsolutePath());
    }
}
