package com.maxgarfinkel.recipes;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

/** Proves DB-backed tests run against the Testcontainers database, not the dev database. */
@PostgresTest
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TestDatabaseIsolationTest {

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void datasourceIsTheTestContainerNotTheDevDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            assertThat(url)
                    .doesNotContain("localhost:5432")
                    .doesNotContain("127.0.0.1:5432")
                    .isEqualTo(TestDatabase.container().getJdbcUrl());
        }
        assertThat(TestDatabase.container().getFirstMappedPort()).isNotEqualTo(5432);
    }

    @Test
    void cleanerEmptiesEveryTableButKeepsReferenceData() {
        jdbcTemplate.update("INSERT INTO app_user (sub, display_name) VALUES ('someone', 'Someone')");

        DatabaseCleaner.clean(jdbcTemplate);

        var tables = jdbcTemplate.queryForList(
                "SELECT tablename FROM pg_tables WHERE schemaname = 'public'", String.class);
        assertThat(tables).contains("app_user", "recipe", "ingredient");
        for (String table : tables) {
            Integer rows = jdbcTemplate.queryForObject("SELECT count(*) FROM public.\"" + table + "\"", Integer.class);
            if (DatabaseCleaner.REFERENCE_TABLES.contains(table)) {
                assertThat(rows).as(table).isPositive();
            } else {
                assertThat(rows).as(table).isZero();
            }
        }
    }
}
