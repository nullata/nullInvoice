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
import com.nullinvoice.entity.Parties;
import com.nullinvoice.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Characterization test for the Boot 4 migration (issue #1): the pessimistic
 * supplier-row lock behind invoice numbering must keep two concurrent
 * generateInvoice calls from producing duplicate numbers. Hibernate 6→7 is a
 * major bump under the JPA layer this lock relies on; today's only
 * pessimistic-lock concurrency test covers mark-as-paid, not generation, so
 * this fills the gap.
 *
 * Not @Transactional: each generateInvoice call manages its own transaction
 * (that is where the lock is taken), and the seed data must be committed
 * before the race starts. Private database so committed rows stay isolated.
 */
@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:nullinvoice_numbering;MODE=MariaDB;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000")
@ActiveProfiles("test")
class InvoiceNumberingConcurrencyTest {

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private InvoiceTemplateService invoiceTemplateService;

    @Autowired
    private PartyProfileService partyProfileService;

    @Test
    void concurrentGenerate_sameSupplier_distinctSequentialNumbers() throws Exception {
        TemplateForm form = new TemplateForm();
        form.setName("Numbering Race Template");
        form.setHtml("<html><body>NUMBERING-RACE</body></html>");
        form.setDefaultTemplate(true);
        invoiceTemplateService.saveTemplate(form);

        PartyDto supplierDto = new PartyDto();
        supplierDto.setName("Numbering Race Supplier");
        supplierDto.setAddressLine1("1 Race St");
        supplierDto.setCity("Sofia");
        supplierDto.setCountry("BG");
        Parties supplier = partyProfileService.saveSupplierProfile(null, supplierDto);
        Long supplierId = supplier.getId();

        // warm the generation path once so cold-start latency cannot make an
        // unblocked thread look blocked (or a blocked one look fast)
        invoiceService.generateInvoice(buildRequest(supplierId));

        CountDownLatch bothReady = new CountDownLatch(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<Invoices> a = pool.submit(() -> {
            bothReady.countDown();
            bothReady.await();
            return invoiceService.generateInvoice(buildRequest(supplierId));
        });
        Future<Invoices> b = pool.submit(() -> {
            bothReady.countDown();
            bothReady.await();
            return invoiceService.generateInvoice(buildRequest(supplierId));
        });

        Invoices invoiceA = a.get(30, TimeUnit.SECONDS);
        Invoices invoiceB = b.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(invoiceA.getInvoiceNumber()).isNotEqualTo(invoiceB.getInvoiceNumber());
        assertThat(invoiceA.getInvoiceNumberInt()).isNotEqualTo(invoiceB.getInvoiceNumberInt());
        long lo = Math.min(invoiceA.getInvoiceNumberInt(), invoiceB.getInvoiceNumberInt());
        long hi = Math.max(invoiceA.getInvoiceNumberInt(), invoiceB.getInvoiceNumberInt());
        assertThat(hi - lo).as("numbers must be consecutive — no gaps, no duplicates").isEqualTo(1);
        assertThat(invoiceRepository.count()).isEqualTo(3); // warmup + the race pair
    }

    private GenerateInvoiceRequest buildRequest(Long supplierId) {
        GenerateInvoiceRequest request = new GenerateInvoiceRequest();
        request.setSupplierId(supplierId);
        request.setClient(InvoicePartyDto.builder()
                .name("Race Client")
                .addressLine1("2 Race St")
                .city("Sofia")
                .country("BG")
                .build());
        GenerateInvoiceItemDto item = new GenerateInvoiceItemDto();
        item.setDescription("Race line");
        item.setQuantity(new BigDecimal("1"));
        item.setUnitPrice(new BigDecimal("10.00"));
        item.setTaxRate(new BigDecimal("0.20"));
        request.setItems(List.of(item));
        return request;
    }
}
