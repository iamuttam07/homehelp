package com.uel.homehelp.booking;

import java.math.BigDecimal;

/** Query result: one of a provider's bookings and its payment, for the earnings summary. */
record EarningsLine(BookingStatus status, BigDecimal amount, BigDecimal refundedAmount, String currency) {
}
