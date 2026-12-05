package com.maxgarfinkel.recipes;

import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Applies {@code scripts/dev/seed.sql}, the dev seed data that `make seed` loads, to a test database. */
public final class SeedData {

    public static final Path FILE = Path.of("scripts/dev/seed.sql");

    private SeedData() {
    }

    public static void apply(JdbcTemplate jdbc) {
        try {
            jdbc.execute(Files.readString(FILE));
        } catch (IOException e) {
            throw new UncheckedIOException("Can't read " + FILE.toAbsolutePath(), e);
        }
    }
}
