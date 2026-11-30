package com.cazka.auth.shared.observability;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.core.ConsoleAppender;
import com.cazka.auth.support.TestRsaKeySupport;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class LogbackJsonToggleTest {

    @Nested
    @SpringBootTest(
            properties = {
                "cazka.logging.json.enabled=true",
                "management.otlp.metrics.export.enabled=false"
            })
    @DirtiesContext
    class WhenJsonLoggingEnabled {

        @DynamicPropertySource
        static void registerJwtKeys(DynamicPropertyRegistry registry) {
            registry.add("cazka.security.jwt.private-key", TestRsaKeySupport::sharedPrivateKeyPem);
            registry.add("cazka.security.jwt.public-key", TestRsaKeySupport::sharedPublicKeyPem);
        }

        @Test
        void shouldAttachJsonConsoleAppenderWithUtcPlus7TimestampsAndMdcAllowlist() {
            LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
            Logger root = context.getLogger(Logger.ROOT_LOGGER_NAME);
            assertThat(root.getAppender("JSON_CONSOLE")).isNotNull();
            assertThat(root.getAppender("CONSOLE")).isNull();

            @SuppressWarnings("unchecked")
            ConsoleAppender<ILoggingEvent> appender =
                    (ConsoleAppender<ILoggingEvent>) root.getAppender("JSON_CONSOLE");
            LoggingEvent event =
                    new LoggingEvent(
                            Logger.FQCN, root, Level.INFO, "timestamp and mdc check", null, null);
            event.setMDCPropertyMap(
                    Map.of(
                            "requestId", "req-logback-001",
                            "operation", "USER_LOGIN",
                            "httpStatus", "200",
                            "password", "SuperSecretShouldBeFiltered",
                            "refreshToken", "RawTokenShouldBeFiltered"));

            String encoded =
                    new String(appender.getEncoder().encode(event), StandardCharsets.UTF_8);
            assertThat(encoded)
                    .contains("+07:00")
                    .contains("\"service\":\"auth-service\"")
                    .contains("\"environment\":\"development\"")
                    .contains("\"requestId\":\"req-logback-001\"")
                    .contains("\"operation\":\"USER_LOGIN\"")
                    .contains("\"httpStatus\":\"200\"")
                    .doesNotContain("SuperSecretShouldBeFiltered")
                    .doesNotContain("RawTokenShouldBeFiltered");
        }
    }

    @Nested
    @SpringBootTest(
            properties = {
                "cazka.logging.json.enabled=false",
                "management.otlp.metrics.export.enabled=false"
            })
    @DirtiesContext
    class WhenJsonLoggingDisabled {

        @DynamicPropertySource
        static void registerJwtKeys(DynamicPropertyRegistry registry) {
            registry.add("cazka.security.jwt.private-key", TestRsaKeySupport::sharedPrivateKeyPem);
            registry.add("cazka.security.jwt.public-key", TestRsaKeySupport::sharedPublicKeyPem);
        }

        @Test
        void shouldAttachPlainConsoleAppenderWithUtcPlus7Timestamps() {
            LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
            Logger root = context.getLogger(Logger.ROOT_LOGGER_NAME);
            assertThat(root.getAppender("CONSOLE")).isNotNull();
            assertThat(root.getAppender("JSON_CONSOLE")).isNull();

            @SuppressWarnings("unchecked")
            ConsoleAppender<ILoggingEvent> appender =
                    (ConsoleAppender<ILoggingEvent>) root.getAppender("CONSOLE");
            LoggingEvent event =
                    new LoggingEvent(Logger.FQCN, root, Level.INFO, "timestamp check", null, null);
            String encoded =
                    new String(appender.getEncoder().encode(event), StandardCharsets.UTF_8);
            assertThat(encoded).contains("+07:00");
        }
    }
}
