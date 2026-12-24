package com.byrent.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ApplicationConfig {
    private static final Logger LOG = LoggerFactory.getLogger(ApplicationConfig.class);

    private static final String PROP_CONFIG_PATH = "app.config";
    private static final String ENV_CONFIG_PATH = "APP_CONFIG";
    private static final String KEY_ENVIRONMENT = "app.environment";
    private static final String KEY_APP_NAME = "app.name";
    private static final String KEY_APP_MODE = "app.mode";
    private static final String KEY_MAX_AVAILABLE_BICYCLES = "max.available.bicycles";
    private static final String KEY_MAX_RENTAL_HOURS = "max.rental.hours";
    private static final String KEY_LOGGING_LEVEL = "logging.level";
    private static final String DEFAULT_LOGGING_LEVEL = "INFO";

    private static final Set<String> ALLOWED_ENVS = Set.of("dev", "test");
    private static final Set<String> ALLOWED_MODES = Set.of("server", "batch");

    private final String environment;
    private final String appName;
    private final String mode;
    private final int maxAvailableBicycles;
    private final int maxRentalHours;
    private final String loggingLevel;

    private record ConfigValues(
            String environment,
            String appName,
            String mode,
            int maxAvailableBicycles,
            int maxRentalHours,
            String loggingLevel) {
    }

    private ApplicationConfig(ConfigValues values) {
        this.environment = values.environment();
        this.appName = values.appName();
        this.mode = values.mode();
        this.maxAvailableBicycles = values.maxAvailableBicycles();
        this.maxRentalHours = values.maxRentalHours();
        this.loggingLevel = values.loggingLevel();
    }

    public static ApplicationConfig loadFromSystem() {
        String path = System.getProperty(PROP_CONFIG_PATH);
        if (path == null || path.isBlank()) {
            path = System.getenv(ENV_CONFIG_PATH);
        }
        if (path == null || path.isBlank()) {
            LOG.error("Config path is not set (-D{} or {}).", PROP_CONFIG_PATH, ENV_CONFIG_PATH);
            throw new IllegalArgumentException("Config file path is not specified.");
        }
        return loadFromFile(path);
    }

    public static ApplicationConfig loadFromFile(String filePath) {
        Properties props = loadProperties(filePath);

        String env = requireAllowedValue(props, KEY_ENVIRONMENT, ALLOWED_ENVS);
        String appName = requireProperty(props, KEY_APP_NAME);
        String mode = requireAllowedValue(props, KEY_APP_MODE, ALLOWED_MODES);
        int maxBicycles = requirePositiveInt(props, KEY_MAX_AVAILABLE_BICYCLES);
        int maxHours = requirePositiveInt(props, KEY_MAX_RENTAL_HOURS);
        String logLevel = resolveLoggingLevel(props);

        LOG.info(
                "Konfiguratsiya uspeshno zagruzhena: env={}, mode={}, maxAvailableBicycles={}, "
                        + "maxRentalHours={}, loggingLevel={}",
                env,
                mode,
                maxBicycles,
                maxHours,
                logLevel);

        return new ApplicationConfig(
                new ConfigValues(env, appName, mode, maxBicycles, maxHours, logLevel));
    }

    private static Properties loadProperties(String filePath) {
        Properties props = new Properties();
        try (InputStream input = new FileInputStream(filePath)) {
            props.load(input);
        } catch (IOException e) {
            LOG.error("Failed to open config file: {}", filePath);
            throw new IllegalArgumentException(
                    "Config file not found or inaccessible: " + filePath, e);
        }
        return props;
    }

    private static String resolveLoggingLevel(Properties props) {
        String raw = props.getProperty(KEY_LOGGING_LEVEL);
        if (raw == null || raw.isBlank()) {
            return DEFAULT_LOGGING_LEVEL;
        }
        return raw.trim();
    }

    private static String requireAllowedValue(
            Properties props, String key, Set<String> allowedValues) {
        String value = requireProperty(props, key);
        if (!allowedValues.contains(value)) {
            LOG.error("Unsupported value for {}: {}", key, value);
            throw new IllegalArgumentException(
                    "Unsupported value for " + key + ": " + value + ". Allowed: " + allowedValues);
        }
        return value;
    }

    private static String requireProperty(Properties props, String key) {
        String value = props.getProperty(key);
        if (value == null || value.isBlank()) {
            LOG.error("Otsutstvuet obyazatelny parametr: {}", key);
            throw new IllegalArgumentException("Otsutstvuet obyazatelny parametr: " + key);
        }
        return value.trim();
    }

    private static int requirePositiveInt(Properties props, String key) {
        String raw = requireProperty(props, key);
        int value;
        try {
            value = Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            LOG.error("Parametr {} dolzhen byt chislom, polucheno: {}", key, raw);
            throw new IllegalArgumentException(
                    "Nekorrektnoe chislo dlya parametra " + key + ": " + raw, e);
        }
        if (value <= 0) {
            LOG.error("Parametr {} dolzhen byt > 0, polucheno: {}", key, value);
            throw new IllegalArgumentException(
                    "Parametr " + key + " dolzhen byt polozhitelnym, polucheno: " + value);
        }
        return value;
    }

    public String getEnvironment() {
        return environment;
    }

    public String getAppName() {
        return appName;
    }

    public String getMode() {
        return mode;
    }

    public int getMaxAvailableBicycles() {
        return maxAvailableBicycles;
    }

    public int getMaxRentalHours() {
        return maxRentalHours;
    }

    public String getLoggingLevel() {
        return loggingLevel;
    }
}
