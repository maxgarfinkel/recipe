package com.maxgarfinkel.recipes.recipe.importing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;

/**
 * Replays recorded Messages API responses instead of calling Anthropic: free, offline and deterministic.
 * Used under {@code anthropic.mode=stub} (the default for the {@code dev} and {@code e2e} profiles).
 * <p>
 * Each fixture is a JSON file (see {@code src/main/resources/dev-fixtures/anthropic/README.md}):
 * <pre>
 * { "purpose": "TEXT_EXTRACTION", "inputContains": "some text", "response": { ...Messages API response... } }
 * </pre>
 * A call gets the first fixture (by file name) of its purpose whose {@code inputContains} occurs in the call's
 * input; failing that, the one fixture of its purpose with no {@code inputContains} (the default); failing that,
 * an {@link AnthropicApiException}, which the callers treat like an API failure.
 */
@Slf4j
public class StubAnthropicClient implements AnthropicClient {

    record Fixture(String name, AnthropicCall.Purpose purpose, String inputContains, JsonNode response) {
        boolean isDefault() {
            return inputContains == null;
        }
    }

    private final List<Fixture> fixtures;

    public StubAnthropicClient(List<Resource> resources, ObjectMapper objectMapper) {
        List<Fixture> loaded = new ArrayList<>();
        for (Resource resource : resources) {
            loaded.add(load(resource, objectMapper));
        }
        loaded.sort(Comparator.comparing(Fixture::name));
        for (AnthropicCall.Purpose purpose : AnthropicCall.Purpose.values()) {
            List<String> defaults = loaded.stream()
                    .filter(f -> f.purpose() == purpose && f.isDefault())
                    .map(Fixture::name)
                    .toList();
            if (defaults.size() > 1) {
                throw new IllegalStateException("More than one default Anthropic stub fixture for " + purpose + ": "
                        + defaults + ". Give all but one an inputContains.");
            }
        }
        this.fixtures = List.copyOf(loaded);
        log.info("Anthropic stub active: {} fixtures, no calls to the real API.", fixtures.size());
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public JsonNode sendMessages(AnthropicCall call, Object requestBody) {
        Fixture fixture = find(call)
                .orElseThrow(() -> new AnthropicApiException("No Anthropic stub fixture for " + call.purpose()
                        + " matches this input, and there is no default."
                        + " Add one under dev-fixtures/anthropic/, or set ANTHROPIC_MODE=real."));
        log.info("Anthropic stub: {} answered from fixture {}", call.purpose(), fixture.name());
        return fixture.response().deepCopy();
    }

    Optional<Fixture> find(AnthropicCall call) {
        String input = call.input() == null ? "" : call.input();
        Optional<Fixture> match = fixtures.stream()
                .filter(f -> f.purpose() == call.purpose() && !f.isDefault() && input.contains(f.inputContains()))
                .findFirst();
        if (match.isPresent()) {
            return match;
        }
        return fixtures.stream()
                .filter(f -> f.purpose() == call.purpose() && f.isDefault())
                .findFirst();
    }

    List<Fixture> fixtures() {
        return fixtures;
    }

    private static Fixture load(Resource resource, ObjectMapper objectMapper) {
        String name = resource.getFilename();
        JsonNode root;
        try (InputStream in = resource.getInputStream()) {
            root = objectMapper.readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException("Can't read Anthropic stub fixture " + name, e);
        }
        String purposeText = root.path("purpose").asText("");
        AnthropicCall.Purpose purpose;
        try {
            purpose = AnthropicCall.Purpose.valueOf(purposeText);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Anthropic stub fixture " + name + " has purpose '" + purposeText
                    + "'; expected one of " + List.of(AnthropicCall.Purpose.values()));
        }
        JsonNode inputContains = root.path("inputContains");
        String contains = inputContains.isMissingNode() || inputContains.isNull() ? null : inputContains.asText();
        if (contains != null && contains.isEmpty()) {
            throw new IllegalStateException("Anthropic stub fixture " + name
                    + " has an empty inputContains; leave it out to make the fixture the default.");
        }
        JsonNode response = root.path("response");
        if (!response.path("content").path(0).path("text").isTextual()) {
            throw new IllegalStateException("Anthropic stub fixture " + name
                    + " needs response.content[0].text, as in a Messages API response.");
        }
        return new Fixture(name, purpose, contains, response);
    }
}
