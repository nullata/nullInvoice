<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/nullinvoice-dark.png">
    <img src="docs/nullinvoice.png" alt="nullInvoice" width="640">
  </picture>
</p>

<h3 align="center">Invoices from one API call, in your own design.</h3>

<p align="center">
  A self-hosted service that creates, stores and delivers invoices for webstores and SaaS platforms.<br>
  Set up your suppliers and HTML templates in the browser, then generate invoices over a REST API.
</p>

<p align="center">
  <a href="https://github.com/nullata/nullInvoice/releases"><img src="https://img.shields.io/github/v/release/nullata/nullInvoice?style=flat-square&color=10b981&label=release" alt="Release"></a>
  <a href="https://hub.docker.com/r/nullata/nullinvoice"><img src="https://img.shields.io/docker/pulls/nullata/nullinvoice?style=flat-square&color=10b981&logo=docker&logoColor=white" alt="Docker pulls"></a>
  <a href="https://github.com/nullata/nullInvoice/pkgs/container/nullinvoice"><img src="https://img.shields.io/badge/ghcr.io-nullata%2Fnullinvoice-10b981?style=flat-square&logo=github" alt="GHCR"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Elastic%202.0-10b981?style=flat-square" alt="License"></a>
  <a href="https://github.com/nullata/nullInvoice/stargazers"><img src="https://img.shields.io/github/stars/nullata/nullInvoice?style=flat-square&color=10b981" alt="Stars"></a>
</p>

<p align="center">
  <a href="#quick-start"><b>Quick start</b></a> ·
  <a href="#documentation"><b>Docs</b></a> ·
  <a href="https://hub.docker.com/r/nullata/nullinvoice"><b>Docker Hub</b></a> ·
  <a href="https://github.com/nullata/nullInvoice/releases"><b>Releases</b></a>
</p>

<p align="center">
  <sub><b>English</b> · <a href="docs/README-BG.md">Български</a> · <a href="docs/README-DE.md">Deutsch</a> · <a href="docs/README-ES.md">Español</a> · <a href="docs/README-IT.md">Italiano</a> · <a href="docs/README-RU.md">Русский</a> · <a href="docs/README-TR.md">Türkçe</a></sub>
</p>

<p align="center">
  <img src="docs/images/invoices.png" alt="nullInvoice invoice list with unpaid and issued invoices" width="900">
</p>

## What it is

nullInvoice handles invoicing after a sale is completed. You configure each supplier once in the web UI: company details, locale, currency, tax rate, numbering and template. Your application then calls the API with a supplier ID, a client and the line items, and gets back JSON or a finished PDF.

Every invoice keeps a snapshot of the HTML it was created with, so later changes to a template or supplier never alter past invoices.

## Features

<table>
<tr>
<td width="50%" valign="top">

**Your own templates**<br>
Plain HTML with inline CSS and 30+ placeholders, edited with a live preview. Example templates in 7 languages are included.

</td>
<td width="50%" valign="top">

**REST API**<br>
Generate, list, search and download invoices with an API key. Interactive docs at `/swagger`.

</td>
</tr>
<tr>
<td valign="top">

**JSON or PDF**<br>
Get the invoice details as JSON, or the PDF directly in the same call.

</td>
<td valign="top">

**Async queue**<br>
Submit a request and check its status later, instead of holding the connection open.

</td>
</tr>
<tr>
<td valign="top">

**Multiple suppliers**<br>
Each has its own locale, currency, tax rate, default template and invoice number sequence.

</td>
<td valign="top">

**Unchanging invoices**<br>
Stored snapshots keep past invoices exactly as they were issued.

</td>
</tr>
<tr>
<td valign="top">

**Payment status and history**<br>
Mark invoices as paid with an optional comment, and see when, by whom and why.

</td>
<td valign="top">

**Bulk export**<br>
Download the invoices of a supplier for a date range as a ZIP of PDFs.

</td>
</tr>
</table>

The web UI is available in English, Bulgarian, German, Spanish, Italian, Russian and Turkish, with light and dark themes.

## Screenshots

<table>
<tr>
<td width="50%"><img src="docs/images/invoice-details.png" alt="Invoice details with totals, status history and preview"><p align="center"><sub><b>Invoice details</b>: totals, status history and the stored invoice</sub></p></td>
<td width="50%"><img src="docs/images/templates.png" alt="Template editor with supplier defaults"><p align="center"><sub><b>Templates</b>: HTML editor and a default per supplier</sub></p></td>
</tr>
<tr>
<td><img src="docs/images/new-invoice.png" alt="New invoice form"><p align="center"><sub><b>New invoice</b>: create one by hand, paid or unpaid</sub></p></td>
<td><img src="docs/images/supplier.png" alt="Supplier form"><p align="center"><sub><b>Suppliers</b>: company details, locale, currency and numbering</sub></p></td>
</tr>
</table>

## How it fits in

```mermaid
%%{init: {'theme': 'base', 'themeVariables': {'fontFamily': 'ui-sans-serif, system-ui, sans-serif', 'fontSize': '14px', 'primaryColor': '#ecfdf5', 'primaryBorderColor': '#10b981', 'primaryTextColor': '#064e3b', 'lineColor': '#64748b', 'edgeLabelBackground': '#f8fafc'}, 'flowchart': {'curve': 'basis', 'nodeSpacing': 40, 'rankSpacing': 60}}}%%
flowchart LR
  customer[Customer]
  shop[Your webstore or SaaS]
  app[nullInvoice<br/>applies the template<br/>assigns the number<br/>stores the snapshot]
  db[(MariaDB)]

  customer -->|1. buys and asks for an invoice| shop
  shop -->|2. POST /api/v1/invoices/generate| app
  app -->|3. JSON or PDF| shop
  shop -->|4. sends the invoice| customer
  app <-.-> db

  classDef core fill:#059669,stroke:#064e3b,color:#fff
  classDef ext fill:#64748b,stroke:#334155,color:#fff
  class app core
  class customer,shop,db ext
```

## Quick start

You need Docker with Docker Compose, and a MariaDB 10.6+ or MySQL 8.0+ database. The compose file doesn't include a database. See [Database Setup](docs/extended/DEPLOYMENT.md#database-setup) for creating one.

```bash
git clone https://github.com/nullata/nullInvoice.git
cd nullInvoice
cp .env.example .env    # then set your database details
docker compose up -d
```

> `localhost` as `DB_HOST` means the container itself. Use an address that the container can reach.

Prefer a pre-built image? Use `nullata/nullinvoice` from [Docker Hub](https://hub.docker.com/r/nullata/nullinvoice) or `ghcr.io/nullata/nullinvoice`.

Then open <http://localhost:8080>:

1. Create the admin account on `/setup` and log in.
2. Add a template. You can start with one from [`templates/`](templates/).
3. Add your first supplier and note its ID.
4. Create an API key under **Admin > API Keys**.

### Configuration

| Variable | Description |
|---|---|
| `TZ` | Time zone, such as `Europe/Sofia` |
| `DB_HOST`, `DB_PORT` | Database address |
| `DB_NAME` | Database name |
| `DB_USER`, `DB_PASSWORD` | Database login |
| `DB_PARAMS` | JDBC options. `serverTimezone` must match `TZ`. With Docker Compose, also add it under `environment` in `docker-compose.yml` |

All options: [Configuration](docs/extended/CONFIGURATION.md).

## Your first invoice

```bash
curl -X POST http://localhost:8080/api/v1/invoices/generate \
  -H "Authorization: Bearer YOUR_API_KEY" \
  -H "Content-Type: application/json" \
  -d '{
    "response_type": "pdf",
    "supplier_id": 1,
    "client": {
      "name": "Client Co",
      "addressLine1": "123 Main St",
      "city": "Sofia",
      "country": "BG"
    },
    "items": [
      {"description": "Service", "quantity": 1, "unit_price": 1000, "tax_rate": 0.2}
    ]
  }' -o invoice.pdf
```

Every endpoint, with examples: [API Reference](docs/extended/API.md).

## Before you deploy

> **Security:** nullInvoice has a login for the UI and API keys for the API, but it is designed for private networks. Keep it behind a firewall or VPN, use HTTPS, and put a reverse proxy with rate limiting in front of it. See the [security checklist](docs/extended/CONFIGURATION.md#security--best-practices).

> **Not accounting software:** it creates, stores and delivers invoices. Apart from the unpaid/issued status and its history, it doesn't track payments, manage receivables, produce financial reports, file taxes or connect to accounting systems. Use it alongside a dedicated accounting system.

## Documentation

| Guide | What's in it |
|---|---|
| [Deployment](docs/extended/DEPLOYMENT.md) | Docker, database setup, running locally, first run |
| [API Reference](docs/extended/API.md) | Every endpoint with examples, the async queue, errors |
| [Templates](docs/extended/TEMPLATES.md) | HTML templates, placeholders, fonts, PDF rendering |
| [Configuration](docs/extended/CONFIGURATION.md) | Environment variables, time zones, security, health checks |
| [Development](docs/extended/DEVELOPMENT.md) | Building, testing, migrations, translations |
| [Release Notes](docs/RELEASE-NOTES.md) | What changed in each version |

**Built with** Java 25, Spring Boot 4.0.9, MariaDB, Flyway, Thymeleaf, Tailwind CSS and OpenHTMLToPDF.

## License

nullInvoice is licensed under the [Elastic License 2.0](LICENSE). Copyright 2026 nullata.

### Third-party licenses

- **Font Awesome Free**: [license](nullInvoice/src/main/resources/static/fontawesome-free-7.1.0-web/LICENSE.txt)
- **DejaVu Fonts**: [license](nullInvoice/src/main/resources/fonts/LICENSE.txt)
