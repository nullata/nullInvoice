// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Keeps seed-test-data.sql loadable and consistent with the current schema.
 * Uses a private in-memory database so seeded rows cannot leak into other tests.
 */
@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:nullinvoice_seed;MODE=MariaDB;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SeedTestDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mockMvc;

    @BeforeAll
    static void loadSeed(@Autowired DataSource dataSource) {
        new ResourceDatabasePopulator(new ClassPathResource("seed-test-data.sql")).execute(dataSource);
    }

    @Test
    void coversUnpaidPaidAndNormallyIssuedInvoices() {
        String withHistory = "(SELECT invoice_id FROM invoice_status_history)";
        assertThat(count("invoices WHERE status = 'unpaid'")).isPositive();
        assertThat(count("invoices WHERE status = 'issued' AND id IN " + withHistory)).isPositive();
        assertThat(count("invoices WHERE status = 'issued' AND id NOT IN " + withHistory)).isPositive();
        assertThat(count("invoices WHERE status = 'unpaid' AND id IN " + withHistory)).isZero();
        assertThat(count("invoices WHERE status = 'unpaid' AND due_date IS NULL")).isZero();
        assertThat(count("invoice_status_history WHERE comment IS NULL AND changed_by IS NULL")).isPositive();
    }

    @Test
    void totalsAndNumberingAreConsistent() {
        for (Map<String, Object> row : jdbc.queryForList("""
                SELECT i.subtotal, i.tax_total, i.total, SUM(l.line_subtotal) AS s, SUM(l.line_tax) AS t, SUM(l.line_total) AS g
                FROM invoices i JOIN invoice_items l ON l.invoice_id = i.id
                GROUP BY i.id, i.subtotal, i.tax_total, i.total""")) {
            assertThat((BigDecimal) row.get("subtotal")).isEqualByComparingTo((BigDecimal) row.get("s"));
            assertThat((BigDecimal) row.get("tax_total")).isEqualByComparingTo((BigDecimal) row.get("t"));
            assertThat((BigDecimal) row.get("total")).isEqualByComparingTo((BigDecimal) row.get("g"));
        }
        assertThat(count("invoice_items WHERE line_subtotal <> quantity * unit_price - discount"
                + " OR line_tax <> ROUND(line_subtotal * tax_rate, 2) OR line_total <> line_subtotal + line_tax")).isZero();
        assertThat(count("invoices WHERE id NOT IN (SELECT invoice_id FROM invoice_items)")).isZero();
        assertThat(count("parties p WHERE role = 'SUPPLIER' AND last_invoice_number <>"
                + " (SELECT MAX(invoice_number_int) FROM invoices i WHERE i.supplier_party_id = p.id)")).isZero();
    }

    @Test
    void everyInvoiceHasARenderedSnapshotAndOpensInTheUi() throws Exception {
        List<Map<String, Object>> invoices = jdbc.queryForList(
                "SELECT invoice_number AS num, supplier_party_id AS supplier, invoice_html AS html FROM invoices");
        assertThat(invoices).isNotEmpty();
        for (Map<String, Object> invoice : invoices) {
            assertThat(String.valueOf(invoice.get("html")))
                    .contains((String) invoice.get("num")).contains("<td>1</td>").doesNotContain("{{");
            mockMvc.perform(get("/invoices/{n}", invoice.get("num"))
                            .param("supplierId", invoice.get("supplier").toString()))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void containsNoRealLookingContactsOrLogins() {
        assertThat(count("parties WHERE email NOT LIKE '%@example.com' OR tax_id NOT LIKE 'TEST-%'")).isZero();
        assertThat(count("users")).isZero();
        assertThat(count("api_keys")).isZero();
    }

    private long count(String fromClause) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + fromClause, Long.class);
    }
}
