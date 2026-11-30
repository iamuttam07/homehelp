package com.uel.homehelp.booking;

import java.util.UUID;

/** The basics of a booking, for features outside this package (e.g. reviews). */
public record BookingInfo(UUID id, UUID customerId, UUID providerId, BookingStatus status, String serviceName) {
}
