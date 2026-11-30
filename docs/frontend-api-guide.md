# HomeHelp API guide for the frontend

Everything the React app needs to talk to this backend. The full, always-current reference is the OpenAPI spec (Swagger UI at http://localhost:8080/swagger-ui.html, JSON at http://localhost:8080/v3/api-docs); this guide explains how the pieces fit together.

## 1. Running the backend for frontend work

```bash
docker compose up -d
HOMEHELP_DEMO_DATA=true ./mvnw spring-boot:run
```

- API base URL: `http://localhost:8080`
- CORS allows `http://localhost:5173` (Vite's default). For another origin, start the API with `CORS_ALLOWED_ORIGINS=http://localhost:3000` (comma-separate several).
- `HOMEHELP_DEMO_DATA=true` creates demo accounts once (password `demo-password` for all):

| Email | Role | What's there |
|---|---|---|
| `demo.customer@homehelp.dev` | Customer | Home address in Shoreditch, one completed (reviewed) booking, one upcoming booking |
| `demo.plumber@homehelp.dev` | Provider, approved | Plumbing skills, Mon-Sat 09:00-17:00, 5-star review, earnings |
| `demo.cleaner@homehelp.dev` | Provider, approved | Cleaning skills, Mon-Fri 08:00-16:00, the upcoming booking |
| `demo.pending@homehelp.dev` | Provider, pending review | Shows up in the admin review queue |
| `demo.admin@homehelp.dev` | Admin | Provider approval, booking cancellation |

## 2. Generating a typed client

The OpenAPI spec describes every endpoint and shape. For example, with [openapi-typescript](https://openapi-ts.dev):

```bash
npx openapi-typescript http://localhost:8080/v3/api-docs -o src/api/schema.d.ts
```

Regenerate whenever the backend changes.

## 3. Authentication

1. `POST /api/auth/login` with `{"email", "password"}` returns:
   ```json
   { "accessToken": "eyJ…", "tokenType": "Bearer", "expiresIn": 900,
     "refreshToken": "q3Jt…", "refreshExpiresIn": 1209600 }
   ```
2. Send `Authorization: Bearer <accessToken>` on every other request.
3. The access token lasts **15 minutes**. On `401` with `type` `…:invalid-token`, call `POST /api/auth/refresh` with `{"refreshToken"}` **once**, store **both** new tokens, and retry the request. If refresh also fails, send the user to the login page.
4. Refresh tokens are **single-use**: never refresh twice with the same token (e.g. from two tabs at once); reusing an old one logs the user out everywhere. Put refreshing behind a single shared promise.
5. Log out with `POST /api/auth/logout` `{"refreshToken"}`, then drop both tokens.

`GET /api/users/me` returns the user, including `role` (`CUSTOMER`, `PROVIDER`, `ADMIN`) to choose which screens to show. Registration (`POST /api/auth/register`) doesn't log in; call login afterwards.

## 4. Errors

Every error is `application/problem+json`:

```json
{ "type": "urn:homehelp:problem:validation-failed", "title": "Validation failed", "status": 400,
  "detail": "One or more fields are invalid.", "instance": "/api/auth/register",
  "errors": [ { "field": "email", "message": "must be a well-formed email address" } ] }
```

- Switch on `type`, not on `title`/`detail` (those are for people).
- `errors[]` (validation) maps straight onto form fields.
- Some problems carry extra fields, e.g. `unknownSlugs`, `missing`, `problems`, `currentStatus`, `limit`.
- `500` responses include an `errorId`; show it so users can report it.

The README lists all `type` values.

## 5. Common shapes

- **Pages:** `{ "items": [...], "page": 0, "size": 20, "totalItems": 42, "totalPages": 3, "hasNext": true }`. Request with `?page=0&size=20` (max 50).
- **Times:** ISO 8601 with an offset, e.g. `2026-11-30T09:00:00Z`. Booking-related endpoints accept `?timeZone=Europe/London` (the default) and return times in that zone; send the user's IANA zone (`Intl.DateTimeFormat().resolvedOptions().timeZone`).
- **Money:** `{ "amount": 75.00, "currency": "GBP" }`. Format with `Intl.NumberFormat`.
- **Ids:** UUID strings.

## 6. Customer flows

### Browse (no login needed)

- `GET /api/catalog/categories` (with `serviceCount`, `icon`)
- `GET /api/catalog/services?category=&q=&minPrice=&maxPrice=&maxDuration=&sort=&page=&size=`
- `GET /api/catalog/services/{slug}`

### Book a service

```
addresses → slots → hold → book
```

1. **Address:** `GET /api/users/me/addresses` (default first). If empty, `POST` one; the client supplies `latitude`/`longitude` (e.g. from a map or geocoder).
2. **Slots:** `GET /api/slots?service={slug}&date=YYYY-MM-DD&addressId={id}&timeZone={zone}` → `slots[]` with `start`, `end`, `availableProviders`. Dates: today to 30 days ahead; slots need 2 hours' notice.
3. **Hold:** `POST /api/slot-holds` `{"service", "addressId", "start"}` with a `start` from step 2. Holds last **10 minutes** (`expiresAt`); show a countdown. `409 slot-unavailable` means someone else just took it: refresh the slots. Holding again replaces the previous hold.
4. **Book:** `POST /api/bookings` `{"holdId", "notes"}` → the booking (`CONFIRMED`, paid). If the hold expired, you get `404 slot-hold-not-found`: start again from step 2.

### Manage bookings

- `GET /api/bookings?status=` (soonest first); `GET /api/bookings/{id}` adds `history`.
- Cancel: `POST /api/bookings/{id}/cancel` `{"reason"}` (optional). Within 24 hours of the start, `cancellation.late` is true and 25% is kept (`payment.refundedAmount`). Tell the user before they confirm.
- Reschedule: get times with `GET /api/bookings/{id}/slots?date=&timeZone=` (the booking's own location and duration; its current time counts as free), then `POST /api/bookings/{id}/reschedule` `{"start"}`. Allowed until 24 hours before, at most twice.
- Review once completed: `POST /api/bookings/{id}/review` `{"rating": 1-5, "comment"}`.
- Provider rating: `GET /api/providers/{providerId}/reviews`.

## 7. Provider flows

1. **Onboarding:** `GET /api/provider/onboarding` → `status` and a `checklist` of `skills`, `serviceArea`, `availability`. Fill each in:
   - `PUT /api/provider/skills` `{"serviceSlugs": [...]}`
   - `PUT /api/provider/service-area` `{"latitude", "longitude", "radiusKm"}`
   - `PUT /api/provider/availability` `{"timeZone", "windows": [{"dayOfWeek", "start", "end"}]}`
   - then `POST /api/provider/onboarding/submit`. If `REJECTED`, show `rejectionReason`; they can fix and resubmit.
2. **Jobs:** `GET /api/provider/bookings?status=`; `POST /api/provider/bookings/{id}/start` (from 30 minutes before), `/complete`, `/cancel` `{"reason"}`.
3. **Earnings:** `GET /api/provider/earnings`.

## 8. Admin flows

- Review queue: `GET /api/admin/providers?status=PENDING_REVIEW`; detail `GET /api/admin/providers/{id}`; `POST …/approve` or `…/reject` `{"reason"}`.
- Bookings: list with `GET /api/admin/bookings?status=` (soonest first); one with `GET /api/bookings/{id}`; cancel with `POST /api/admin/bookings/{id}/cancel` `{"reason"}`.

## 9. Notifications

Poll (e.g. every 30-60 seconds while the app is open):

- `GET /api/notifications/unread-count` → `{"count"}` for the badge
- `GET /api/notifications?unreadOnly=` for the list; `bookingId` links to `GET /api/bookings/{id}`
- `POST /api/notifications/{id}/read`, `POST /api/notifications/read-all`
