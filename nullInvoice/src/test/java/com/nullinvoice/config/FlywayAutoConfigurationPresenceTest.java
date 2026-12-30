// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.config;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Characterization test for the Boot 4 migration (issue #1): Flyway's
 * auto-configuration must remain on the classpath and back a real Flyway bean.
 * Boot 3.x keeps it in spring-boot-autoconfigure; Boot 4 moves it to a
 * separate spring-boot-flyway module that we must depend on explicitly.
 * A silent loss would leave fresh installs with zero tables while tests
 * (Flyway disabled) and existing databases stay green — so this test resolves
 * the auto-configuration by name from either location and fails if neither
 * is present.
 */
class FlywayAutoConfigurationPresenceTest {

    private static final String[] CANDIDATE_CLASSES = {
        // Boot <= 3.x
        "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration",
        // Boot 4.x (spring-boot-flyway module)
        "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
    };

    @Test
    @SuppressWarnings("unchecked")
    void flywayAutoConfigurationIsOnTheClasspathAndProvidesAFlywayBean() {
        Class<? extends AutoConfiguration> autoConfig = null;
        for (String candidate : CANDIDATE_CLASSES) {
            try {
                autoConfig = (Class<? extends AutoConfiguration>) Class.forName(candidate);
                break;
            } catch (ClassNotFoundException ignored) {
                // try the next known location
            }
        }
        assertThat(autoConfig)
                .as("Flyway auto-configuration missing: fresh installs would get no tables")
                .isNotNull();

        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.h2.Driver");
        dataSource.setUrl("jdbc:h2:mem:flyway-presence;MODE=MariaDB;DB_CLOSE_DELAY=-1");
        dataSource.setUsername("sa");

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(autoConfig))
                .withBean(javax.sql.DataSource.class, () -> dataSource)
                // point at a real but empty location so no MariaDB SQL runs against H2
                .withPropertyValues("spring.flyway.locations=classpath:db/empty")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasSingleBean(Flyway.class);
                });
    }
}
