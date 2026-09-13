package com.shadiwaley.server.security;

import com.shadiwaley.server.employee.domain.EmployeeRole;
import com.shadiwaley.server.employee.infrastructure.entity.EmployeeAccount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.env.StandardEnvironment;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class SecureDefaultsTest {
    private static final String TEST_SECRET = "test-only-signing-secret-with-at-least-64-bytes-for-configuration-tests";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(context -> {
                // Exercise checked-in defaults independently of the developer's environment.
                context.getEnvironment().getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                context.getEnvironment().getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                new ConfigDataApplicationContextInitializer().initialize(context);
            })
            .withUserConfiguration(TestConfig.class);

    @Configuration(proxyBeanMethods = false)
    @Import(JwtService.class)
    static class TestConfig {
        @Bean
        static PropertySourcesPlaceholderConfigurer placeholders() {
            return new PropertySourcesPlaceholderConfigurer();
        }

        @Bean
        String databasePassword(@Value("${spring.datasource.password}") String password) {
            return password;
        }
    }

    @Test
    void defaultsRequireExternalJwtSecret() {
        contextRunner.withPropertyValues("DB_PASSWORD=test-database-password").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("JWT_SECRET");
        });
    }

    @Test
    void defaultsRequireExternalDatabasePassword() {
        contextRunner.withPropertyValues("JWT_SECRET=" + TEST_SECRET).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining("DB_PASSWORD");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "short-key"})
    void invalidJwtKeysFailAtStartup(String secret) {
        contextRunner.withPropertyValues("DB_PASSWORD=test-database-password", "JWT_SECRET=" + secret)
                .run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"default", "prod"})
    void productionDefaultsDisableBootstrapAndOtpDisclosure(String profile) {
        contextRunner.withPropertyValues("spring.profiles.active=" + profile,
                "DB_PASSWORD=test-database-password", "JWT_SECRET=" + TEST_SECRET).run(context -> {
            assertThat(context).hasNotFailed();
            var environment = context.getEnvironment();
            assertThat(environment.getProperty("app.otp.return-otp-in-response", Boolean.class)).isFalse();
            assertThat(environment.getProperty("app.bootstrap.super-admin.enabled", Boolean.class)).isFalse();
            assertThat(environment.getProperty("app.bootstrap.super-admin.email")).isEmpty();
            assertThat(environment.getProperty("app.bootstrap.super-admin.password")).isEmpty();
            assertThat(context.getBean("databasePassword")).isEqualTo("test-database-password");

            EmployeeAccount employee = new EmployeeAccount();
            employee.setId(UUID.randomUUID());
            employee.setEmail("test@example.com");
            employee.setRole(EmployeeRole.ADMIN);
            JwtService jwt = context.getBean(JwtService.class);
            String token = jwt.generateEmployeeAccessToken(employee);
            assertThat(jwt.isTokenValid(token)).isTrue();
            assertThat(jwt.extractUserId(token)).isEqualTo(employee.getId());
            assertThat(jwt.extractRole(token)).isEqualTo("ADMIN");
        });
    }

    @Test
    void explicitLocalProfileWorksWithoutSecretsButDoesNotEnableBootstrap() {
        contextRunner.withPropertyValues("spring.profiles.active=local").run(context -> {
            assertThat(context).hasNotFailed();
            var environment = context.getEnvironment();
            assertThat(environment.getProperty("app.otp.return-otp-in-response", Boolean.class)).isTrue();
            assertThat(environment.getProperty("app.bootstrap.super-admin.enabled", Boolean.class)).isFalse();
            assertThat(environment.getProperty("app.bootstrap.super-admin.password")).isEmpty();
            assertThat(context.getBean("databasePassword")).isEqualTo("postgres");
            EmployeeAccount employee = new EmployeeAccount();
            employee.setId(UUID.randomUUID());
            employee.setEmail("local@example.com");
            employee.setRole(EmployeeRole.ADMIN);
            JwtService jwt = context.getBean(JwtService.class);
            String token = jwt.generateEmployeeAccessToken(employee);
            assertThat(jwt.isTokenValid(token)).isTrue();
            assertThat(jwt.extractUserId(token)).isEqualTo(employee.getId());
        });
    }

    @Test
    void explicitEnvironmentValuesOverrideLocalDefaultsAndConfigureBootstrap() {
        contextRunner.withPropertyValues("spring.profiles.active=local", "JWT_SECRET=" + TEST_SECRET,
                "DB_PASSWORD=custom-database-password", "BOOTSTRAP_SUPER_ADMIN_ENABLED=true",
                "BOOTSTRAP_SUPER_ADMIN_EMAIL=chosen@example.com", "BOOTSTRAP_SUPER_ADMIN_PASSWORD=chosen-password")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var environment = context.getEnvironment();
                    assertThat(environment.getProperty("app.jwt.secret")).isEqualTo(TEST_SECRET);
                    assertThat(context.getBean("databasePassword")).isEqualTo("custom-database-password");
                    assertThat(environment.getProperty("app.bootstrap.super-admin.enabled", Boolean.class)).isTrue();
                    assertThat(environment.getProperty("app.bootstrap.super-admin.email")).isEqualTo("chosen@example.com");
                    assertThat(environment.getProperty("app.bootstrap.super-admin.password")).isEqualTo("chosen-password");
                });
    }
}
