package com.maxgarfinkel.recipes;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The dev seed data applies to a freshly migrated database, can be re-applied, and the app reads it. */
class SeedDataTest extends SpringTestBase {

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    @Test
    void appliesTwiceWithTheSameResult() {
        SeedData.apply(jdbcTemplate);
        List<Integer> first =
                List.of(count("recipe"), count("ingredient"), count("ingredient_quantity"), count("ingredient_alias"));

        SeedData.apply(jdbcTemplate);

        assertThat(first).containsExactly(3, 15, 19, 1);
        assertThat(List.of(
                        count("recipe"), count("ingredient"), count("ingredient_quantity"), count("ingredient_alias")))
                .isEqualTo(first);
        assertThat(count("unit")).isEqualTo(23);
    }

    @Test
    void theApiServesTheSeededRecipes() {
        SeedData.apply(jdbcTemplate);

        JsonNode page = restClient.get().uri("/api/v1/recipe/").retrieve().body(JsonNode.class);
        JsonNode recipe = restClient.get().uri("/api/v1/recipe/1").retrieve().body(JsonNode.class);

        assertThat(page.toString()).contains("Pasta al pomodoro", "Tomato soup", "Spaghetti aglio e olio");
        assertThat(recipe.path("name").asText()).isEqualTo("Pasta al pomodoro");
        assertThat(recipe.path("ingredientQuantities")).hasSize(6);
    }

    @Test
    void newRowsDontCollideWithSeededIds() throws Exception {
        SeedData.apply(jdbcTemplate);
        JsonNode seeded = restClient.get().uri("/api/v1/recipe/3").retrieve().body(JsonNode.class);
        ((ObjectNode) seeded).remove("id");
        ((ObjectNode) seeded).put("name", "Aglio e olio, again");
        for (JsonNode quantity : seeded.path("ingredientQuantities")) {
            ((ObjectNode) quantity).remove("id");
        }

        JsonNode saved = restClient
                .post()
                .uri("/api/v1/recipe/")
                .body(objectMapper.writeValueAsString(seeded))
                .retrieve()
                .body(JsonNode.class);

        assertThat(saved.path("id").asLong()).isGreaterThan(1000L);
        assertThat(count("recipe")).isEqualTo(4);
    }
}
