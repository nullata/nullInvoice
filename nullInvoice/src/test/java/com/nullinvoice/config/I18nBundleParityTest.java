// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

/**
 * Guards i18n completeness for the status-history feature by reading the raw
 * property files from the classpath. MessageSource-based checks would silently
 * fall back to the default bundle and mask a missing translation.
 */
class I18nBundleParityTest {

    private static final List<String> BUNDLES = List.of(
            "messages.properties",
            "messages_bg.properties",
            "messages_de.properties",
            "messages_es.properties",
            "messages_it.properties",
            "messages_ru.properties",
            "messages_tr.properties");

    private static final List<String> NEW_KEYS = List.of(
            "invoice_details.mark_paid.confirm",
            "invoice_details.mark_paid.cancel",
            "invoice_details.mark_paid.comment_label",
            "invoice_details.history.title",
            "invoice_details.history.created_as_unpaid",
            "invoice_details.history.mark_paid");

    @Test
    void everyNewKeyIsPresentAndNonBlankInEveryBundle() throws IOException {
        for (String bundle : BUNDLES) {
            Properties props = new Properties();
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(bundle)) {
                assertThat(in).as("bundle %s on classpath", bundle).isNotNull();
                props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
            for (String key : NEW_KEYS) {
                String value = props.getProperty(key);
                assertThat(value)
                        .as("key %s in %s", key, bundle)
                        .isNotBlank();
            }
        }
    }

    @Test
    void allBundlesHaveExactlyTheSameKeySets() throws IOException {
        java.util.Set<String> reference = loadKeys(BUNDLES.get(0));
        assertThat(reference).isNotEmpty();
        for (String bundle : BUNDLES.subList(1, BUNDLES.size())) {
            assertThat(loadKeys(bundle))
                    .as("key set of %s matches default bundle", bundle)
                    .isEqualTo(reference);
        }
    }

    private java.util.Set<String> loadKeys(String bundle) throws IOException {
        Properties props = new Properties();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(bundle)) {
            assertThat(in).as("bundle %s on classpath", bundle).isNotNull();
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return props.stringPropertyNames();
    }
}
