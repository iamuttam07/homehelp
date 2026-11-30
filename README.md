# HomeHelp Backend

[![CI](https://github.com/iamuttam07/homehelp/actions/workflows/ci.yml/badge.svg)](https://github.com/iamuttam07/homehelp/actions/workflows/ci.yml)

The API for **HomeHelp**, an open-source, learning-focused home services marketplace. Customers book services such as cleaning, plumbing, or salon-at-home, and verified professionals accept and complete the jobs.

> **Status:** v0.1.0, feature-complete for learning purposes. Not production-ready.
> HomeHelp is an independent educational project. It is not affiliated with any commercial service marketplace.
> The web frontend lives in a separate repository; see the [frontend API guide](docs/frontend-api-guide.md).

## Tech stack

- Java 21, Spring Boot 4, Maven (wrapper included)
- PostgreSQL + PostGIS, Redis
- Docker Compose for local infrastructure

## Features

- **Accounts:** registration, JWT login with rotating refresh tokens, customer / provider / admin roles
- **Catalog:** categories and services, public browsing with filters and pagination
- **Provider onboarding:** skills, service area (PostGIS), weekly availability, admin approval
- **Booking:** available slots, 10-minute slot holds (Redis), bookings with a status flow, cancellation and rescheduling rules
- **Matching:** the nearest free provider who offers the service and covers the address
- **Payments (simulated):** paid on booking, refunds with a late-cancellation fee, provider earnings after commission
- **Reviews and notifications:** ratings for completed jobs, in-app notifications for booking changes

What was deliberately left out, and why, is in [ADR 0005](docs/adr/0005-simplified-scope-for-v0-1.md).

## Getting started

### Prerequisites

- Java 21
- Docker (Desktop) running — used for local services and by the tests

### 1. Start local infrastructure

```bash
cp .env.example .env
docker compose up -d
```

| Service | Purpose | Default address |
|---|---|---|
| PostgreSQL + PostGIS | Main database | `localhost:5432` |
| Redis | Slot holds | `localhost:6379` |
| MailHog | Catches outgoing email (not used in v0.1; kept for a later email feature) | SMTP `localhost:1025`, UI http://localhost:8025 |

Stop with `docker compose down` (add `-v` to wipe data).

### 2. Run the API

```bash
./mvnw spring-boot:run      # http://localhost:8080
./mvnw test                 # run tests
```

The app connects to the Postgres started by `docker compose` and Flyway applies any pending migrations on startup.
Check it is running: http://localhost:8080/actuator/health should return `{"status":"UP"}`.

Tests don't need `docker compose`: they start their own throwaway PostGIS and Redis containers via Testcontainers.

### Configuration

| Variable | Default | Notes |
|---|---|---|
| `JWT_SECRET` | a development-only value | **Set this outside local development.** At least 32 bytes, e.g. `openssl rand -base64 48`. |
| `JWT_ACCESS_TOKEN_TTL` | `15m` | |
| `JWT_REFRESH_TOKEN_TTL` | `14d` | |
| `HOMEHELP_ADMIN_EMAIL` / `HOMEHELP_ADMIN_PASSWORD` | unset | Creates the first admin at startup (see below) |
| `SLOT_HOLD_TTL` | `10m` | How long a slot hold lasts |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Browser origins allowed to call the API (comma-separated) |
| `HOMEHELP_DEMO_DATA` | `false` | `true` creates demo accounts and data once (local development only) |

### First admin account

Admins can't self-register. To create the first one, set both variables when starting the API:

```bash
HOMEHELP_ADMIN_EMAIL=admin@example.com HOMEHELP_ADMIN_PASSWORD='choose-a-long-password' ./mvnw spring-boot:run
```

It is created only if no account with that email exists, and an existing account is never changed. The password must be at least 12 characters. After the first start the variables can be removed.

### Testing with Postman

[docs/postman](docs/postman) has collections that exercise the API end to end: provider onboarding (Step 15), slot search (Step 16), and holds, bookings, rescheduling, and cancelling (Steps 17-19). Import one into Postman and run it with the Collection Runner. Each run creates its own users, and the ones that approve providers need the API started with the admin variables (see "First admin account").

### Continuous integration

GitHub Actions (`.github/workflows/ci.yml`) runs `./mvnw verify` on every push to `main` and on every pull request, using Java 21. Test reports are uploaded as an artifact when a run fails.

### Working on the frontend

The web frontend lives in its own repository. See [docs/frontend-api-guide.md](docs/frontend-api-guide.md) for how it should use this API (auth and token refresh, flows, errors, time zones, generating a TypeScript client).

```bash
HOMEHELP_DEMO_DATA=true ./mvnw spring-boot:run
```

- **CORS:** the API accepts browser requests from `http://localhost:5173` (Vite). Set `CORS_ALLOWED_ORIGINS` for other origins (comma-separated).
- **Demo data:** `HOMEHELP_DEMO_DATA=true` creates demo accounts and bookings once, all with the password `demo-password`: `demo.customer@homehelp.dev`, `demo.plumber@homehelp.dev`, `demo.cleaner@homehelp.dev`, `demo.pending@homehelp.dev` (awaiting review), and `demo.admin@homehelp.dev`. Only for local development.

### Database migrations

Schema changes live in `src/main/resources/db/migration` as versioned SQL files (`V1__...sql`, `V2__...sql`).
Never edit a migration after it has been committed; add a new one instead.

The catalog starts with 6 categories and 18 services (migration `V7__seed_catalog.sql`), so a fresh database is ready to browse.

## API

### Interactive docs (Swagger UI)

With the API running, open **http://localhost:8080/swagger-ui.html**.

1. Run `POST /api/auth/login` there and copy the `accessToken` from the response.
2. Click **Authorize** (top right) and paste the token (without "Bearer").
3. Try any endpoint. The token is remembered when you reload the page.

The machine-readable OpenAPI spec is at http://localhost:8080/v3/api-docs (useful for generating a frontend client).
Set `API_DOCS_ENABLED=false` to turn both off, for example in production.

### Errors

Every error, including 401 and 403, is returned as a [problem detail](https://www.rfc-editor.org/rfc/rfc9457) (`application/problem+json`):

```json
{
  "type": "urn:homehelp:problem:validation-failed",
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid.",
  "instance": "/api/auth/register",
  "errors": [
    { "field": "email", "message": "must be a well-formed email address" }
  ]
}
```

`type` is stable, so clients should switch on it rather than on `title` or `detail`.

| `type` (after `urn:homehelp:problem:`) | Status | When |
|---|---|---|
| `validation-failed` | 400 | Invalid fields; see `errors` |
| `malformed-request` | 400 | Body missing or not valid JSON |
| `invalid-parameter` | 400 | Bad path or query parameter, e.g. an id that isn't a UUID |
| `unauthorized` / `invalid-token` | 401 | No access token / invalid or expired token |
| `invalid-credentials` / `invalid-refresh-token` | 401 | Login or refresh failed |
| `forbidden` | 403 | Logged in, but the role isn't allowed |
| `*-not-found` (e.g. `address-not-found`) | 404 | Doesn't exist, or belongs to someone else |
| `invalid-date`, `invalid-time-zone`, `invalid-price-range`, `same-time` | 400 | A parameter is outside what's allowed |
| `unknown-services`, `invalid-availability` | 400 | Provider skills or hours break a rule; see `unknownSlugs` / `problems` |
| `email-already-registered`, `address-limit-reached`, `already-reviewed` | 409 | Something already exists or a limit is reached |
| `onboarding-conflict`, `profile-incomplete` | 409 | Provider onboarding step not allowed now; see `currentStatus` / `missing` |
| `slot-unavailable` | 409 | The chosen time was taken; refresh the slots |
| `invalid-booking-transition`, `booking-already-started`, `too-early-to-start`, `too-late-to-reschedule`, `reschedule-limit-reached`, `booking-not-completed` | 409 | A booking rule; see the Bookings section |
| `concurrent-update` | 409 | Someone else changed the item at the same time; reload and retry |
| `data-conflict` | 409 | A database constraint rejected the change |
| `internal-error` | 500 | Unexpected; includes an `errorId` that is also in the server log |

### Access rules

| Path | Who |
|---|---|
| `/api/auth/register`, `/api/auth/login`, `/api/auth/refresh`, `/api/auth/logout`, `GET /api/catalog/**`, `/actuator/health`, `/actuator/info`, Swagger UI | Anyone |
| `/api/admin/**` | `ADMIN` only |
| `/api/provider/**` (singular) | `PROVIDER` only |
| Everything else | Any logged-in user |

Without a token you get `401`; with a token but the wrong role, `403`.
Access tokens last 15 minutes and refresh tokens 14 days (see [ADR 0003](docs/adr/0003-jwt-access-and-rotating-refresh-tokens.md)).

### Register

`POST /api/auth/register`

```json
{
  "email": "asha.patel@example.com",
  "password": "correct-horse-1",
  "fullName": "Asha Patel",
  "phone": "+447700900123",
  "role": "CUSTOMER"
}
```

- `role` is `CUSTOMER` or `PROVIDER`. Admin accounts can't be self-registered.
- `password` is 8 to 72 characters and is stored as a BCrypt hash.
- `phone` is optional, in international format.
- Emails are case-insensitive and stored in lower case.

| Response | When |
|---|---|
| `201 Created` with the new user (no password) | Success |
| `400 Bad Request` | Missing or invalid fields |
| `409 Conflict` | An account with this email already exists |

### Log in

`POST /api/auth/login` with `{"email": "...", "password": "..."}` returns:

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "refreshToken": "q3Jt...",
  "refreshExpiresIn": 1209600
}
```

Send the access token on every other request:

```
Authorization: Bearer <accessToken>
```

Wrong email or password returns `401` (the response doesn't say which).

### Refresh and log out

| Endpoint | Body | Result |
|---|---|---|
| `POST /api/auth/refresh` | `{"refreshToken": "..."}` | `200` with a new access **and** refresh token. The old refresh token stops working. |
| `POST /api/auth/logout` | `{"refreshToken": "..."}` | `204`. The refresh token is revoked. |

Refresh tokens are single-use. Reusing an old one revokes all of that user's sessions, so they must log in again.

### Current user

| Endpoint | Body | Result |
|---|---|---|
| `GET /api/users/me` | | The logged-in user |
| `PUT /api/users/me` | `{"fullName": "...", "phone": "+44..."}` | Updated user. Omitting `phone` removes it. Email and role can't be changed here. |

### Addresses

Any logged-in user can manage their own addresses, up to **10** per user (adding an 11th returns `409 Address limit reached`). Other users' addresses always return `404`.

| Endpoint | Result |
|---|---|
| `GET /api/users/me/addresses` | All addresses, default first |
| `POST /api/users/me/addresses` | `201` with the new address. The first address becomes the default. |
| `GET /api/users/me/addresses/{id}` | One address |
| `PUT /api/users/me/addresses/{id}` | Replaces the address fields |
| `PUT /api/users/me/addresses/{id}/default` | Makes it the default (the previous default stops being one) |
| `DELETE /api/users/me/addresses/{id}` | `204`. If it was the default, the oldest remaining address becomes the default. |

```json
{
  "label": "Home",
  "line1": "12 Brick Lane",
  "line2": "Flat 3",
  "city": "London",
  "postcode": "E1 6AN",
  "countryCode": "GB",
  "latitude": 51.5202,
  "longitude": -0.0716
}
```

`label` and `line2` are optional. The client supplies the coordinates (for example from a map). The database derives a PostGIS `location` from them for distance queries (see [ADR 0004](docs/adr/0004-store-coordinates-with-generated-postgis-location.md)).

### Catalog (public)

No login needed. Only active categories and services are shown.

| Endpoint | Result |
|---|---|
| `GET /api/catalog/categories` | Categories in display order, each with `serviceCount` |
| `GET /api/catalog/categories/{slug}` | One category, e.g. `plumbing` |
| `GET /api/catalog/services` | A page of services (filters below) |
| `GET /api/catalog/services/{slug}` | One service, e.g. `leak-repair` |

Service search parameters (all optional, combined with AND):

| Parameter | Example | Meaning |
|---|---|---|
| `category` | `plumbing` | Category slug |
| `q` | `repair` | Text in the name or description, case-insensitive |
| `minPrice` / `maxPrice` | `20` / `100` | Base price range, inclusive |
| `maxDuration` | `60` | Longest duration in minutes |
| `sort` | `price_asc` | `name` (default), `price_asc`, `price_desc`, `duration` |
| `page` / `size` | `0` / `20` | Zero-based page; 1 to 50 per page |

```bash
curl -s "http://localhost:8080/api/catalog/services?category=cleaning&maxPrice=100&sort=price_asc" | jq
```

Paginated responses use the same shape everywhere:

```json
{ "items": [ ... ], "page": 0, "size": 20, "totalItems": 18, "totalPages": 1, "hasNext": false }
```

### Provider profile

Providers only (`/api/provider/**`). A profile is created automatically when someone registers as a provider.

| Endpoint | Body | Result |
|---|---|---|
| `GET /api/provider/profile` | | The provider's profile |
| `PUT /api/provider/profile` | `{"bio": "...", "yearsOfExperience": 12}` | Updated profile. `bio` up to 1000 characters, experience 0 to 60. |

### Provider skills

Which catalog services a provider offers. Providers only.

| Endpoint | Body | Result |
|---|---|---|
| `GET /api/provider/skills` | | My skills, in catalog order. Services that were deactivated are left out. |
| `PUT /api/provider/skills` | `{"serviceSlugs": ["leak-repair", "boiler-service"]}` | Replaces **all** skills (an empty list removes them). Up to 20; duplicates and letter case are ignored. |

Unknown or inactive slugs return `400 unknown-services` with an `unknownSlugs` list, and the existing skills are left unchanged.

### Provider service area

Where a provider travels to work: everything within `radiusKm` of a base point. Providers only.

| Endpoint | Body | Result |
|---|---|---|
| `GET /api/provider/service-area` | | The area, or `404 service-area-not-found` until it's set |
| `PUT /api/provider/service-area` | `{"latitude": 51.5202, "longitude": -0.0716, "radiusKm": 5}` | Sets or replaces the area. Radius 1 to 50 km. |

As with addresses, the database derives a PostGIS `base_location` from the coordinates, ready for distance-based matching.

### Provider availability

Weekly working hours, in the provider's time zone. Providers only.

| Endpoint | Result |
|---|---|
| `GET /api/provider/availability` | The week, sorted by day and start time. New providers have no windows and `Europe/London`. |
| `PUT /api/provider/availability` | Replaces the **whole week** (an empty `windows` list means not available) |

```json
{
  "timeZone": "Europe/London",
  "windows": [
    { "dayOfWeek": "MONDAY",   "start": "09:00", "end": "12:00" },
    { "dayOfWeek": "MONDAY",   "start": "14:00", "end": "18:00" },
    { "dayOfWeek": "SATURDAY", "start": "10:00", "end": "14:00" }
  ]
}
```

Rules: times are `HH:mm` on quarter hours; each window ends after it starts on the same day (no overnight windows); windows on the same day can touch but not overlap; up to 4 per day; `timeZone` is an IANA id. A rule break returns `400 invalid-availability` with a `problems` list naming every issue, and the existing week is left unchanged.

### Provider onboarding and approval

A provider fills in skills, service area, and availability, then submits for review. Only `APPROVED` providers will receive jobs.

```
ONBOARDING ──submit──► PENDING_REVIEW ──approve──► APPROVED
                            │
                            └──reject (reason)──► REJECTED ──fix and submit──► PENDING_REVIEW
```

| Endpoint | Who | Result |
|---|---|---|
| `GET /api/provider/onboarding` | Provider | Status, a checklist (`skills`, `serviceArea`, `availability`), `canSubmit`, and the rejection reason if any |
| `POST /api/provider/onboarding/submit` | Provider | `PENDING_REVIEW`. `409 profile-incomplete` lists what's `missing`; `409 onboarding-conflict` if already submitted or approved. |
| `GET /api/admin/providers?status=PENDING_REVIEW` | Admin | Providers with that status (default: the review queue), oldest submission first, paginated |
| `GET /api/admin/providers/{id}` | Admin | Full profile: contact details, bio, skills, service area, availability |
| `POST /api/admin/providers/{id}/approve` | Admin | `APPROVED`. Only from `PENDING_REVIEW`, otherwise `409`. |
| `POST /api/admin/providers/{id}/reject` | Admin | `{"reason": "..."}` (required, shown to the provider). Only from `PENDING_REVIEW`. |

### Available slots

`GET /api/slots?service=leak-repair&date=2026-11-30&addressId={id}&timeZone=Europe/London` (logged in; the address must be yours)

Returns the times on that date when at least one provider can do the job:

```json
{
  "service": { "slug": "leak-repair", "name": "Leak repair", "durationMinutes": 60 },
  "date": "2026-11-30",
  "timeZone": "Europe/London",
  "addressId": "…",
  "slots": [
    { "start": "2026-11-30T09:00:00Z", "end": "2026-11-30T10:00:00Z", "availableProviders": 2 }
  ]
}
```

A provider counts when they are `APPROVED`, offer the service, cover the address with their service area, and are working for the whole job.

- Slots start every 30 minutes on the clock (:00 and :30). A job never spans two windows, even touching ones.
- At least 2 hours' notice; dates from today up to 30 days ahead (otherwise `400 invalid-date`).
- `timeZone` (default `Europe/London`) is the zone of `date` and of the returned times. Region ids only; fixed offsets like `+01:00` are rejected because they ignore daylight saving.
- Provider hours are converted from their own time zone, with correct lengths across clock changes.
- Times held by other customers or already booked are left out (your own hold still shows).

### Slot holds

While a customer finishes booking, their chosen slot is held for them for **10 minutes**: one free provider is reserved, and the time disappears from other customers' slot lists. Holds live in Redis and expire on their own.

| Endpoint | Result |
|---|---|
| `POST /api/slot-holds` | `{"service": "leak-repair", "addressId": "…", "start": "2026-11-30T09:00:00Z"}` → `201` with `holdId`, `start`, `end`, `expiresAt`. `409 slot-unavailable` if no provider is free any more. |
| `GET /api/slot-holds/current` | My active hold, or `404` |
| `DELETE /api/slot-holds/{id}` | `204`. Frees the time straight away. |

- `start` must be a value returned by `GET /api/slots`.
- The **nearest** free provider to the address is reserved (ties broken by id).
- Each customer has one hold; holding another slot replaces it (even if the times overlap).
- Two customers can never hold the same provider at the same time: the claim runs as one atomic Redis script.
- The provider isn't revealed until the booking is confirmed.
- `SLOT_HOLD_TTL` changes the hold length (default `10m`).

### Bookings

A booking is made from a slot hold and keeps a copy of the service, price, and address, so later catalog changes or a deleted address never change it.

```
CONFIRMED ──provider starts──► IN_PROGRESS ──provider completes──► COMPLETED
    │                               │
    └──cancel──► CANCELLED ◄──admin─┘
```

| Endpoint | Who | Result |
|---|---|---|
| `POST /api/bookings` | Customer | `{"holdId": "…", "notes": "…"}` → `201 CONFIRMED`; the hold is used up. `409 slot-unavailable` if the provider was lost meanwhile. |
| `GET /api/bookings?status=` | Customer | My bookings, soonest first |
| `GET /api/bookings/{id}` | Customer, provider, or admin | One booking with its full `history` (others get `404`) |
| `POST /api/bookings/{id}/cancel` | Customer | Optional `{"reason"}` |
| `GET /api/bookings/{id}/slots?date=` | Customer | Times this booking could move to (its own time counts as free) |
| `POST /api/bookings/{id}/reschedule` | Customer | `{"start": "…"}` (a time from `GET /api/bookings/{id}/slots`) |
| `GET /api/provider/bookings?status=` | Provider | My jobs, with the customer's name and phone |
| `GET /api/provider/earnings` | Provider | Earnings summary (see Payments) |
| `POST /api/provider/bookings/{id}/start` | Provider | From 30 minutes before the booked time |
| `POST /api/provider/bookings/{id}/complete` | Provider | Only once started |
| `POST /api/provider/bookings/{id}/cancel` | Provider | `{"reason"}` required |
| `GET /api/admin/bookings?status=` | Admin | All bookings, soonest first, with customer and provider |
| `POST /api/admin/bookings/{id}/cancel` | Admin | `{"reason"}` required; also works for jobs in progress |

**Cancellation and rescheduling rules**

- Customers and providers can cancel a `CONFIRMED` booking until its start time. A customer cancelling within **24 hours** of the start is marked `late` and pays a 25% fee (see Payments).
- Admins can also cancel a job that is `IN_PROGRESS`.
- Customers can reschedule a `CONFIRMED` booking until **24 hours** before it starts, at most **twice**. The same provider is kept when they're free at the new time; otherwise another eligible provider takes it.
- A provider can never have two active bookings that overlap: the database enforces this with an exclusion constraint, whatever code path writes the booking.
- Rule breaks return `409` with a specific `type`: `invalid-booking-transition`, `booking-already-started`, `too-early-to-start`, `too-late-to-reschedule`, `reschedule-limit-reached`.

### Payments (simulated)

There is no payment gateway: payments are simulated so the full money flow can be shown in the UI. Every booking has a `payment` section:

```json
"payment": { "status": "PARTIALLY_REFUNDED", "amount": 75.00, "refundedAmount": 56.25,
             "currency": "GBP", "reference": "sim_9f2c…", "paidAt": "…", "refundedAt": "…" }
```

| What happens | Payment |
|---|---|
| Booking created | `PAID` in full |
| Customer cancels more than 24 hours ahead | `REFUNDED` in full |
| Customer cancels within 24 hours | `PARTIALLY_REFUNDED`: a **25%** late fee is kept, the rest refunded |
| Provider or admin cancels | `REFUNDED` in full |

`GET /api/provider/earnings` (providers) sums up a provider's money: completed jobs plus late-cancellation fees (`earnedAmount`), minus **20%** platform commission (`netEarnings`), and paid jobs that aren't done yet (`upcomingAmount`).

### Reviews

| Endpoint | Who | Result |
|---|---|---|
| `POST /api/bookings/{id}/review` | The booking's customer | `{"rating": 5, "comment": "…"}` (rating 1-5, comment optional) → `201`. Only for `COMPLETED` bookings (`409 booking-not-completed`), once per booking (`409 already-reviewed`). |
| `GET /api/bookings/{id}/review` | Customer, provider, or admin | The review, or `404 review-not-found` |
| `GET /api/providers/{id}/reviews` | Anyone logged in | `averageRating` (one decimal, `null` until the first review), `reviewCount`, and the reviews newest first (customer's first name only) |

The provider gets a `REVIEW_RECEIVED` notification.

### Notifications

In-app messages about bookings and onboarding. The frontend polls them (there's no live stream).

| Endpoint | Result |
|---|---|
| `GET /api/notifications?unreadOnly=false` | My notifications, newest first, paginated: `type`, `title`, `body`, `bookingId`, `read`, `createdAt` |
| `GET /api/notifications/unread-count` | `{"count": 3}`, for a badge |
| `POST /api/notifications/{id}/read` | `204`; safe to repeat. `404` if it isn't mine. |
| `POST /api/notifications/read-all` | `{"updated": 3}` |

Everyone involved in a change is notified, except the person who made it:

| Change | Notified | `type` |
|---|---|---|
| Booking created | Provider | `BOOKING_CREATED` |
| Rescheduled | Provider (`BOOKING_RESCHEDULED`); if it moved, the new provider (`BOOKING_CREATED`) and the old one (`BOOKING_REASSIGNED`) | |
| Job started / completed | Customer | `BOOKING_STARTED` / `BOOKING_COMPLETED` |
| Cancelled | The other side; both if an admin cancelled. Includes the reason. | `BOOKING_CANCELLED` |
| Provider approved / rejected | Provider (with the reason) | `PROVIDER_APPROVED` / `PROVIDER_REJECTED` |
| Booking reviewed | Provider | `REVIEW_RECEIVED` |

Times inside the message text are in London time; use `bookingId` with `GET /api/bookings/{id}` for exact times.

## Project layout

```
src/main/java/com/uel/homehelp/   application code, one package per feature
  auth/                           login, tokens, security rules
  user/                           accounts, registration, current user
  address/                        user addresses
  provider/                       provider profiles
  catalog/                        service categories and services
  booking/                        slots, holds, bookings, rescheduling, simulated payments
  review/                         ratings and reviews
  notification/                   in-app notifications
  demo/                           optional demo data for frontend work
  common/                         shared helpers, error handling, OpenAPI config
src/main/resources/               configuration
src/main/resources/db/migration/  Flyway SQL migrations
src/test/java/com/uel/homehelp/   tests
compose.yaml                      local Postgres, Redis, MailHog
.github/workflows/ci.yml          CI build and tests
.github/ISSUE_TEMPLATE/           issue templates (plus PR template in .github/)
docs/adr/                         architecture decision records
docs/frontend-api-guide.md        how the frontend should use the API
docs/postman/                     Postman collections
```

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for setup, branch naming, the migration rules, and how releases are made.
Design decisions are recorded in [docs/adr](docs/adr), and changes per version in [CHANGELOG.md](CHANGELOG.md).

## License

[MIT](LICENSE)
