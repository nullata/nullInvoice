// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import tools.jackson.databind.ObjectMapper;
import com.nullinvoice.dto.GenerateInvoiceItemDto;
import com.nullinvoice.dto.GenerateInvoiceRequest;
import com.nullinvoice.dto.InvoicePartyDto;
import com.nullinvoice.dto.PartyDto;
import com.nullinvoice.dto.TemplateForm;
import com.nullinvoice.entity.Invoices;
import com.nullinvoice.entity.Parties;
import com.nullinvoice.repository.InvoiceRepository;
import com.nullinvoice.service.InvoiceService;
import com.nullinvoice.service.InvoiceTemplateService;
import com.nullinvoice.service.PartyProfileService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class InvoiceApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InvoiceTemplateService invoiceTemplateService;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private PartyProfileService partyProfileService;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Test
    void generateInvoice_withKnownSupplier_returnsInvoiceNumber() throws Exception {
        // ensure there is a default template and a valid supplier for invoice generation
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("API Supplier"));

        GenerateInvoiceRequest request = buildInvoiceRequest(supplier.getId(), "EUR");
        request.setDueDate(LocalDate.now().plusDays(14));

        // call the API and verify a successful response with an invoice number
        mockMvc.perform(post("/api/v1/invoices/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("issued"))
                .andExpect(jsonPath("$.message").value("invoice generated"))
                .andExpect(jsonPath("$.invoiceNumber").isNotEmpty());
        // confirm the invoice was persisted with rendered HTML
        List<Invoices> invoices = invoiceRepository.findAll();
        assertThat(invoices).hasSize(1);
        assertThat(invoices.get(0).getInvoiceHtml()).isNotBlank();
    }

    @Test
    void generateInvoice_withUnknownSupplier_returnsBadRequest() throws Exception {
        // seed a default template so only the supplier lookup fails
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));

        GenerateInvoiceRequest request = buildInvoiceRequest(9999L, "USD");

        // the API should reject a request referencing a non-existent supplier
        mockMvc.perform(post("/api/v1/invoices/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("supplier not found"));
    }

    @Test
    void generateInvoice_withInvalidCurrency_returnsBadRequest() throws Exception {
        // seed template and supplier, then submit an invalid currency code
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("API Supplier"));

        GenerateInvoiceRequest request = buildInvoiceRequest(supplier.getId(), "ZZZ");

        // the API should reject unknown currency codes with a clear message
        mockMvc.perform(post("/api/v1/invoices/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid currency_code: ZZZ"));
    }

    @Test
    void generateInvoice_withMissingClientDetails_returnsBadRequest() throws Exception {
        // seed template and supplier, then omit required client details
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("API Supplier"));

        GenerateInvoiceRequest request = new GenerateInvoiceRequest();
        request.setSupplierId(supplier.getId());
        request.setClient(InvoicePartyDto.builder().build());
        request.setItems(List.of(buildItemDto()));

        // the API should fail validation and explain the missing client info
        mockMvc.perform(post("/api/v1/invoices/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("client.id or client details")));
    }

    @Test
    void generateInvoice_withTemplateNameAlias_selectsThatTemplate() throws Exception {
        // seed a default template (should be ignored) and an alt template we want the API to pick
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));
        invoiceTemplateService.saveTemplate(buildTemplateForm("Alt Template", false));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("API Supplier"));

        // send raw JSON to exercise the snake_case @JsonAlias("template_name")
        String json = "{"
                + "\"supplier_id\":" + supplier.getId() + ","
                + "\"currency_code\":\"EUR\","
                + "\"template_name\":\"Alt Template\","
                + "\"client\":{\"name\":\"API Client\",\"addressLine1\":\"1 Client Way\",\"city\":\"Sofia\",\"country\":\"BG\"},"
                + "\"items\":[{\"description\":\"Consulting\",\"quantity\":1,\"unitPrice\":100.00,\"taxRate\":0.20}]"
                + "}";

        mockMvc.perform(post("/api/v1/invoices/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
                .andExpect(status().isOk());

        // confirm the persisted invoice used the alt template, not the supplier/global default
        List<Invoices> invoices = invoiceRepository.findAll();
        assertThat(invoices).hasSize(1);
        assertThat(invoices.get(0).getTemplateId().getName()).isEqualTo("Alt Template");
    }

    @ParameterizedTest
    @CsvSource({
        "issue_date, due_date, unit_price, tax_rate",
        "issueDate,  dueDate,  unitPrice,  taxRate"
    })
    void generateInvoice_acceptsDocumentedFieldNames(String issueDate, String dueDate, String unitPrice, String taxRate) throws Exception {
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("API Supplier"));

        String body = """
                {
                  "supplier_id": %d,
                  "%s": "2026-01-16",
                  "%s": "2026-01-30",
                  "client": {"name": "Client Co", "addressLine1": "123 Main St", "city": "Sofia", "country": "BG"},
                  "items": [{"description": "Service", "quantity": 1, "%s": 1000, "%s": 0.2}]
                }
                """.formatted(supplier.getId(), issueDate, dueDate, unitPrice, taxRate);

        mockMvc.perform(post("/api/v1/invoices/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issueDate").value("2026-01-16"));

        Invoices invoice = invoiceRepository.findAll().get(0);
        assertThat(invoice.getDueDate()).isNotNull();
        assertThat(invoice.getSubtotal()).isEqualByComparingTo("1000.00");
        assertThat(invoice.getTaxTotal()).isEqualByComparingTo("200.00");
    }

    @ParameterizedTest
    @CsvSource({
        // items as "count x price @ rate", then the expected subtotal, VAT and total
        "1x100.00@0.2, 100.00, 20.00, 120.00",
        "3x0.33@0.2, 0.99, 0.20, 1.19",
        "10x0.12@0.2, 1.20, 0.24, 1.44",
        "3x0.33@0.2 3x0.33@0.09, 1.98, 0.29, 2.27",
        "2x0.33@0.2 1x0.33@0.20, 0.99, 0.20, 1.19"
    })
    void generateInvoice_roundsVatOncePerRate(String lines, String subtotal, String tax, String total) throws Exception {
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("API Supplier"));
        StringBuilder items = new StringBuilder();
        for (String line : lines.split(" ")) {
            String[] parts = line.split("[x@]");
            for (int i = 0; i < Integer.parseInt(parts[0]); i++) {
                items.append(items.isEmpty() ? "" : ",").append("{\"description\":\"Item\",\"quantity\":1,\"unit_price\":")
                        .append(parts[1]).append(",\"tax_rate\":").append(parts[2]).append("}");
            }
        }

        mockMvc.perform(post("/api/v1/invoices/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "supplier_id": %d,
                          "client": {"name": "Client Co", "addressLine1": "123 Main St", "city": "Sofia", "country": "BG"},
                          "items": [%s]
                        }
                        """.formatted(supplier.getId(), items)))
                .andExpect(status().isOk());

        Invoices invoice = invoiceRepository.findAll().get(0);
        assertThat(invoice.getSubtotal()).isEqualByComparingTo(subtotal);
        assertThat(invoice.getTaxTotal()).isEqualByComparingTo(tax);
        assertThat(invoice.getTotal()).isEqualByComparingTo(total);
    }

    @Test
    void generateInvoice_withUnknownTemplateName_returnsBadRequest() throws Exception {
        // seed a default template so only the template lookup fails
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("API Supplier"));

        GenerateInvoiceRequest request = buildInvoiceRequest(supplier.getId(), "EUR");
        request.setTemplateName("Does Not Exist");

        // an unknown template name should surface as a 400 with the resolver's message
        mockMvc.perform(post("/api/v1/invoices/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("template not found: Does Not Exist"));
    }

    @Test
    void listInvoices_withStatusFilter_returnsOnlyUnpaid() throws Exception {
        // seed issued and unpaid invoices so the status filter can be verified
        invoiceTemplateService.saveTemplate(buildTemplateForm("Default API Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("API Supplier"));

        GenerateInvoiceRequest issuedRequest = buildInvoiceRequest(supplier.getId(), "EUR");
        invoiceService.generateInvoice(issuedRequest);

        GenerateInvoiceRequest unpaidRequest = buildInvoiceRequest(supplier.getId(), "EUR");
        unpaidRequest.setDueDate(LocalDate.now().plusDays(7));
        invoiceService.generateInvoice(unpaidRequest, true);

        mockMvc.perform(get("/api/v1/invoices")
                .param("status", "unpaid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("unpaid"));
    }

    @Test
    void listInvoices_withInvalidStatus_returnsBadRequest() throws Exception {
        // invalid status values should be rejected
        mockMvc.perform(get("/api/v1/invoices")
                .param("status", "unknown"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid status: unknown"));
    }

    private GenerateInvoiceRequest buildInvoiceRequest(Long supplierId, String currencyCode) {
        GenerateInvoiceRequest request = new GenerateInvoiceRequest();
        request.setSupplierId(supplierId);
        request.setCurrencyCode(currencyCode);
        request.setClient(InvoicePartyDto.builder()
                .name("API Client")
                .addressLine1("1 Client Way")
                .city("Sofia")
                .country("BG")
                .build());
        request.setItems(List.of(buildItemDto()));
        return request;
    }

    private GenerateInvoiceItemDto buildItemDto() {
        GenerateInvoiceItemDto item = new GenerateInvoiceItemDto();
        item.setDescription("Consulting");
        item.setQuantity(new BigDecimal("1"));
        item.setUnitPrice(new BigDecimal("100.00"));
        item.setTaxRate(new BigDecimal("0.20"));
        return item;
    }

    private TemplateForm buildTemplateForm(String name, boolean isDefault) {
        TemplateForm form = new TemplateForm();
        form.setName(name);
        form.setHtml("<html><body>" + name + "</body></html>");
        form.setDefaultTemplate(isDefault);
        return form;
    }

    private PartyDto buildSupplierDto(String name) {
        PartyDto dto = new PartyDto();
        dto.setName(name);
        dto.setTaxId("BG222333444");
        dto.setAddressLine1("1 Supplier St");
        dto.setCity("Sofia");
        dto.setCountry("BG");
        return dto;
    }
}
