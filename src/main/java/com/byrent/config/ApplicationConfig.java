package com.byrent.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ApplicationConfig {

    private static final Logger LOG = LoggerFactory.getLogger(ApplicationConfig.class);

    private static final String CONFIG_PROPERTY = "app.config";
    private static final String CONFIG_ENV = "APP_CONFIG";
    private static final String SECRET_ENV = "BYRENT_PASS";
    private static final String SECRET_PROPERTY = "byrent.pass";
    private static final String DEFAULT_LOGGING_LEVEL = "INFO";
    private static final Set<String> ALLOWED_ENVIRONMENTS = Set.of("dev", "test");
    private static final List<String> REQUIRED_KEYS = List.of(
            "app.environment",
            "app.mode",
            "max.available.bicycles",
            "max.rental.hours"
    );

    private final ConfigValues values;

    private ApplicationConfig(ConfigValues values) {
        this.values = values;
    }

    public static ApplicationConfig loadFromSystem() {
        String configPath = System.getProperty(CONFIG_PROPERTY);
        if (configPath == null || configPath.isBlank()) {
            configPath = System.getenv(CONFIG_ENV);
        }
        if (configPath == null || configPath.isBlank()) {
            String message = "Ne ukazano imya fayla konfiguratsii ("
                    + CONFIG_PROPERTY + " / " + CONFIG_ENV + ")";
            LOG.error(message);
            throw new IllegalArgumentException(message);
        }
        return loadFromFile(configPath.trim());
    }

    public static ApplicationConfig loadFromFile(String filePath) {
        Objects.requireNonNull(filePath, "filePath must not be null");
        Properties props = readProperties(Path.of(filePath), filePath);
        validateRequiredKeys(props);

        String env = props.getProperty("app.environment").trim();
        if (!ALLOWED_ENVIRONMENTS.contains(env)) {
            String message = "Unsupported value for app.environment: " + env;
            LOG.error(message);
            throw new IllegalArgumentException(message);
        }

        ConfigValues parsed = buildValues(props, env);
        ApplicationConfig config = new ApplicationConfig(parsed);
        logLoadedConfig(parsed);
        return config;
    }

    private static Properties readProperties(Path path, String filePath) {
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            String message = "Fayl konfiguratsii ne nayden: " + filePath;
            LOG.error(message);
            throw new IllegalArgumentException(message);
        }
        Properties props = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            props.load(input);
        } catch (IOException e) {
            String message = "Oshibka chteniya fayla konfiguratsii: " + filePath;
            LOG.error(message, e);
            throw new IllegalStateException(message, e);
        }
        return props;
    }

    private static void validateRequiredKeys(Properties props) {
        for (String key : REQUIRED_KEYS) {
            String value = props.getProperty(key);
            if (value == null || value.isBlank()) {
                String message = "Otsutstvuet obyazatelny parametr: " + key;
                LOG.error(message);
                throw new IllegalArgumentException(message);
            }
        }
    }

    private static ConfigValues buildValues(Properties props, String env) {
        AppMeta meta = new AppMeta(env, props.getProperty("app.name", "byrent").trim());
        String rawLevel = props.getProperty("logging.level");
        String loggingLevel = (rawLevel == null || rawLevel.isBlank())
                ? DEFAULT_LOGGING_LEVEL
                : rawLevel.trim();
        RuntimeSettings runtime = new RuntimeSettings(
                props.getProperty("app.mode").trim(),
                loggingLevel
        );
        Limits limits = new Limits(
                parsePositiveInt(props, "max.available.bicycles"),
                parsePositiveInt(props, "max.rental.hours")
        );
        Secrets secrets = new Secrets(resolveSecretPassword());
        return new ConfigValues(meta, runtime, limits, secrets);
    }

    private static void logLoadedConfig(ConfigValues data) {
        LOG.info(
                "Konfiguratsiya uspeshno zagruzhena: env={}, mode={}, maxAvailableBicycles={}, "
                        + "maxRentalHours={}, loggingLevel={}, secretLoaded={}",
                data.meta.environment,
                data.runtime.mode,
                data.limits.maxAvailableBicycles,
                data.limits.maxRentalHours,
                data.runtime.loggingLevel,
                data.secrets.isLoaded()
        );
    }

    private static String resolveSecretPassword() {
        String envSecret = System.getenv(SECRET_ENV);
        if (envSecret != null && !envSecret.isBlank()) {
            return envSecret;
        }
        String propSecret = System.getProperty(SECRET_PROPERTY);
        if (propSecret != null && !propSecret.isBlank()) {
            return propSecret;
        }
        return null;
    }

    private static int parsePositiveInt(Properties props, String key) {
        String raw = props.getProperty(key).trim();
        int value;
        try {
            value = Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            String message = "Parametr " + key + " dolzhen byt tselim chislom, polucheno: " + raw;
            LOG.error(message, e);
            throw new IllegalArgumentException(message, e);
        }
        if (value <= 0) {
            String message = "Parametr " + key + " dolzhen byt > 0, polucheno: " + value;
            LOG.error(message);
            throw new IllegalArgumentException(message);
        }
        return value;
    }

    public String getEnvironment() {
        return values.meta.environment;
    }

    public String getAppName() {
        return values.meta.appName;
    }

    public String getMode() {
        return values.runtime.mode;
    }

    public int getMaxAvailableBicycles() {
        return values.limits.maxAvailableBicycles;
    }

    public int getMaxRentalHours() {
        return values.limits.maxRentalHours;
    }

    public String getLoggingLevel() {
        return values.runtime.loggingLevel;
    }

    public String getSecretPassword() {
        return values.secrets.password;
    }

    public boolean hasSecretPassword() {
        return values.secrets.isLoaded();
    }

    private static final class AppMeta {
        private final String environment;
        private final String appName;

        private AppMeta(String environment, String appName) {
            this.environment = environment;
            this.appName = appName;
        }
    }

    private static final class RuntimeSettings {
        private final String mode;
        private final String loggingLevel;

        private RuntimeSettings(String mode, String loggingLevel) {
            this.mode = mode;
            this.loggingLevel = loggingLevel;
        }
    }

    private static final class Limits {
        private final int maxAvailableBicycles;
        private final int maxRentalHours;

        private Limits(int maxAvailableBicycles, int maxRentalHours) {
            this.maxAvailableBicycles = maxAvailableBicycles;
            this.maxRentalHours = maxRentalHours;
        }
    }

    private static final class Secrets {
        private final String password;

        private Secrets(String password) {
            this.password = password;
        }

        private boolean isLoaded() {
            return password != null && !password.isBlank();
        }
    }

    private static final class ConfigValues {
        private final AppMeta meta;
        private final RuntimeSettings runtime;
        private final Limits limits;
        private final Secrets secrets;

        private ConfigValues(
                AppMeta meta,
                RuntimeSettings runtime,
                Limits limits,
                Secrets secrets) {
            this.meta = meta;
            this.runtime = runtime;
            this.limits = limits;
            this.secrets = secrets;
        }
    }
}
