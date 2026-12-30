// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import com.nullinvoice.dto.PartyDto;
import com.nullinvoice.dto.TemplateForm;
import com.nullinvoice.repository.InvoiceRepository;
import com.nullinvoice.service.AuthenticationService;
import com.nullinvoice.service.InvoiceTemplateService;
import com.nullinvoice.service.PartyProfileService;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** A failed generate request creates no invoice, and a broken invoice does not break the ZIP export. Uses a real server and an API key. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:nullinvoice_failed_invoice;MODE=MariaDB;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "nullinvoice.queue.enabled=false"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FailedInvoiceTest {

    private static final String GOOD = "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>{{notesSection}}</body></html>";
    private static final String BROKEN = "<html><body><p>not closed</body></html>";

    @LocalServerPort
    private int port;

    @Autowired
    private AuthenticationService authenticationService;

    @Autowired
    private InvoiceTemplateService templates;

    @Autowired
    private PartyProfileService parties;

    @Autowired
    private InvoiceRepository invoiceRepository;

    private String apiKey;
    private Long supplierId;

    @BeforeAll
    void setUp() {
        authenticationService.createInitialAdmin("admin", "test-password", null);
        apiKey = authenticationService.generateApiKey("test").getApiKey();
        templates.saveTemplate(template("Main", GOOD, true));
        templates.saveTemplate(template("Broken", BROKEN, false));
        supplierId = parties.saveSupplierProfile(null, supplier("Failures")).getId();
    }

    @Test
    void validPdfRequest_createsOneInvoice() throws Exception {
        long before = invoiceRepository.count();
        assertThat(generate("\"response_type\":\"pdf\"").statusCode()).isEqualTo(200);
        assertThat(invoiceRepository.count()).isEqualTo(before + 1);
    }

    @Test
    void invalidResponseType_createsNoInvoice() throws Exception {
        long before = invoiceRepository.count();
        assertThat(generate("\"response_type\":\"xml\"").statusCode()).isEqualTo(400);
        assertThat(invoiceRepository.count()).isEqualTo(before);
    }

    @Test
    void failedPdf_createsNoInvoice() throws Exception {
        long before = invoiceRepository.count();
        assertThat(generate("\"response_type\":\"pdf\",\"template_name\":\"Broken\"").statusCode()).isEqualTo(500);
        assertThat(invoiceRepository.count()).isEqualTo(before);
    }

    @Test
    void failedRequests_useNoInvoiceNumber() throws Exception {
        long before = nextNumber();
        generate("\"response_type\":\"xml\"");
        generate("\"response_type\":\"pdf\",\"template_name\":\"Broken\"");
        assertThat(nextNumber()).isEqualTo(before + 1);
    }

    @Test
    void controlCharacterInNotes_stillGivesAPdf() throws Exception {
        assertThat(generate("\"response_type\":\"pdf\",\"notes\":\"a\\u000bb\"").statusCode()).isEqualTo(200);
    }

    @Test
    void zipExport_skipsAnInvoiceThatCannotBeRendered() throws Exception {
        Long id = parties.saveSupplierProfile(null, supplier("Zip")).getId();
        String first = generate(id, "\"response_type\":\"pdf\"").headers().firstValue("X-Invoice-Number").orElseThrow();
        assertThat(generate(id, "\"template_name\":\"Broken\"").statusCode()).isEqualTo(200);
        String last = generate(id, "\"response_type\":\"pdf\"").headers().firstValue("X-Invoice-Number").orElseThrow();

        byte[] body = HttpClient.newHttpClient().send(call("/api/v1/invoices/export/zip?supplierId=" + id).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray()).body();

        Map<String, String> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(body))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.ISO_8859_1));
            }
        }
        String broken = String.format("%0" + first.length() + "d", Long.parseLong(first) + 1);
        assertThat(files).containsOnlyKeys("Zip_" + first + ".pdf", "Zip_" + last + ".pdf", "_export_errors.txt");
        assertThat(files.get("_export_errors.txt")).contains("Invoice: " + broken).doesNotContain("Invoice: " + first, "Invoice: " + last);
    }

    private long nextNumber() throws Exception {
        return Long.parseLong(generate("\"response_type\":\"pdf\"").headers().firstValue("X-Invoice-Number").orElseThrow());
    }

    private HttpResponse<byte[]> generate(String extra) throws Exception {
        return generate(supplierId, extra);
    }

    private HttpResponse<byte[]> generate(Long supplier, String extra) throws Exception {
        String body = "{\"supplier_id\":" + supplier + "," + extra + ",\"client\":{\"name\":\"C\",\"addressLine1\":\"a\",\"city\":\"b\",\"country\":\"c\"},"
                + "\"items\":[{\"description\":\"x\",\"quantity\":1,\"unitPrice\":10}]}";
        return HttpClient.newHttpClient().send(call("/api/v1/invoices/generate").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private HttpRequest.Builder call(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Authorization", "Bearer " + apiKey);
    }

    static PartyDto supplier(String name) {
        PartyDto dto = new PartyDto();
        dto.setName(name);
        dto.setAddressLine1("1 St");
        dto.setCity("Sofia");
        dto.setCountry("BG");
        return dto;
    }

    static TemplateForm template(String name, String html, boolean isDefault) {
        TemplateForm form = new TemplateForm();
        form.setName(name);
        form.setHtml(html);
        form.setDefaultTemplate(isDefault);
        return form;
    }
}
