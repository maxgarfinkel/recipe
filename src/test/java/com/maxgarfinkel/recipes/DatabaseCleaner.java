package com.maxgarfinkel.recipes;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Empties every table in the public schema and restarts every sequence, reading both from the catalog so new
 * tables and sequences are covered without a change here.
 * <p>
 * Kept: Flyway's history and reference tables whose rows come from migrations. A new migration that seeds a
 * table with data the app needs must add that table to {@link #REFERENCE_TABLES}.
 */
public final class DatabaseCleaner {

    static final Set<String> REFERENCE_TABLES = Set.of("flyway_schema_history", "unit");

    private DatabaseCleaner() {
    }

    public static void clean(JdbcTemplate jdbc) {
        List<String> tables = jdbc.queryForList(
                "SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename", String.class);
        String toTruncate = tables.stream()
                .filter(t -> !REFERENCE_TABLES.contains(t))
                .map(t -> "public.\"" + t + "\"")
                .collect(Collectors.joining(", "));
        if (!toTruncate.isEmpty()) {
            jdbc.execute("TRUNCATE TABLE " + toTruncate + " RESTART IDENTITY");
        }

        // Standalone sequences (Hibernate's <entity>_seq) aren't owned by a table, so RESTART IDENTITY misses them.
        List<String> sequences = jdbc.queryForList("""
                SELECT s.relname
                FROM pg_class s
                JOIN pg_namespace n ON n.oid = s.relnamespace AND n.nspname = 'public'
                LEFT JOIN pg_depend d ON d.objid = s.oid AND d.deptype IN ('a', 'i')
                LEFT JOIN pg_class t ON t.oid = d.refobjid
                WHERE s.relkind = 'S' AND (t.relname IS NULL OR NOT t.relname = ANY (?))
                ORDER BY s.relname
                """, String.class, (Object) REFERENCE_TABLES.toArray(String[]::new));
        for (String sequence : sequences) {
            jdbc.execute("ALTER SEQUENCE public.\"" + sequence + "\" RESTART");
        }
    }
}
