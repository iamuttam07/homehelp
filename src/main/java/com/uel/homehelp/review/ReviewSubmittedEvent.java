package com.uel.homehelp.review;

import java.util.UUID;

/** Published inside the transaction when a customer reviews a booking. */
public record ReviewSubmittedEvent(UUID providerId, UUID bookingId, int rating, String serviceName) {
}
