// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.config;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * theme.js turns the text of green buttons white in the light theme by looking
 * for btn-primary. A green button without it keeps black text.
 */
class PrimaryButtonThemeTest {

    private static final Pattern CLASS_ATTRIBUTE = Pattern.compile("class=\"([^\"]*)\"");

    @Test
    void everyGreenButtonHasTheThemeHook() throws Exception {
        List<String> missing = new ArrayList<>();
        int greenButtons = 0;
        for (Resource page : new PathMatchingResourcePatternResolver().getResources("classpath:/templates/**/*.html")) {
            Matcher matcher = CLASS_ATTRIBUTE.matcher(page.getContentAsString(StandardCharsets.UTF_8));
            while (matcher.find()) {
                List<String> classes = List.of(matcher.group(1).trim().split("\\s+"));
                if (classes.contains("bg-emerald-500") && classes.contains("text-zinc-900")) {
                    greenButtons++;
                    if (!classes.contains("btn-primary")) {
                        missing.add(page.getFilename());
                    }
                }
            }
        }
        assertThat(greenButtons).isPositive();
        assertThat(missing).isEmpty();
    }
}
