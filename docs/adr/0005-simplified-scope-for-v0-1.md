# 5. Simplified scope for v0.1

- **Status:** Accepted
- **Date:** 2026-11-23

## Context

The original plan had 32 steps, including dispatch offers that providers accept or reject, a real payment gateway with webhooks and payouts, live notifications over server-sent events, email, rate limiting, audit logging, and metrics. HomeHelp is an educational project, and a separate frontend still has to be built. After Step 19, the remaining backend work was cut down so time can go to the frontend.

## Decision

Keep these, in their simplest useful form:

- **Instant assignment.** A slot hold reserves the **nearest** free provider who offers the service and covers the address; the booking is confirmed with that provider straight away. Providers don't accept or reject jobs; they can only cancel.
- **Simulated payments.** A booking is marked paid when created. Cancellations refund in full, except late customer cancellations (within 24 hours), which keep a 25% fee for the provider. Providers see earnings after a 20% commission. No gateway, webhooks, ledger, or payouts.
- **Polled notifications.** Booking changes, provider approval, and reviews create rows in a `notifications` table; the frontend polls list and unread-count endpoints.
- **Reviews.** One 1-5 rating per completed booking, and an average per provider.
- **Frontend readiness.** CORS for the frontend's origin, optional demo data, and a frontend API guide.

Leave out, for now:

- Dispatch offers with expiry and accept/reject (Step 23); a provider cancellation just cancels the booking.
- A pluggable ranking framework (nearest-first is built in).
- A real payment gateway, webhooks, payouts (Steps 25-27 beyond the simulation).
- Server-sent events, and email via MailHog (Step 30).
- Rate limiting, audit logging, and metrics (Step 31).
- A controllable test clock; time-based rules are tested with bookings placed relative to now.

## Consequences

- The backend is smaller and easier to follow, and the frontend can start with every main flow available.
- Providers can't turn down new jobs, and nobody steps in when a provider cancels; customers rebook.
- Payment amounts are realistic, but no money moves. Replacing `PaymentService` with a gateway integration later would touch booking creation and cancellation only.
- The frontend has to poll for notifications, so they arrive with a short delay.
- Without rate limiting, login and registration can be hammered; that must be added before any public deployment.
- Any dropped item can be added later in a new ADR that supersedes the relevant part of this one.
