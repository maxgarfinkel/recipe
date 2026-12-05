package com.maxgarfinkel.recipes.recipe.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FixturePagesTest {

    private final FixturePages pages = new FixturePages();

    @Test
    void servesPagesOnTheFixtureHost() {
        assertThat(pages.find("http://recipes.test/pomodoro")).get().asString().contains("San Marzano");
        assertThat(pages.find("https://RECIPES.test/flatbread/"))
                .get()
                .asString()
                .contains("Two-ingredient flatbreads");
    }

    @Test
    void leavesOtherUrlsAlone() {
        assertThat(pages.find("https://example.com/pomodoro")).isEmpty();
        assertThat(pages.find("not a url")).isEmpty();
    }

    @Test
    void unknownOrUnsafeNamesFail() {
        assertThatThrownBy(() -> pages.find("http://recipes.test/missing"))
                .isInstanceOf(RecipeImportException.class)
                .hasMessageContaining("missing.html");
        assertThatThrownBy(() -> pages.find("http://recipes.test/../application"))
                .isInstanceOf(RecipeImportException.class);
        assertThatThrownBy(() -> pages.find("http://recipes.test/")).isInstanceOf(RecipeImportException.class);
    }
}
