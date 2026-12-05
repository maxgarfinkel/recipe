package com.maxgarfinkel.recipes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.maxgarfinkel.recipes.ingredient.IngredientAliasService;
import com.maxgarfinkel.recipes.ingredient.IngredientService;
import com.maxgarfinkel.recipes.recipe.RecipeService;
import com.maxgarfinkel.recipes.recipe.importing.ImportService;
import com.maxgarfinkel.recipes.unit.UnitService;
import com.maxgarfinkel.recipes.user.AppUserService;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.configuration.SpringDocSpecPropertiesConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.MultipleOpenApiSupportConfiguration;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The API contract: the OpenAPI description springdoc builds from every controller must equal the committed
 * {@code openapi.json}, which the frontend's types are generated from. A DTO or endpoint change without
 * {@code make api} fails here (in {@code make check}).
 *
 * <p>{@code make api} runs this test through {@code ./gradlew openApiSpec}, which sets {@code openapi.update} so the
 * test writes the file instead of comparing it.
 */
@WebMvcTest(properties = "springdoc.api-docs.enabled=true")
// The @WebMvcTest slice leaves out springdoc's auto-configuration.
@ImportAutoConfiguration({
    SpringDocConfiguration.class,
    SpringDocConfigProperties.class,
    SpringDocSpecPropertiesConfiguration.class,
    SpringDocWebMvcConfiguration.class,
    MultipleOpenApiSupportConfiguration.class
})
@Import({SecurityConfig.class, OpenApiConfig.class})
@WithMockUser
class OpenApiSpecTest {

    static final Path SPEC = Path.of("openapi.json");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RecipeService recipeService;

    @MockBean
    private IngredientService ingredientService;

    @MockBean
    private IngredientAliasService ingredientAliasService;

    @MockBean
    private ImportService importService;

    @MockBean
    private UnitService unitService;

    @MockBean
    private AppUserService appUserService;

    @MockBean
    private JwtDecoder jwtDecoder;

    @Test
    void committedSpecMatchesTheControllers() throws Exception {
        String generated = mockMvc.perform(get("/v3/api-docs"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(StandardCharsets.UTF_8)
                + "\n";

        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(SPEC, generated);
            return;
        }

        assertThat(SPEC)
                .withFailMessage("openapi.json is missing. Run `make api` and commit it.")
                .exists();
        String committed = Files.readString(SPEC);
        if (!committed.equals(generated)) {
            fail("openapi.json doesn't match the controllers and DTOs. Run `make api` (regenerates openapi.json and"
                    + " recipe-ui/src/generated/openapi.ts) and commit both. " + firstDifference(committed, generated));
        }
    }

    /** The first line that differs, so the failure says what changed without printing both files. */
    static String firstDifference(String committed, String generated) {
        List<String> was = committed.lines().toList();
        List<String> now = generated.lines().toList();
        int line = 0;
        while (line < was.size() && line < now.size() && was.get(line).equals(now.get(line))) {
            line++;
        }
        return "First difference at line %d: openapi.json has [%s], the controllers give [%s]."
                .formatted(
                        line + 1,
                        line < was.size() ? was.get(line).strip() : "end of file",
                        line < now.size() ? now.get(line).strip() : "end of file");
    }
}
