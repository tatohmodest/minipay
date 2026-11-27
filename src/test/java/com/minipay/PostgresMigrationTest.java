package com.minipay;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Production runs on PostgreSQL, tests usually on H2. This boots the WHOLE app against a real
 * PostgreSQL server (started from a binary, no Docker needed): Flyway runs every migration and
 * Hibernate validates every entity against the Postgres schema.
 */
@SpringBootTest
class PostgresMigrationTest {

    static final EmbeddedPostgres PG;

    static {
        try {
            PG = EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> PG.getJdbcUrl("postgres", "postgres"));
        r.add("spring.datasource.username", () -> "postgres");
        r.add("spring.datasource.password", () -> "postgres");
    }

    @AfterAll
    static void stop() throws IOException {
        PG.close();
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void allMigrationsApplyAndTheAppStartsOnPostgres() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true", Integer.class);
        assertThat(applied).isEqualTo(6);
        String db = jdbc.queryForObject("select version()", String.class);
        assertThat(db).startsWith("PostgreSQL");
        // Startup seeding worked on Postgres: settlement + revenue accounts and the admin exist
        assertThat(jdbc.queryForObject("select count(*) from accounts where type = 'REVENUE'", Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from app_users where role = 'ADMIN'", Integer.class)).isEqualTo(1);
    }
}
