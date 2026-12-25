// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.service;

import com.nullinvoice.entity.InvoiceStatusHistory;
import com.nullinvoice.entity.Invoices;
import com.nullinvoice.entity.Parties;
import com.nullinvoice.repository.InvoiceRepository;
import com.nullinvoice.repository.InvoiceStatusHistoryRepository;
import com.nullinvoice.repository.PartyProfileRepository;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Proves the pessimistic row lock in markInvoiceIssued prevents duplicate
 * history rows when two requests mark the same invoice paid concurrently.
 * Not @Transactional: the threads need committed data, and this class uses a
 * private in-memory database so committed rows cannot leak into other tests.
 */
@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:nullinvoice_lock;MODE=MariaDB;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000")
@ActiveProfiles("test")
class InvoiceStatusHistoryConcurrencyTest {

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private InvoiceStatusHistoryRepository historyRepository;

    @Autowired
    private PlatformTransactionManager txManager;

    @Autowired
    private PartyProfileRepository partyProfileRepository;

    private void seedUnpaidInvoice(String number, Parties supplier) {
        Invoices invoice = new Invoices();
        invoice.setInvoiceNumber(number);
        invoice.setInvoiceNumberInt(900001L);
        invoice.setIssueDate(new Date());
        invoice.setLocaleCode("en");
        invoice.setCurrencyCode("EUR");
        invoice.setStatus(InvoiceService.STATUS_UNPAID);
        invoice.setSupplierPartyId(supplier);
        invoice.setSupplierName("Lock Test Supplier");
        invoice.setSupplierAddressLine1("1 Lock St");
        invoice.setSupplierCity("Sofia");
        invoice.setSupplierCountry("BG");
        invoice.setClientName("Lock Test Client");
        invoice.setClientAddressLine1("2 Lock St");
        invoice.setClientCity("Sofia");
        invoice.setClientCountry("BG");
        invoice.setSubtotal(new BigDecimal("10.00"));
        invoice.setTaxTotal(new BigDecimal("2.00"));
        invoice.setTotal(new BigDecimal("12.00"));
        Date now = new Date();
        invoice.setCreatedAt(now);
        invoice.setUpdatedAt(now);
        invoiceRepository.saveAndFlush(invoice);
    }

    @Test
    void concurrentMarkPaid_exactlyOneHistoryRow() throws Exception {
        runRace("LOCK-RACE-001", "LOCK-WARMUP-001", null);
    }

    @Test
    void concurrentMarkPaid_withSupplier_exactlyOneHistoryRow() throws Exception {
        Parties supplier = new Parties();
        supplier.setRole("supplier");
        supplier.setName("Lock Test Party Supplier");
        supplier.setAddressLine1("1 Lock St");
        supplier.setCity("Sofia");
        supplier.setCountry("BG");
        supplier.setCreatedAt(new Date());
        supplier.setUpdatedAt(new Date());
        supplier = partyProfileRepository.saveAndFlush(supplier);
        runRace("LOCK-RACE-002", "LOCK-WARMUP-002", supplier.getId());
    }

    /**
     * supplierId null exercises the lockById path; a supplierId exercises the
     * number+supplier path, which is what the real UI posts (the details page
     * always carries the invoice's own supplier id).
     */
    private void runRace(String raceNumber, String warmupNumber, Long supplierId) throws Exception {
        TransactionTemplate tx = new TransactionTemplate(txManager);

        tx.executeWithoutResult(s -> seedUnpaidInvoice(warmupNumber, partyOf(supplierId)));
        tx.executeWithoutResult(s -> seedUnpaidInvoice(raceNumber, partyOf(supplierId)));

        // Warm the full service path on a separate invoice so cold-start latency
        // cannot make a non-blocked thread B falsely look blocked below.
        invoiceService.markInvoiceIssued(warmupNumber, supplierId, "warmup", null);

        Long raceInvoiceId = invoiceRepository.findIdsByInvoiceNumber(raceNumber).get(0);

        CountDownLatch bAboutToCall = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        java.util.concurrent.atomic.AtomicReference<Future<Invoices>> bFutureRef =
                new java.util.concurrent.atomic.AtomicReference<>();
        try {
            // A: take the row lock first, THEN let B race against a lock that is
            // provably held — otherwise B could win the lock first and both runs
            // (locked or not) would look identical.
            tx.executeWithoutResult(status -> {
                if (supplierId == null) {
                    assertThat(invoiceRepository.lockById(raceInvoiceId)).isPresent();
                } else {
                    assertThat(invoiceRepository.lockByInvoiceNumberAndSupplierId(raceNumber, supplierId))
                            .isPresent();
                }

                bFutureRef.set(pool.submit(() -> {
                    bAboutToCall.countDown();
                    return invoiceService.markInvoiceIssued(raceNumber, supplierId, "late second attempt", "userB");
                }));

                try {
                    assertThat(bAboutToCall.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                assertThatThrownBy(() -> bFutureRef.get().get(300, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);

                // A marks paid inside the same transaction that holds the lock.
                invoiceService.markInvoiceIssued(raceNumber, supplierId, "first attempt", "userA");
            });

            Future<Invoices> bFuture = bFutureRef.get();
            // B now acquires the lock, sees issued, and must be a no-op.
            Invoices bResult = bFuture.get(5, TimeUnit.SECONDS);
            assertThat(bResult.getStatus()).isEqualTo(InvoiceService.STATUS_ISSUED);

            List<InvoiceStatusHistory> history =
                    historyRepository.findByInvoiceIdOrderByCreatedAtAscIdAsc(raceInvoiceId);
            assertThat(history).hasSize(1);
            assertThat(history.get(0).getComment()).isEqualTo("first attempt");
            assertThat(history.get(0).getChangedBy()).isEqualTo("userA");
        } finally {
            pool.shutdownNow();
        }
    }

    private Parties partyOf(Long supplierId) {
        return supplierId == null ? null : partyProfileRepository.findById(supplierId).orElseThrow();
    }
}
