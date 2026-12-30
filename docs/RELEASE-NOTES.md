# Release Notes

All notable changes to this project are documented in this file. The
section for a version is published as its GitHub release when `VERSION`
changes on main.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.4.7] - 2026-12-30

### Changed
- **Spring Boot 4**: the application now runs on Spring Boot 4.0.9 instead of 3.5.3. Framework, Hibernate, Spring Security and Flyway all move up with it. Existing `application.yml` settings and environment variables keep working unchanged.
- **MariaDB 10.6 is now the minimum supported version**: the database floor rose with the persistence layer. Older MariaDB releases still start but log a compatibility warning, and are no longer tested. MySQL 8.0 and up are unaffected. Docker users with an older database must upgrade it — nothing else in a Docker setup changes.
- **Rolling back**: take a database backup before upgrading. To revert, run the `1.3.1` image, which is the recorded rollback version. Let the async queue finish first: `1.3.1` has not been tested with requests queued by this version.
- **JSON responses list fields in a different order**: the JSON library moves to Jackson 3, which orders fields alphabetically instead of in declaration order. Field names, types and values are unchanged, so clients that read specific fields are unaffected; anything comparing raw JSON text will need updating.
- **Malformed request bodies are rejected more strictly**: a JSON body with trailing content after the object, which used to be accepted, now returns `400`.
- **Swagger UI and the OpenAPI document move to springdoc 3.** Paths are unchanged: the document is still at `/openapi` and the UI at `/swagger`.
- **The image now runs on Java 25.** Docker users need to do nothing — it is bundled. Building or running the jar yourself now needs JDK 25.

### Fixed
- **Broken templates can no longer be saved**: a template that can't be turned into a PDF, for example because of an unclosed tag, is now rejected with the reason. Before, invoices could be created with it, but their PDFs could never be downloaded. Templates that are already saved are not checked until they are saved again. (#17)
- **One broken invoice no longer breaks the ZIP export**: an invoice whose PDF can't be created cut the download off, leaving a file that couldn't be opened. It is now skipped and listed in `_export_errors.txt`. (#15)
- **The VAT total is rounded once per rate**: it was rounded on every line and then added up, so three lines of 0.33 at 20% gave 0.21 instead of 0.20. The VAT shown on each line is still rounded on its own, so the lines may not add up exactly to the total. Existing invoices stay as they are. (#18)
- **Item tax rates keep their decimals**: a rate of 7.5% was stored, and returned by the API, as 8%. The tax amounts and the documents were right. Rates now keep two decimals as a percentage. Invoices created before this version keep the rate they were stored with. (#14)
- **Failed generate requests no longer create an invoice**: an invalid `response_type` or a PDF that could not be created returned an error, but the invoice was saved and its number used, so a retry created a second one. (#13)
- **Control characters no longer break PDFs**: one in the notes, for example, made the PDF fail. They are now left out of the PDF, for existing invoices too. (#13)
- **Editing a supplier no longer blocks its invoices**: saving a supplier or changing its default template while one of its invoices was being generated could put its invoice counter back, and every later invoice for it then failed. If a supplier is already blocked, set its `last_invoice_number` in the `parties` table to its highest `invoice_number_int` in `invoices`. (#12)
- **Documented field names now work**: the API accepts `issue_date`, `due_date`, `unit_price` and `tax_rate`, as the docs show. Before, `unit_price` was rejected and the other three were ignored. The existing spellings (`issueDate`, `dueDate`, `unitPrice`, `taxRate`) keep working. (#16)
- **Template line endings**: saving a template in the browser no longer changes its line endings. They are now always stored as plain newlines, so saving an unchanged template leaves its text as it was.

### Internal
- Test suite grows from 212 to 251 tests (four of them need a MariaDB), adding checks that pin behaviour across the upgrade: migration support is present, `/openapi` and `/swagger` stay live, an invoice request written by the previous version still processes, two simultaneous generates for one supplier still produce distinct sequential numbers, and PDF output still renders Cyrillic text with an embedded font.
- Database migration wiring and inline client data parsing were verified to survive the upgrade; neither ever failed in a released version.
- Dropped unused dependencies (EclipseLink and a log encoder).

## [1.3.1] - 2026-12-26

### Added
- **Version in the footer**: every page shows the running version next to the repo link.

### Changed
- **API errors use the right status code**: bad requests used to return `500`. Broken JSON, invalid values such as `supplierId=abc`, and missing parameters now return `400`, and a wrong content type returns `415`. If your client retries on `500`, check that it handles these codes.
- **API errors are always JSON**: this now includes unknown `/api/` paths, unsupported methods, and requests that only accept HTML or PDF.

### Fixed
- **Health check works without an API key**: `GET /api/v1/health` returned `401`, so the documented Docker health check always failed. All other API endpoints still need a key.
- **UI pages show the error page again**: errors such as an unknown invoice number showed raw JSON in the browser.

## [1.3.0] - 2026-12-24

### Added
- **Documented status-change history**: a new `invoice_status_history` table (Flyway `V4`) records every invoice status change with timestamp, from/to status, an optional comment, and the logged-in username. The invoice details page now shows a **Status history** card listing those entries, starting with a "created as unpaid" line derived from the invoice creation timestamp, which stays visible after the invoice is paid. Invoices paid before this release have no recorded history.
- **Mark-as-Paid confirmation dialog with comment**: the **Mark as paid** button on the invoice details page now opens a themed confirmation modal (page-local, reusing the existing modal styles) with an optional comment up to 500 characters. The dialog focuses the comment field on open, closes on Escape / overlay click / Cancel, disables the confirm button on submit to defuse double clicks, and re-enables it on browser back-navigation. The comment and acting username are stored with the history entry.

### Changed
- **Mark-as-paid is serialized per invoice**: the UI endpoint now takes a pessimistic lock on the invoice row — always by primary key, or by the unique supplier+number pair when the caller identifies the supplier (never by invoice number alone, so no range locks) — and no-op repeat submissions write nothing. Concurrent duplicate clicks therefore produce exactly one history entry. Comments over 500 characters are rejected with `400` before the invoice is loaded; blank comments normalize to none and CRLF input normalizes to LF.
- **Test suite grows from 156 to 183 tests** covering the history repository ordering, service transition/comment/lock-path rules, a two-thread concurrency proof (fails if the pessimistic lock is removed), controller endpoint behavior including anonymous actor capture, view rendering of the history card and dialog markup, and an i18n bundle-parity guard for the six new UI strings across all seven bundles, a check that green buttons follow the light theme, and a check that the new local seed data (`src/test/resources/seed-test-data.sql`) loads.

### Fixed
- **Black button text in the light theme**: the "Add Your First Supplier" button on the empty suppliers page and the button on the error page now have white text like the other green buttons.

## [1.2.1] - 2026-09-05

### Fixed
- **Copy-to-clipboard button on the API key modal now works over plain HTTP**: `navigator.clipboard` is only exposed by browsers in secure contexts (HTTPS or `localhost`), so when the admin UI was served over plain HTTP from a LAN IP or server hostname, clicking the copy button threw `Cannot read properties of undefined (reading 'writeText')` and the key could never be copied. `copyApiKey()` in `admin.js` now gates on `window.isSecureContext` and keeps the async Clipboard API path when available, falling back to `input.select()` + `document.execCommand('copy')` otherwise (then deselecting to avoid a lingering highlight). Success and failure handlers are shared between both paths, so the checkmark feedback and failure alert behave identically either way.

## [1.2.0] - 2026-09-03

### Added
- **Per-request template override on the invoice API**: `POST /api/v1/invoices/generate` and `POST /api/v1/invoice-requests` now accept optional `templateId` / `templateName` (snake_case aliases too), so a caller can pick any template per invoice without having to edit the supplier's stored default. Unknown id or name returns `400`; when neither is set, the existing supplier-default → global-default fallback still applies. Works identically on the sync and async paths.

### Changed
- **Test suite grows from 146 to 156 tests** covering the new selector: resolver precedence, DTO alias deserialization, service wiring, and the queue payload round-trip.

## [1.1.1] - 2026-07-23

### Added
- **Turkish UI language and invoice templates**: Turkish (`tr`) joins the supported locales as a machine-translated bundle. Adds `messages_tr.properties` (full UI string set) alongside the existing English, Bulgarian, German, Spanish, Italian, and Russian bundles, so the locale is picked up automatically by the existing `SupportedLocaleProvider` / `WebI18nConfig` locale plumbing with no code changes. Ships matching example invoice templates under `templates/tr/` (`template.html` and the webfont variant `template-webfont.html`) and a translated `docs/README-TR.md`. `README.md` and `docs/extended/DEVELOPMENT.md` are updated to list Turkish and bump the template-language count from 6 to 7.

### Changed
- **Branding / logo refresh**: `README.md` now leads with the new `docs/nullinvoice.png` banner, and `docs/README-DOCKERHUB.md` was reworked to use the hosted banner image plus an inline logo in the title. The DockerHub README also catches up with the 1.1.0 async queue work - documents the `QUEUE_ENABLED` toggle (in the env-var table and the compose example) and advertises the **Async generation queue** in the feature list.
- **Ignore-file cleanup**: `.dockerignore` now excludes NetBeans/IDE project files (`nb-configuration.xml`, `nbactions.xml`, `persistence.xml`), the Tailwind binary, image assets (`*.png`, `*.jpg`), and `.vessel_*`; `.gitignore` also ignores `.vessel_*`. Keeps build context and version control clean of local tooling artifacts.

## [1.1.0] - 2026-05-18

### Added
- **Async invoice generation queue**: a new alternative to the synchronous `POST /api/v1/invoices/generate` endpoint for callers that don't want to hold an HTTP request open for the generation time. Requests posted to `POST /api/v1/invoice-requests` are persisted immediately to a new `invoice_requests` queue table (status `PENDING`, attempts/maxAttempts counters, full request payload serialized to a `LONGTEXT` column) and a background worker generates the invoice asynchronously. Clients then poll `GET /api/v1/invoice-requests/{requestId}` for status, which returns `PENDING` / `COMPLETED` / `FAILED` plus the `invoiceNumber` once ready - actual invoice retrieval still uses the existing `GET /api/v1/invoices/{invoiceNumber}` and `/pdf` endpoints so the surface stays unified. Both paths funnel through the same supplier-row pessimistic lock in `InvoiceService.generateInvoice`, so invoice numbers remain monotonically sequential across sync and async generation - no conflicts even when both paths are driven concurrently for the same supplier.
- **Idempotent queue worker with crash-safe transaction model**: each queue row is processed as one atomic transaction (`SELECT ... FOR UPDATE` claim, idempotency check, generate, mark `COMPLETED`) split across two beans (`InvoiceQueueWorker` polling loop + `InvoiceQueueProcessor` per-item transaction) to keep Spring's `@Transactional` proxy semantics intact. A mid-processing crash rolls the whole unit back and leaves the row at `PENDING` for the next poll cycle - the crash doesn't count toward the retry budget. Failure recording (attempts increment, terminal `FAILED` when `attempts >= max_attempts`) runs in a separate `REQUIRES_NEW` transaction so it survives the outer rollback. The new `invoices.request_id` column (nullable, unique, FK to `invoice_requests`) is the idempotency key: if a retry would otherwise create a duplicate, the worker links the queue row to the existing invoice instead. Sync-path invoices leave `request_id` NULL and are unaffected.
- **Configuration toggle for the queue worker**: new `QUEUE_ENABLED` env var (default `true`) plumbed through `docker-compose.yml`, `.env.example`, and `application.yml` under `nullinvoice.queue.enabled`. The worker bean is annotated `@ConditionalOnProperty` so when disabled the entire `@Scheduled` component is excluded - no poller, no overhead. Additional `nullinvoice.queue` properties: `poll-interval-ms` (default 2000), `batch-size` (default 10), `max-attempts` (default 3). `@EnableScheduling` is now on `NullInvoiceApplication`.
- **Async Queue documentation**: `docs/extended/API.md` gains a full "Async Invoice Generation Queue" section covering submit / status / retrieve flow, response shapes for `PENDING` / `COMPLETED` / `FAILED`, the status lifecycle diagram, polling recommendations (2–4s typical end-to-end), and when to pick async over the sync endpoint. `docs/extended/CONFIGURATION.md` documents the new `QUEUE_ENABLED` toggle and the `nullinvoice.queue.*` properties. The "Features" list in `README.md` (and all localized variants under `docs/`) advertises **Async Generation Queue** as a first-class feature.

### Changed
- **`ApiExceptionHandler` covers the new controller**: `InvoiceRequestController` is added to the `@RestControllerAdvice` `basePackageClasses` list, and a new `@ExceptionHandler(InvoiceRequestNotFoundException.class)` returns a 404 JSON `ErrorResponse` (`"invoice request not found: {id}"`) when callers poll an unknown request id - same shape as the existing `InvoiceNotFoundException` handler.
- **`Invoices` entity gains a `request_id` field**: nullable `Long requestId` column on `invoices`, populated only when the row was generated via the async queue path. Not exposed through `InvoiceResponse` - the field is internal idempotency plumbing for the worker, not part of the public API contract. `InvoiceRepository` adds `findByRequestId(Long)` for the worker's idempotency check. `InvoiceService` adds an overloaded `generateInvoice(request, requestId)` used only by `InvoiceQueueProcessor`; the existing zero-arg and `markUnpaid` overloads keep their signatures and behavior so the sync API, UI controller, and existing tests are unaffected.
