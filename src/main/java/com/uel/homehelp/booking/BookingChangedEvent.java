package com.uel.homehelp.booking;

import java.time.Instant;
import java.util.UUID;

import com.uel.homehelp.user.Role;

/**
 * Published inside the transaction whenever a booking changes, for listeners such as
 * notifications.
 *
 * @param previousProviderId the provider before a reschedule moved the job, or null
 * @param reason the cancellation reason, if any
 */
public record BookingChangedEvent(UUID bookingId, BookingEventType type, UUID customerId, UUID providerId,
		UUID previousProviderId, Role actorRole, String serviceName, Instant startAt, String reason) {
}
