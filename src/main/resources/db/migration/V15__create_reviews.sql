-- V15: customer reviews of completed bookings, one per booking.
CREATE TABLE reviews (
    id          UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    booking_id  UUID          NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    customer_id UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    provider_id UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    service_name VARCHAR(120) NOT NULL,
    rating      INTEGER       NOT NULL,
    comment     VARCHAR(1000),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT uq_reviews_booking UNIQUE (booking_id),
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5)
);

-- A provider's reviews, newest first, and their average.
CREATE INDEX ix_reviews_provider_created ON reviews (provider_id, created_at DESC);
