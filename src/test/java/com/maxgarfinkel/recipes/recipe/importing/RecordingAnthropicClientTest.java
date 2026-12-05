package com.maxgarfinkel.recipes.recipe.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

class RecordingAnthropicClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T10:15:30Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;

    @Test
    void recordsAFixtureTheStubReplays() throws Exception {
        AnthropicClient real = mock(AnthropicClient.class);
        JsonNode response = objectMapper.readTree("{\"content\": [{\"type\": \"text\", \"text\": \"[]\"}]}");
        when(real.sendMessages(any(), any())).thenReturn(response);
        when(real.isConfigured()).thenReturn(true);
        RecordingAnthropicClient recorder = new RecordingAnthropicClient(real, objectMapper, dir, clock);
        AnthropicCall call = AnthropicCall.ingredientRefinement("[\"1 egg\"]");

        assertThat(recorder.isConfigured()).isTrue();
        assertThat(recorder.sendMessages(call, "body")).isEqualTo(response);

        List<Path> files;
        try (Stream<Path> list = Files.list(dir)) {
            files = list.toList();
        }
        assertThat(files)
                .extracting(p -> p.getFileName().toString())
                .containsExactly("ingredient-refinement-20261205-101530-1.json");
        List<Resource> resources = List.of(new FileSystemResource(files.getFirst()));
        StubAnthropicClient stub = new StubAnthropicClient(resources, objectMapper);
        assertThat(stub.sendMessages(call, null)).isEqualTo(response);
        assertThat(stub.fixtures().getFirst().inputContains()).isEqualTo("[\"1 egg\"]");
    }

    @Test
    void longInputsAreMatchedByTheirStart() throws Exception {
        AnthropicClient real = mock(AnthropicClient.class);
        when(real.sendMessages(any(), any()))
                .thenReturn(objectMapper.readTree("{\"content\": [{\"type\": \"text\", \"text\": \"{}\"}]}"));
        String page = "x".repeat(RecordingAnthropicClient.MAX_MATCH_LENGTH + 50);

        new RecordingAnthropicClient(real, objectMapper, dir, clock)
                .sendMessages(AnthropicCall.textExtraction(page), null);

        Path file;
        try (Stream<Path> list = Files.list(dir)) {
            file = list.findFirst().orElseThrow();
        }
        assertThat(objectMapper.readTree(file.toFile()).path("inputContains").asText())
                .hasSize(RecordingAnthropicClient.MAX_MATCH_LENGTH);
    }
}
