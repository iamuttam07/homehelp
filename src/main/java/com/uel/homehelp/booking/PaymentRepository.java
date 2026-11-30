package com.uel.homehelp.booking;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface PaymentRepository extends JpaRepository<Payment, UUID> {

	Optional<Payment> findByBookingId(UUID bookingId);

	List<Payment> findByBookingIdIn(Collection<UUID> bookingIds);

	/** A provider's bookings with their payments, for the earnings summary. */
	@Query("""
			select new com.uel.homehelp.booking.EarningsLine(b.status, p.amount, p.refundedAmount, p.currency)
			from Booking b, Payment p where p.bookingId = b.id and b.providerId = :providerId""")
	List<EarningsLine> findProviderLines(@Param("providerId") UUID providerId);

}
