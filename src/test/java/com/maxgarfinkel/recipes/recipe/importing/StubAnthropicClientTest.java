package com.maxgarfinkel.recipes.recipe.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class StubAnthropicClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    static Resource fixture(String name, String json) {
        return new ByteArrayResource(json.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return name;
            }
        };
    }

    static String fixtureJson(String purpose, String inputContains, String text) {
        String contains = inputContains == null ? "" : "\"inputContains\": \"" + inputContains + "\",";
        return """
                {"purpose": "%s", %s "response": {"content": [{"type": "text", "text": "%s"}]}}
                """.formatted(purpose, contains, text);
    }

    private StubAnthropicClient stub(Resource... fixtures) {
        return new StubAnthropicClient(List.of(fixtures), objectMapper);
    }

    private static String text(JsonNode response) {
        return response.path("content").path(0).path("text").asText();
    }

    @Test
    void isAlwaysConfigured() {
        assertThat(stub().isConfigured()).isTrue();
    }

    @Test
    void matchingFixtureWinsOverTheDefault() {
        StubAnthropicClient client = stub(
                fixture("a-default.json", fixtureJson("TEXT_EXTRACTION", null, "default")),
                fixture("b-cake.json", fixtureJson("TEXT_EXTRACTION", "Victoria sponge", "cake")));

        assertThat(text(client.sendMessages(AnthropicCall.textExtraction("A Victoria sponge recipe"), null)))
                .isEqualTo("cake");
        assertThat(text(client.sendMessages(AnthropicCall.textExtraction("Something else"), null)))
                .isEqualTo("default");
    }

    @Test
    void fixturesOnlyAnswerTheirOwnPurpose() {
        StubAnthropicClient client = stub(fixture("text.json", fixtureJson("TEXT_EXTRACTION", null, "text")));

        assertThatThrownBy(() -> client.sendMessages(AnthropicCall.ingredientRefinement("[\"1 egg\"]"), null))
                .isInstanceOf(AnthropicApiException.class)
                .hasMessageContaining("INGREDIENT_REFINEMENT");
    }

    @Test
    void firstMatchByFileNameWins() {
        StubAnthropicClient client = stub(
                fixture("b.json", fixtureJson("TEXT_EXTRACTION", "soup", "b")),
                fixture("a.json", fixtureJson("TEXT_EXTRACTION", "soup", "a")));

        assertThat(text(client.sendMessages(AnthropicCall.textExtraction("tomato soup"), null)))
                .isEqualTo("a");
    }

    @Test
    void visionFixturesMatchTheImageHash() {
        byte[] image = {1, 2, 3};
        String hash = AnthropicCall.sha256Hex(image);
        StubAnthropicClient client = stub(
                fixture("exact.json", fixtureJson("VISION_EXTRACTION", hash, "exact")),
                fixture("default.json", fixtureJson("VISION_EXTRACTION", null, "default")));

        assertThat(text(client.sendMessages(AnthropicCall.visionExtraction(image), null)))
                .isEqualTo("exact");
        assertThat(text(client.sendMessages(AnthropicCall.visionExtraction(new byte[] {9}), null)))
                .isEqualTo("default");
    }

    @Test
    void returnsACopySoCallersCantChangeTheFixture() {
        StubAnthropicClient client = stub(fixture("d.json", fixtureJson("TEXT_EXTRACTION", null, "same")));

        ((com.fasterxml.jackson.databind.node.ObjectNode) client.sendMessages(AnthropicCall.textExtraction("x"), null))
                .removeAll();

        assertThat(text(client.sendMessages(AnthropicCall.textExtraction("x"), null)))
                .isEqualTo("same");
    }

    @Test
    void rejectsTwoDefaultsForOnePurpose() {
        assertThatThrownBy(() -> stub(
                        fixture("a.json", fixtureJson("TEXT_EXTRACTION", null, "a")),
                        fixture("b.json", fixtureJson("TEXT_EXTRACTION", null, "b"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("More than one default");
    }

    @Test
    void rejectsMalformedFixtures() {
        assertThatThrownBy(() -> stub(fixture("p.json", fixtureJson("SUMMARY", null, "x"))))
                .hasMessageContaining("purpose 'SUMMARY'");
        assertThatThrownBy(() -> stub(fixture("e.json", fixtureJson("TEXT_EXTRACTION", "", "x"))))
                .hasMessageContaining("empty inputContains");
        assertThatThrownBy(() -> stub(fixture("r.json", "{\"purpose\": \"TEXT_EXTRACTION\", \"response\": {}}")))
                .hasMessageContaining("response.content[0].text");
    }

    /** The fixtures shipped for the dev profile load, and every recipe they return passes the schema check. */
    @Test
    void shippedFixturesAreValid() throws Exception {
        Resource[] shipped =
                new PathMatchingResourcePatternResolver().getResources("classpath*:dev-fixtures/anthropic/*.json");
        StubAnthropicClient client = new StubAnthropicClient(List.of(shipped), objectMapper);
        RecipeImportDraftParser parser = new RecipeImportDraftParser(objectMapper);

        assertThat(client.fixtures())
                .extracting(StubAnthropicClient.Fixture::purpose)
                .contains(AnthropicCall.Purpose.values());
        for (StubAnthropicClient.Fixture f : client.fixtures()) {
            String content = text(f.response());
            if (f.purpose() == AnthropicCall.Purpose.INGREDIENT_REFINEMENT) {
                assertThat(objectMapper.readTree(content).isArray())
                        .as(f.name())
                        .isTrue();
            } else {
                assertThat(parser.parse(content, null, "STUB").getName())
                        .as(f.name())
                        .isNotBlank();
            }
        }
        // Text extraction and vision always have an answer, so import works for any page or photo.
        assertThat(client.find(AnthropicCall.textExtraction("any page"))).isPresent();
        assertThat(client.find(AnthropicCall.visionExtraction(new byte[] {42}))).isPresent();
    }
}
