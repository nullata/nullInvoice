// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.controller;

import com.nullinvoice.dto.GenerateInvoiceItemDto;
import com.nullinvoice.dto.GenerateInvoiceRequest;
import com.nullinvoice.dto.InvoicePartyDto;
import com.nullinvoice.dto.TemplateForm;
import com.nullinvoice.entity.Invoices;
import com.nullinvoice.entity.Parties;
import com.nullinvoice.service.InvoiceService;
import com.nullinvoice.service.InvoiceTemplateService;
import com.nullinvoice.service.PartyProfileService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.transaction.annotation.Transactional;

/**
 * View-level contract for the status history card and the mark-as-paid
 * confirmation dialog on the invoice details page. Asserts on stable element
 * ids, not translated label text.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class InvoiceDetailsHistoryViewTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private InvoiceTemplateService invoiceTemplateService;

    @Autowired
    private PartyProfileService partyProfileService;

    @Autowired
    private com.nullinvoice.repository.InvoiceStatusHistoryRepository historyRepository;

    private Invoices seedUnpaidInvoice(String supplierName) {
        invoiceTemplateService.saveTemplate(buildTemplateForm(supplierName + " Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto(supplierName));
        GenerateInvoiceRequest request = buildInvoiceRequest(supplier.getId(), "EUR");
        request.setDueDate(LocalDate.now().plusDays(7));
        return invoiceService.generateInvoice(request, true);
    }

    @Test
    void unpaidInvoice_showsHistoryCardWithDerivedCreatedRowAndNoRowsFromDb() throws Exception {
        Invoices unpaid = seedUnpaidInvoice("View Supplier A");

        String html = mockMvc.perform(get("/invoices/{invoiceNumber}", unpaid.getInvoiceNumber())
                        .param("supplierId", unpaid.getSupplierPartyId().getId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("id=\"status-history-card\"");
        assertThat(html).contains("id=\"status-history-created\"");
        // the row above keeps the card at the same distance as the other cards
        assertThat(html).containsPattern("id=\"invoice-summary-row\" class=\"[^\"]*\\bmb-6\\b");
        assertThat(html).doesNotContain("status-history-entry");
        assertThat(html).contains("id=\"markPaidModal\"");
        assertThat(html).contains("name=\"comment\"");
        assertThat(html).contains("maxlength=\"500\"");
    }

    @Test
    void paidInvoiceWithHistory_showsCardWithEntriesAndEscapesComments() throws Exception {
        Invoices unpaid = seedUnpaidInvoice("View Supplier B");
        invoiceService.markInvoiceIssued(unpaid.getInvoiceNumber(), unpaid.getSupplierPartyId().getId(), "<script>alert(1)</script>", "view-user");

        String html = mockMvc.perform(get("/invoices/{invoiceNumber}", unpaid.getInvoiceNumber())
                        .param("supplierId", unpaid.getSupplierPartyId().getId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("id=\"status-history-card\"");
        // the derived "created as unpaid" line stays, as the oldest entry
        assertThat(html).containsSubsequence("id=\"status-history-created\"", "status-history-entry");
        assertThat(html).doesNotContain("<script>alert(1)</script>");
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(html).contains("view-user");
        // the mark button must be gone once already paid
        assertThat(html).doesNotContain("id=\"markPaidButton\"");
    }

    @Test
    void paidInvoiceWithoutHistory_hidesHistoryCard() throws Exception {
        // generate directly as issued (no due date, no unpaid flag) -> no history at all
        invoiceTemplateService.saveTemplate(buildTemplateForm("View Supplier C Template", true));
        Parties supplier = partyProfileService.saveSupplierProfile(null, buildSupplierDto("View Supplier C"));
        GenerateInvoiceRequest request = buildInvoiceRequest(supplier.getId(), "EUR");
        Invoices issued = invoiceService.generateInvoice(request);

        String html = mockMvc.perform(get("/invoices/{invoiceNumber}", issued.getInvoiceNumber())
                        .param("supplierId", supplier.getId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).doesNotContain("id=\"status-history-card\"");
        assertThat(html).doesNotContain("id=\"markPaidModal\"");
    }

    @Test
    void historyEntryWithoutCommentOrActor_stillRendersRow() throws Exception {
        Invoices unpaid = seedUnpaidInvoice("View Supplier D");
        invoiceService.markInvoiceIssued(unpaid.getInvoiceNumber(), unpaid.getSupplierPartyId().getId(), null, null);

        String html = mockMvc.perform(get("/invoices/{invoiceNumber}", unpaid.getInvoiceNumber())
                        .param("supplierId", unpaid.getSupplierPartyId().getId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("id=\"status-history-card\"");
        // exactly one entry row, but no actor/comment elements for null values
        assertThat(countOccurrences(html, "status-history-entry")).isEqualTo(1);
        assertThat(html).doesNotContain("history-actor");
        assertThat(html).doesNotContain("history-comment");
    }

    private static int countOccurrences(String haystack, String needle) {
        int count = 0;
        int idx = 0;
        while ((idx = haystack.indexOf(needle, idx)) != -1) {
            count++;
            idx += needle.length();
        }
        return count;
    }

    @Test
    void markPaidForm_postsInvoiceOwnSupplierId_evenWithoutSupplierIdParamOrCookie() throws Exception {
        Invoices unpaid = seedUnpaidInvoice("View Supplier E");

        // No ?supplierId= param and no cookie: the model's supplierId is null,
        // but the form must still carry the invoice's own supplier so the mark
        // request stays on the number+supplier lock path.
        String html = mockMvc.perform(get("/invoices/{invoiceNumber}", unpaid.getInvoiceNumber()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("name=\"supplierId\" value=\"" + unpaid.getSupplierPartyId().getId() + "\"");
    }

    private GenerateInvoiceRequest buildInvoiceRequest(Long supplierId, String currencyCode) {
        GenerateInvoiceRequest request = new GenerateInvoiceRequest();
        request.setSupplierId(supplierId);
        request.setCurrencyCode(currencyCode);
        request.setClient(InvoicePartyDto.builder()
                .name("View Client")
                .addressLine1("1 Client Way")
                .city("Sofia")
                .country("BG")
                .build());
        GenerateInvoiceItemDto item = new GenerateInvoiceItemDto();
        item.setDescription("Consulting");
        item.setQuantity(new BigDecimal("1"));
        item.setUnitPrice(new BigDecimal("100.00"));
        item.setTaxRate(new BigDecimal("0.20"));
        request.setItems(List.of(item));
        return request;
    }

    private TemplateForm buildTemplateForm(String name, boolean isDefault) {
        TemplateForm form = new TemplateForm();
        form.setName(name);
        form.setHtml("<html><body>" + name + "</body></html>");
        form.setDefaultTemplate(isDefault);
        return form;
    }

    private com.nullinvoice.dto.PartyDto buildSupplierDto(String name) {
        com.nullinvoice.dto.PartyDto dto = new com.nullinvoice.dto.PartyDto();
        dto.setName(name);
        dto.setTaxId("BG555000111");
        dto.setAddressLine1("1 Supplier St");
        dto.setCity("Sofia");
        dto.setCountry("BG");
        return dto;
    }
}
