// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.service;

import com.nullinvoice.dto.GenerateInvoiceItemDto;
import com.nullinvoice.dto.GenerateInvoiceRequest;
import com.nullinvoice.dto.InvoicePartyDto;
import com.nullinvoice.dto.PartyDto;
import com.nullinvoice.dto.TemplateForm;
import com.nullinvoice.entity.Invoices;
import com.nullinvoice.repository.InvoiceRepository;
import com.nullinvoice.repository.PartyProfileRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Editing a supplier while one of its invoices is being generated must not put
 * the invoice counter back, which would block every later invoice.
 *
 * Uses H2 unless TEST_DB_URL points to another empty, disposable database.
 */
@SpringBootTest(properties =
        "spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:nullinvoice_supplier_edit;MODE=MariaDB;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000}")
@ActiveProfiles("test")
class SupplierEditDuringGenerationTest {

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private InvoiceTemplateService templates;

    @Autowired
    private PartyProfileService parties;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private PartyProfileRepository partyRepository;

    @Autowired
    private PlatformTransactionManager txManager;

    @Test
    void savingTheSupplier_keepsTheCounter() throws Exception {
        Long id = supplierWithOneInvoice("Save");
        long number = generateWhile(id, () -> parties.saveSupplierProfile(id, supplier("Save")));
        assertNumberingContinuesAfter(id, number);
    }

    @Test
    void settingTheDefaultTemplate_keepsTheCounter() throws Exception {
        Long id = supplierWithOneInvoice("Default template");
        long number = generateWhile(id, () -> parties.setSupplierDefaultTemplate(id, (Long) null));
        assertNumberingContinuesAfter(id, number);
    }

    @Test
    void deletingTheSupplier_keepsTheCounter() throws Exception {
        Long id = supplierWithOneInvoice("Delete");
        long number = generateWhile(id, () -> parties.deleteSupplier(id));
        assertThat(partyRepository.findById(id).orElseThrow().getLastInvoiceNumber()).isEqualTo(number);
    }

    private void assertNumberingContinuesAfter(Long id, long number) {
        assertThat(partyRepository.findById(id).orElseThrow().getLastInvoiceNumber()).isEqualTo(number);
        assertThat(invoiceService.generateInvoice(request(id, "0.2")).getInvoiceNumberInt()).isEqualTo(number + 1);
    }

    private Long supplierWithOneInvoice(String name) {
        if (!templates.hasDefaultTemplate()) {
            templates.saveTemplate(template("Main", "<html><body>x</body></html>", true));
        }
        Long id = parties.saveSupplierProfile(null, supplier(name)).getId();
        invoiceService.generateInvoice(request(id, "0.2"));
        return id;
    }

    /** Runs the edit while an invoice is generated but not yet committed, and returns that invoice number. */
    private long generateWhile(Long supplierId, Runnable edit) throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> running = new AtomicReference<>();
        try {
            Long number = new TransactionTemplate(txManager).execute(status -> {
                Invoices invoice = invoiceService.generateInvoice(request(supplierId, "0.2"));
                invoiceRepository.flush();
                running.set(pool.submit(edit));
                // the edit has to wait for the supplier row that generation holds
                assertThatThrownBy(() -> running.get().get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                return invoice.getInvoiceNumberInt();
            });
            running.get().get(10, TimeUnit.SECONDS);
            return number;
        } finally {
            pool.shutdownNow();
        }
    }

    static GenerateInvoiceRequest request(Long supplierId, String taxRate) {
        GenerateInvoiceItemDto item = new GenerateInvoiceItemDto();
        item.setDescription("Item");
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal("1000.00"));
        item.setTaxRate(new BigDecimal(taxRate));
        GenerateInvoiceRequest request = new GenerateInvoiceRequest();
        request.setSupplierId(supplierId);
        request.setClient(InvoicePartyDto.builder().name("Client").addressLine1("2 St").city("Sofia").country("BG").build());
        request.setItems(List.of(item));
        return request;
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
