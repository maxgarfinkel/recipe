package com.maxgarfinkel.recipes.recipe.importing;

import static org.assertj.core.api.Assertions.assertThat;

import com.maxgarfinkel.recipes.DatabaseCleaner;
import com.maxgarfinkel.recipes.PostgresTest;
import com.maxgarfinkel.recipes.SeedData;
import com.maxgarfinkel.recipes.devauth.DevJwtDecoder;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * The app as `make up` runs it: dev profile, no Anthropic API key, seeded data. URL and photo import work from the
 * fixtures alone; nothing reaches Anthropic or the network.
 */
@PostgresTest
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
@TestPropertySource(properties = "anthropic.api-key=")
class StubImportIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AnthropicClient anthropicClient;

    private RestClient client;

    @BeforeEach
    void setUp() {
        DatabaseCleaner.clean(jdbcTemplate);
        SeedData.apply(jdbcTemplate);
        client = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + DevJwtDecoder.TOKEN)
                .build();
    }

    private RecipeImportDraft importUrl(String url) {
        return client.post()
                .uri("/api/v1/recipe/import/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("url", url))
                .retrieve()
                .body(RecipeImportDraft.class);
    }

    private static RecipeImportDraft.ImportedIngredientLine line(RecipeImportDraft draft, String rawText) {
        return draft.getIngredientLines().stream()
                .filter(l -> l.getRawText().equals(rawText))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void devProfileUsesTheStub() {
        assertThat(anthropicClient).isInstanceOf(StubAnthropicClient.class);
    }

    @Test
    void schemaOrgPageWithRefinedIngredients() {
        RecipeImportDraft draft = importUrl("http://recipes.test/pomodoro");

        assertThat(draft.getName()).isEqualTo("Pasta al pomodoro");
        assertThat(draft.getExtractionSource()).isEqualTo("SCHEMA_ORG");
        assertThat(draft.getServings()).isEqualTo(4);
        assertThat(draft.getIngredientLines()).hasSize(6);
        // Refined by the fixture (the regex parser would keep "tins San Marzano tomatoes") and resolved against the
        // seed.
        var tomatoes = line(draft, "2 x 400 g tins San Marzano tomatoes");
        assertThat(tomatoes.getIngredientNameHint()).isEqualTo("tinned tomatoes");
        assertThat(tomatoes.getResolvedIngredient().getName()).isEqualTo("tinned tomatoes");
        assertThat(tomatoes.getResolvedUnit().getAbbreviation()).isEqualTo("g");
        // "bunch" is no unit: left for the user.
        assertThat(line(draft, "1 small bunch of basil").getResolvedIngredient())
                .isNull();
    }

    @Test
    void pageWithoutSchemaOrgGoesToTheTextFixture() {
        RecipeImportDraft draft = importUrl("http://recipes.test/flatbread");

        assertThat(draft.getName()).isEqualTo("Two-ingredient flatbreads");
        assertThat(draft.getExtractionSource()).isEqualTo("LLM");
        assertThat(line(draft, "250 g self-raising flour")
                        .getResolvedIngredient()
                        .getName())
                .isEqualTo("self-raising flour");
    }

    @Test
    void anyPhotoGetsTheVisionFixture() {
        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(MediaType.IMAGE_PNG);
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add(
                "image",
                new HttpEntity<>(
                        new ByteArrayResource(new byte[] {(byte) 0x89, 'P', 'N', 'G'}) {
                            @Override
                            public String getFilename() {
                                return "photo.png";
                            }
                        },
                        partHeaders));

        RecipeImportDraft draft = client.post()
                .uri("/api/v1/recipe/import/preview/image")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(RecipeImportDraft.class);

        assertThat(draft.getName()).isEqualTo("Shakshuka");
        assertThat(draft.getExtractionSource()).isEqualTo("VISION");
        assertThat(line(draft, "4 eggs").getResolvedIngredient().getName()).isEqualTo("egg");
    }

    @Test
    void unknownFixturePageIs422() {
        int status = client.post()
                .uri("/api/v1/recipe/import/preview")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("url", "http://recipes.test/no-such-page"))
                .exchange((request, response) -> response.getStatusCode().value());

        assertThat(status).isEqualTo(422);
    }

    @Test
    void healthNeedsNoToken() {
        String health = RestClient.create("http://localhost:" + port)
                .get()
                .uri("/actuator/health")
                .retrieve()
                .body(String.class);

        assertThat(health).contains("\"status\":\"UP\"");
    }
}
