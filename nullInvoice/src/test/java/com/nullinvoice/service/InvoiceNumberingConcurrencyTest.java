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

    @Autowired
    private PlatformTransactionManager txManager;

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

        TransactionTemplate tx = new TransactionTemplate(txManager);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<Invoices>> bFutureRef = new AtomicReference<>();
        AtomicReference<Invoices> invoiceARef = new AtomicReference<>();
        try {
            // A takes the supplier row lock first and only then starts B, so B is
            // provably racing a held lock. Starting both at once would let B win
            // the lock, and a broken lock would look identical to a working one.
            tx.executeWithoutResult(status -> {
                partyProfileService.lockSupplierForUpdate(supplierId);

                CountDownLatch bStarted = new CountDownLatch(1);
                bFutureRef.set(pool.submit(() -> {
                    bStarted.countDown();
                    return invoiceService.generateInvoice(buildRequest(supplierId));
                }));

                try {
                    assertThat(bStarted.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                // B is still waiting on the row A holds
                assertThatThrownBy(() -> bFutureRef.get().get(300, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);

                invoiceARef.set(invoiceService.generateInvoice(buildRequest(supplierId)));
            });

            // B acquires the lock once A commits and takes the next number
            Invoices invoiceA = invoiceARef.get();
            Invoices invoiceB = bFutureRef.get().get(10, TimeUnit.SECONDS);

            assertThat(invoiceA.getInvoiceNumber()).isNotEqualTo(invoiceB.getInvoiceNumber());
            long lo = Math.min(invoiceA.getInvoiceNumberInt(), invoiceB.getInvoiceNumberInt());
            long hi = Math.max(invoiceA.getInvoiceNumberInt(), invoiceB.getInvoiceNumberInt());
            assertThat(hi - lo).as("numbers must be consecutive — no gaps, no duplicates").isEqualTo(1);
            assertThat(invoiceRepository.count()).isEqualTo(3); // warmup + the race pair
        } finally {
            pool.shutdownNow();
        }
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
