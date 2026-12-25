// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.repository;

import com.nullinvoice.entity.InvoiceStatusHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceStatusHistoryRepository extends JpaRepository<InvoiceStatusHistory, Long> {

    List<InvoiceStatusHistory> findByInvoiceIdOrderByCreatedAtAscIdAsc(Long invoiceId);
}
