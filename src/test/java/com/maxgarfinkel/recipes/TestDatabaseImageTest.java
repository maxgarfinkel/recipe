package com.maxgarfinkel.recipes;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** Keeps the Testcontainers Postgres image in step with production. Needs no Docker. */
class TestDatabaseImageTest {

    @Test
    void testImageMatchesProductionDbImage() throws Exception {
        String compose = Files.readString(Path.of("compose.prod.yaml"));
        Matcher m = Pattern.compile("image:\\s*['\"]?(postgres:[^'\"\\s]+)").matcher(compose);
        assertThat(m.find()).as("postgres image in compose.prod.yaml").isTrue();
        assertThat(TestDatabase.IMAGE).isEqualTo(m.group(1));
    }
}
