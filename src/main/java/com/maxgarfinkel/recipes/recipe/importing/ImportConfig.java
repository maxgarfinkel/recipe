package com.maxgarfinkel.recipes.recipe.importing;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ImportConfig {

    @Bean
    public CompositeRecipeExtractor compositeRecipeExtractor(
            SchemaOrgExtractor schemaOrgExtractor, LlmExtractor llmExtractor) {
        return new CompositeRecipeExtractor(List.of(schemaOrgExtractor, llmExtractor));
    }
}
