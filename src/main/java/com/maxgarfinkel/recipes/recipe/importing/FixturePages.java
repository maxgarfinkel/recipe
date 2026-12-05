package com.maxgarfinkel.recipes.recipe.importing;

import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Under the {@code dev} and {@code e2e} profiles, serves recipe pages for URLs on the reserved host
 * {@value #HOST} from {@code src/main/resources/dev-fixtures/pages/}, so URL import works offline:
 * {@code http://recipes.test/pomodoro} is {@code dev-fixtures/pages/pomodoro.html}. Other URLs are fetched as usual.
 * The {@code .test} top-level domain is reserved and never resolves, so no real site is shadowed.
 */
@Component
@Profile({"dev", "e2e"})
public class FixturePages {

    public static final String HOST = "recipes.test";
    private static final Pattern NAME = Pattern.compile("[a-z0-9-]+");

    /** The page for {@code url} if it is on {@value #HOST}; empty for any other URL. */
    public Optional<String> find(String url) {
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (!HOST.equalsIgnoreCase(uri.getHost())) {
            return Optional.empty();
        }
        String path = uri.getPath() == null ? "" : uri.getPath().replaceAll("^/+|/+$", "");
        if (!NAME.matcher(path).matches()) {
            throw new RecipeImportException("No fixture page at " + url + ": use http://" + HOST + "/<name>, where"
                    + " dev-fixtures/pages/<name>.html exists (lower-case letters, digits and dashes).");
        }
        Resource page = new ClassPathResource("dev-fixtures/pages/" + path + ".html");
        if (!page.exists()) {
            throw new RecipeImportException("No fixture page dev-fixtures/pages/" + path + ".html for " + url);
        }
        try (InputStream in = page.getInputStream()) {
            return Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Can't read fixture page " + page, e);
        }
    }
}
