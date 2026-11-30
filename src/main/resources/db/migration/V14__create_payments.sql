-- V14: simulated payments, one per booking. There is no real gateway: a booking is
-- paid in full when it's created, and cancellations refund all or part of it.
CREATE TABLE payments (
    id              UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id      UUID           NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    reference       VARCHAR(40)    NOT NULL,
    amount          NUMERIC(10, 2) NOT NULL,
    currency        VARCHAR(3)     NOT NULL,
    status          VARCHAR(20)    NOT NULL,
    refunded_amount NUMERIC(10, 2) NOT NULL DEFAULT 0,
    paid_at         TIMESTAMPTZ    NOT NULL,
    refunded_at     TIMESTAMPTZ,

    CONSTRAINT uq_payments_booking UNIQUE (booking_id),
    CONSTRAINT uq_payments_reference UNIQUE (reference),
    CONSTRAINT ck_payments_amounts CHECK (amount >= 0 AND refunded_amount >= 0 AND refunded_amount <= amount),
    -- The status always matches how much was refunded.
    CONSTRAINT ck_payments_status CHECK (
        (status = 'PAID' AND refunded_amount = 0)
        OR (status = 'PARTIALLY_REFUNDED' AND refunded_amount > 0 AND refunded_amount < amount)
        OR (status = 'REFUNDED' AND refunded_amount = amount AND amount > 0))
);

-- Bookings made before payments existed: paid, and fully refunded if cancelled.
INSERT INTO payments (booking_id, reference, amount, currency, status, refunded_amount, paid_at, refunded_at)
SELECT id,
       'sim_' || replace(id::text, '-', ''),
       price_amount,
       currency,
       CASE WHEN status = 'CANCELLED' AND price_amount > 0 THEN 'REFUNDED' ELSE 'PAID' END,
       CASE WHEN status = 'CANCELLED' AND price_amount > 0 THEN price_amount ELSE 0 END,
       created_at,
       CASE WHEN status = 'CANCELLED' AND price_amount > 0 THEN cancelled_at END
FROM bookings;
