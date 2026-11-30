# Changelog

All notable changes to the HomeHelp backend. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

## [0.1.0] - 2026-11-23

First release: every main flow needed by the frontend. See the [README](README.md) for the full API and [ADR 0005](docs/adr/0005-simplified-scope-for-v0-1.md) for what was deliberately left out.

### Added

- **Foundations:** Spring Boot 4 on Java 21; PostgreSQL + PostGIS with Flyway migrations; Redis; Docker Compose for local services; Testcontainers integration tests; GitHub Actions CI; contributing guide, issue and PR templates, architecture decision records.
- **Accounts:** registration with validation and BCrypt hashing; JWT login with 15-minute access tokens and single-use, rotating refresh tokens; customer, provider, and admin roles; first admin created from environment variables.
- **Profiles and addresses:** account updates; up to 10 addresses per user with a default and a PostGIS location.
- **Errors and docs:** every error as RFC 9457 problem details with stable `type` values; Swagger UI and the OpenAPI spec.
- **Catalog:** 6 categories and 18 seeded services; public browsing with filters, sorting, and pagination.
- **Provider onboarding:** skills, service area, weekly availability (time zone aware), submission, and admin approval or rejection.
- **Booking:** available slots for a service, date, and address; 10-minute slot holds in Redis claimed atomically; bookings with a status flow (`CONFIRMED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`) and full history; a database constraint against overlapping bookings; cancellation and rescheduling rules; the nearest free provider is chosen.
- **Payments (simulated):** paid on booking, refunds with a 25% late-cancellation fee, provider earnings after 20% commission.
- **Reviews:** one 1-5 rating per completed booking and an average per provider.
- **Notifications:** in-app notifications for booking changes, provider approval, and reviews, with unread counts.
- **Frontend readiness:** CORS for the frontend origin, optional demo accounts and data, a frontend API guide, and Postman collections.

[0.1.0]: https://github.com/iamuttam07/homehelp/releases/tag/v0.1.0
