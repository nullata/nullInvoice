-- Rates are fractions, so two decimals stored 7.5% (0.075) as 0.08 (issue #14).
-- Four decimals are a percentage with two. Three digits before the point keep every existing value valid.
ALTER TABLE `invoice_items` MODIFY COLUMN `tax_rate` decimal(7,4) NOT NULL DEFAULT '0.0000';
