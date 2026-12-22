package com.utilities;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Properties;

public class ConfigurationReader {

    private static final Properties properties = new Properties();

    static {
        // Baseline swallowed this exception (printStackTrace) and every later getProperty() threw a
        // NullPointerException far away from the cause. A missing/unreadable file now fails fast with its path.
        String path = System.getProperty("gf.config", "config.properties");
        try (FileInputStream input = new FileInputStream(path)) {
            properties.load(input);
        } catch (IOException e) {
            throw new ExceptionInInitializerError("Cannot read configuration file '" + path + "': " + e.getMessage());
        }
    }

    /**
     * Retrieves the value of the specified property from the loaded properties.
     * This method is used to access configuration values stored in a properties file.
     * A JVM system property with the same key overrides the file (e.g. -Denv1=https://example.test/),
     * which keeps every existing default unchanged.
     *
     * @param keyName The name of the property whose value is to be retrieved.
     * @return The value of the specified property or null if the property is not found.
     */
    public static String getProperty(String keyName) {
        String override = System.getProperty(keyName);
        return override != null ? override : properties.getProperty(keyName);
    }

}
