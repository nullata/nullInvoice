// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.service;

import com.nullinvoice.dto.GenerateInvoiceRequest;
import com.nullinvoice.entity.InvoiceRequest;
import com.nullinvoice.entity.Invoices;
import com.nullinvoice.repository.InvoiceRepository;
import com.nullinvoice.repository.InvoiceRequestRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Compatibility tripwire for the Boot 4 / Jackson 3 migration (issue #1).
 *
 * The payload below is a LITERAL string exactly as Boot 3.5's Jackson 2
 * writes queued requests: camelCase properties, @JsonFormat dates as
 * "yyyy-MM-dd", nulls included, inline client object, Cyrillic text and
 * decimal quantities. Real rows with this shape exist in production
 * invoice_requests tables, so the new stack must still deserialize them.
 *
 * Known Jackson 2→3 default change this guards: creator visibility goes
 * from ANY to PUBLIC_ONLY, and @Data @Builder DTOs like InvoicePartyDto
 * only expose a package-private constructor. If that regression exists,
 * this test fails on the Boot 4 bump. Do not "fix" the test by rewriting
 * the payload to Jackson 3 output — the point is that old payloads load.
 */
class QueuePayloadCompatibilityTest {

    // verbatim Boot 3.5 / Jackson 2 serialization of a GenerateInvoiceRequest
    private static final String BOOT3_PAYLOAD = "{"
            + "\"responseType\":\"number\","
            + "\"issueDate\":\"2026-01-16\","
            + "\"dueDate\":\"2026-01-30\","
            + "\"supplierId\":7,"
            + "\"templateId\":42,"
            + "\"templateName\":\"Модерен БГ\","
            + "\"client\":{"
            + "  \"id\":null,"
            + "  \"name\":\"Клиент ООД\","
            + "  \"taxId\":\"123456789\","
            + "  \"vatId\":\"BG123456789\","
            + "  \"addressLine1\":\"18 Vitosha Blvd\","
            + "  \"addressLine2\":null,"
            + "  \"city\":\"София\","
            + "  \"region\":null,"
            + "  \"postalCode\":\"1000\","
            + "  \"country\":\"BG\","
            + "  \"email\":\"billing@acme.bg\","
            + "  \"phone\":null"
            + "},"
            + "\"items\":[{"
            + "  \"description\":\"Консултантска услуга\","
            + "  \"quantity\":2.5,"
            + "  \"unitPrice\":10.00,"
            + "  \"discount\":0.00,"
            + "  \"taxRate\":0.20"
            + "}],"
            + "\"currencyCode\":\"BGN\","
            + "\"notes\":\"Бележка #1\""
            + "}";

    @Test
    void boot3QueuedPayload_deserializesWithProductionDefaults() throws Exception {
        // Jackson 3's default mapper: Boot 4 configures essentially this
        ObjectMapper mapper = JsonMapper.builder().build();

        InvoiceRequestRepository requestRepository = mock(InvoiceRequestRepository.class);
        InvoiceRepository invoiceRepository = mock(InvoiceRepository.class);
        InvoiceService invoiceService = mock(InvoiceService.class);

        InvoiceRequest row = new InvoiceRequest();
        row.setId(500L);
        row.setStatus(InvoiceRequest.STATUS_PENDING);
        row.setSupplierId(7L);
        row.setRequestPayload(BOOT3_PAYLOAD);
        row.setAttempts(0);
        row.setMaxAttempts(3);

        when(requestRepository.findByIdForUpdate(500L)).thenReturn(Optional.of(row));
        when(invoiceRepository.findByRequestId(500L)).thenReturn(Optional.empty());
        Invoices saved = new Invoices();
        saved.setId(900L);
        when(invoiceService.generateInvoice(any(GenerateInvoiceRequest.class), eq(500L))).thenReturn(saved);

        InvoiceQueueProcessor processor =
                new InvoiceQueueProcessor(requestRepository, invoiceRepository, invoiceService, mapper);
        processor.processOne(500L);

        ArgumentCaptor<GenerateInvoiceRequest> captor = ArgumentCaptor.forClass(GenerateInvoiceRequest.class);
        verify(invoiceService).generateInvoice(captor.capture(), eq(500L));
        GenerateInvoiceRequest req = captor.getValue();

        assertThat(req.getResponseType()).isEqualTo("number");
        assertThat(req.getIssueDate()).isEqualTo(LocalDate.of(2026, 1, 16));
        assertThat(req.getDueDate()).isEqualTo(LocalDate.of(2026, 1, 30));
        assertThat(req.getSupplierId()).isEqualTo(7L);
        assertThat(req.getTemplateId()).isEqualTo(42L);
        assertThat(req.getTemplateName()).isEqualTo("Модерен БГ");
        assertThat(req.getCurrencyCode()).isEqualTo("BGN");
        assertThat(req.getNotes()).isEqualTo("Бележка #1");

        assertThat(req.getClient()).isNotNull();
        assertThat(req.getClient().getName()).isEqualTo("Клиент ООД");
        assertThat(req.getClient().getCity()).isEqualTo("София");
        assertThat(req.getClient().getVatId()).isEqualTo("BG123456789");
        assertThat(req.getClient().getPostalCode()).isEqualTo("1000");
        assertThat(req.getClient().getEmail()).isEqualTo("billing@acme.bg");

        assertThat(req.getItems()).hasSize(1);
        assertThat(req.getItems().get(0).getDescription()).isEqualTo("Консултантска услуга");
        assertThat(req.getItems().get(0).getQuantity()).isEqualByComparingTo(new BigDecimal("2.5"));
        assertThat(req.getItems().get(0).getUnitPrice()).isEqualByComparingTo(new BigDecimal("10.00"));
        assertThat(req.getItems().get(0).getTaxRate()).isEqualByComparingTo(new BigDecimal("0.20"));
    }
}
