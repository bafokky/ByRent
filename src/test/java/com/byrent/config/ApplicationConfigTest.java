package com.byrent.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApplicationConfigTest {

    @TempDir
    private Path tempDir;

    private Path writeConfig(String fileName, String content) throws IOException {
        Path file = tempDir.resolve(fileName);
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    @Test
    void shouldLoadValidConfig() throws IOException {
        String content = """
                app.environment=dev
                app.name=byrent
                app.mode=server
                max.available.bicycles=5
                max.rental.hours=24
                logging.level=DEBUG
                """;
        Path file = writeConfig("valid.properties", content);

        ApplicationConfig config = ApplicationConfig.loadFromFile(file.toString());

        assertEquals("dev", config.getEnvironment());
        assertEquals("byrent", config.getAppName());
        assertEquals("server", config.getMode());
        assertEquals(5, config.getMaxAvailableBicycles());
        assertEquals(24, config.getMaxRentalHours());
        assertEquals("DEBUG", config.getLoggingLevel());
    }

    @Test
    void shouldUseDefaultLoggingLevelWhenOptionalParameterMissing() throws IOException {
        String content = """
                app.environment=test
                app.name=byrent
                app.mode=batch
                max.available.bicycles=2
                max.rental.hours=8
                """;
        Path file = writeConfig("default-log.properties", content);

        ApplicationConfig config = ApplicationConfig.loadFromFile(file.toString());

        assertEquals("INFO", config.getLoggingLevel());
        assertEquals("test", config.getEnvironment());
        assertEquals("batch", config.getMode());
    }

    @Test
    void shouldFailWhenRequiredParameterMissing() throws IOException {
        String content = """
                app.environment=dev
                app.name=byrent
                max.available.bicycles=5
                max.rental.hours=24
                """;
        Path file = writeConfig("missing-mode.properties", content);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> ApplicationConfig.loadFromFile(file.toString()));

        assertTrue(ex.getMessage().contains("app.mode"));
    }

    @Test
    void shouldFailWhenNumericParameterIsText() throws IOException {
        String content = """
                app.environment=dev
                app.name=byrent
                app.mode=server
                max.available.bicycles=5
                max.rental.hours=text
                """;
        Path file = writeConfig("bad-number.properties", content);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> ApplicationConfig.loadFromFile(file.toString()));

        assertTrue(ex.getMessage().contains("max.rental.hours"));
        assertTrue(ex.getMessage().contains("text"));
    }

    @Test
    void shouldFailWhenNumericParameterIsNotPositive() throws IOException {
        String content = """
                app.environment=dev
                app.name=byrent
                app.mode=server
                max.available.bicycles=0
                max.rental.hours=24
                """;
        Path file = writeConfig("zero-limit.properties", content);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> ApplicationConfig.loadFromFile(file.toString()));

        assertTrue(ex.getMessage().contains("max.available.bicycles"));
    }

    @Test
    void shouldFailWhenEnvironmentUnsupported() throws IOException {
        String content = """
                app.environment=prod
                app.name=byrent
                app.mode=server
                max.available.bicycles=5
                max.rental.hours=24
                """;
        Path file = writeConfig("bad-env.properties", content);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> ApplicationConfig.loadFromFile(file.toString()));

        assertTrue(ex.getMessage().contains("app.environment"));
        assertTrue(ex.getMessage().contains("prod"));
    }

    @Test
    void shouldFailWhenConfigFileDoesNotExist() {
        Path missingFile = tempDir.resolve("does-not-exist.properties");

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> ApplicationConfig.loadFromFile(missingFile.toString()));

        assertTrue(ex.getMessage().contains("not found"));
    }
}
