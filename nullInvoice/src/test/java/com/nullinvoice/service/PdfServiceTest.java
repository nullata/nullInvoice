// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.service;

import static org.assertj.core.api.Assertions.assertThat;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

/**
 * Characterization test for the Boot 4 / Java 25 migration (issue #1):
 * PdfService renders real Cyrillic through OpenHTMLToPDF/PDFBox 2.x and the
 * DejaVu font actually ends up embedded and extractable. There is no other
 * coverage of PDF output anywhere — this is the gate that PDFBox 2.x still
 * works once the runtime JDK moves to 25.
 */
class PdfServiceTest {

    private static final String CYRILLIC_HEADLINE = "Фактура № 12/2026";
    private static final String CYRILLIC_CLIENT = "Клиент ООД «Ромб»";

    @Test
    void renderPdf_cyrillicContent_isExtractableAndUsesEmbeddedDejaVu() throws Exception {
        String html = "<!DOCTYPE html><html><head><style>"
                + "body { font-family: 'DejaVu Sans', sans-serif; }"
                + "</style></head><body>"
                + "<h1>" + CYRILLIC_HEADLINE + "</h1>"
                + "<p>" + CYRILLIC_CLIENT + "</p>"
                + "</body></html>";

        byte[] pdf = new PdfService().renderPdf(html);
        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 5, java.nio.charset.StandardCharsets.ISO_8859_1))
                .isEqualTo("%PDF-");

        try (PDDocument doc = PDDocument.load(pdf)) {
            assertThat(doc.getNumberOfPages()).isGreaterThanOrEqualTo(1);

            String text = new PDFTextStripper().getText(doc);
            assertThat(text).contains("Фактура");
            assertThat(text).contains("Клиент ООД");

            boolean embeddedDejaVu = false;
            for (PDPage page : doc.getPages()) {
                PDResources resources = page.getResources();
                for (COSName fontName : resources.getFontNames()) {
                    PDFont font = resources.getFont(fontName);
                    if (font == null) {
                        continue;
                    }
                    // subset embedding prefixes the base name, e.g. "AAAAAA+DejaVuSans"
                    if (font.getName().contains("DejaVu")
                            && font.getFontDescriptor() != null
                            && font.getFontDescriptor().getFontFile2() != null) {
                        embeddedDejaVu = true;
                    }
                }
            }
            assertThat(embeddedDejaVu)
                    .as("a DejaVu font must be embedded for Cyrillic PDF output")
                    .isTrue();
        }
    }
}
