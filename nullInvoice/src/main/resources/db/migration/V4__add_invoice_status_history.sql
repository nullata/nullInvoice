-- Audit trail for invoice payment status changes (issue #2).
CREATE TABLE IF NOT EXISTS `invoice_status_history` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT,
  `invoice_id` bigint unsigned NOT NULL,
  `from_status` varchar(32) NOT NULL,
  `to_status` varchar(32) NOT NULL,
  `comment` varchar(500) DEFAULT NULL,
  `changed_by` varchar(64) DEFAULT NULL,
  `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_invoice_status_history_invoice` (`invoice_id`),
  CONSTRAINT `fk_invoice_status_history_invoice` FOREIGN KEY (`invoice_id`) REFERENCES `invoices` (`id`)
);
