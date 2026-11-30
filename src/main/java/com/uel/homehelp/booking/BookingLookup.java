package com.uel.homehelp.booking;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Read-only access to bookings for other packages. */
@Component
public class BookingLookup {

	private final BookingRepository bookings;

	BookingLookup(BookingRepository bookings) {
		this.bookings = bookings;
	}

	@Transactional(readOnly = true)
	public Optional<BookingInfo> find(UUID bookingId) {
		return this.bookings.findById(bookingId)
			.map((b) -> new BookingInfo(b.getId(), b.getCustomerId(), b.getProviderId(), b.getStatus(),
					b.getServiceName()));
	}

}
