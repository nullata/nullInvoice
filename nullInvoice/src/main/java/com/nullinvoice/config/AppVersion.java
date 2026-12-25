// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * The app version, from the repo's VERSION file that the build copies onto the
 * classpath. The footer reads it as a bean so that error pages have it too.
 */
@Slf4j
@Component("appVersion")
public class AppVersion {

    private final String value = read();

    /**
     * @return the version, or null if the build had no VERSION file
     */
    public String getValue() {
        return value;
    }

    private static String read() {
        try {
            String version = new ClassPathResource("VERSION").getContentAsString(StandardCharsets.UTF_8).trim();
            return version.isEmpty() ? null : version;
        } catch (IOException e) {
            log.warn("No VERSION file on the classpath, the footer won't show a version");
            return null;
        }
    }
}
