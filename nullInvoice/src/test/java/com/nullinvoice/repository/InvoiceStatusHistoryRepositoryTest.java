// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.repository;

import com.nullinvoice.entity.InvoiceStatusHistory;
import java.time.LocalDateTime;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class InvoiceStatusHistoryRepositoryTest {

    @Autowired
    private InvoiceStatusHistoryRepository repository;

    private InvoiceStatusHistory row(Long invoiceId, LocalDateTime createdAt, String comment) {
        InvoiceStatusHistory h = new InvoiceStatusHistory();
        h.setInvoiceId(invoiceId);
        h.setFromStatus("unpaid");
        h.setToStatus("issued");
        h.setComment(comment);
        h.setCreatedAt(createdAt);
        return h;
    }

    @Test
    void findByInvoiceId_ordersByCreatedAtThenId() {
        long invoiceId = System.nanoTime(); // unique per run, no cross-test interference
        LocalDateTime later = LocalDateTime.of(2026, 1, 2, 12, 0, 0);
        LocalDateTime earlier = LocalDateTime.of(2026, 1, 1, 12, 0, 0);

        // Same-second timestamps: insertion (id) order must break the tie.
        InvoiceStatusHistory lateFirst = repository.saveAndFlush(row(invoiceId, later, "first-inserted-same-second"));
        InvoiceStatusHistory early = repository.saveAndFlush(row(invoiceId, earlier, "earliest"));
        InvoiceStatusHistory lateSecond = repository.saveAndFlush(row(invoiceId, later, "second-inserted-same-second"));

        List<InvoiceStatusHistory> found = repository.findByInvoiceIdOrderByCreatedAtAscIdAsc(invoiceId);

        assertThat(found).extracting(InvoiceStatusHistory::getComment)
                .containsExactly("earliest", "first-inserted-same-second", "second-inserted-same-second");
        assertThat(found).extracting(InvoiceStatusHistory::getId)
                .containsExactly(early.getId(), lateFirst.getId(), lateSecond.getId());
    }

    @Test
    void findByInvoiceId_returnsOnlyThatInvoicesRows() {
        long invoiceId = System.nanoTime();
        long otherInvoiceId = invoiceId + 1;
        LocalDateTime ts = LocalDateTime.of(2026, 1, 1, 12, 0, 0);
        repository.saveAndFlush(row(invoiceId, ts, "mine"));
        repository.saveAndFlush(row(otherInvoiceId, ts, "theirs"));

        List<InvoiceStatusHistory> found = repository.findByInvoiceIdOrderByCreatedAtAscIdAsc(invoiceId);

        assertThat(found).hasSize(1);
        assertThat(found.get(0).getComment()).isEqualTo("mine");
        assertThat(found.get(0).getFromStatus()).isEqualTo("unpaid");
        assertThat(found.get(0).getToStatus()).isEqualTo("issued");
    }
}
