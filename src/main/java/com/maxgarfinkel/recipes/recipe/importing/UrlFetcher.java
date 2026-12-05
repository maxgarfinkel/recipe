package com.maxgarfinkel.recipes.recipe.importing;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Component
public class UrlFetcher {

    private final RestClient restClient;
    private final FixturePages fixturePages;

    public UrlFetcher(RestClient.Builder restClientBuilder, ObjectProvider<FixturePages> fixturePages) {
        this.restClient = restClientBuilder
                .defaultHeader("User-Agent", "Mozilla/5.0 (compatible; RecipeImporter/1.0)")
                .build();
        this.fixturePages = fixturePages.getIfAvailable();
    }

    public String fetch(String url) {
        Optional<String> fixture = fixturePages == null ? Optional.empty() : fixturePages.find(url);
        return fixture.orElseGet(() -> restClient.get()
                .uri(url)
                .retrieve()
                .body(String.class));
    }
}
