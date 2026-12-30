// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
package com.nullinvoice.service;

import com.nullinvoice.dto.GenerateInvoiceItemDto;
import com.nullinvoice.dto.GenerateInvoiceRequest;
import com.nullinvoice.dto.InvoicePartyDto;
import com.nullinvoice.dto.PartyDto;
import com.nullinvoice.dto.TemplateForm;
import com.nullinvoice.entity.InvoiceItems;
import com.nullinvoice.entity.Invoices;
import java.math.BigDecimal;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Item tax rates are stored as percentages with two decimals. The column sizes come from the migrations, which
 * H2 can't run, so this needs TEST_DB_URL, DB_USER and DB_PASSWORD for an empty,
 * disposable MariaDB database.
 */
@SpringBootTest(properties = {"spring.datasource.url=${TEST_DB_URL}", "nullinvoice.queue.enabled=false"})
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:mariadb:.+")
class TaxRatePrecisionTest {

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private InvoiceTemplateService templates;

    @Autowired
    private PartyProfileService parties;

    @ParameterizedTest
    @CsvSource({"0.2, 200.00", "0.09, 90.00", "0.075, 75.00", "0.0555, 55.50"})
    void itemRate_keepsTwoDecimalsAsAPercentage(BigDecimal rate, BigDecimal expectedTax) {
        Long supplierId = newSupplier("Supplier " + rate);
        String number = invoiceService.generateInvoice(request(supplierId, rate)).getInvoiceNumber();

        Invoices loaded = invoiceService.getInvoiceByNumber(number, supplierId);
        InvoiceItems item = loaded.getInvoiceItemsCollection().iterator().next();
        assertThat(item.getTaxRate()).isEqualByComparingTo(rate);
        assertThat(item.getLineTax()).isEqualByComparingTo(expectedTax);
    }

    private Long newSupplier(String name) {
        if (!templates.hasDefaultTemplate()) {
            TemplateForm form = new TemplateForm();
            form.setName("Main");
            form.setHtml("<html><body>x</body></html>");
            form.setDefaultTemplate(true);
            templates.saveTemplate(form);
        }
        PartyDto dto = new PartyDto();
        dto.setName(name);
        dto.setAddressLine1("1 St");
        dto.setCity("Sofia");
        dto.setCountry("BG");
        return parties.saveSupplierProfile(null, dto).getId();
    }

    private GenerateInvoiceRequest request(Long supplierId, BigDecimal rate) {
        GenerateInvoiceItemDto item = new GenerateInvoiceItemDto();
        item.setDescription("Item");
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal("1000.00"));
        item.setTaxRate(rate);
        GenerateInvoiceRequest request = new GenerateInvoiceRequest();
        request.setSupplierId(supplierId);
        request.setClient(InvoicePartyDto.builder().name("Client").addressLine1("2 St").city("Sofia").country("BG").build());
        request.setItems(List.of(item));
        return request;
    }
}
