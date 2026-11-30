package com.uel.homehelp.booking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Simulated payments and provider earnings.
 *
 * <ul>
 * <li>A booking is paid in full when it's created.</li>
 * <li>Cancelled by the customer more than 24 hours ahead, or by the provider or an
 * admin: full refund.</li>
 * <li>Cancelled late by the customer: refund minus a
 * {@value BookingPolicy#LATE_CANCELLATION_FEE_PERCENT}% fee, which goes to the provider.</li>
 * <li>Providers earn completed jobs plus late fees, minus
 * {@value BookingPolicy#COMMISSION_PERCENT}% commission.</li>
 * </ul>
 */
@Service
class PaymentService {

	private final SecureRandom random = new SecureRandom();

	private final PaymentRepository payments;

	private final Clock clock;

	PaymentService(PaymentRepository payments, Clock clock) {
		this.payments = payments;
		this.clock = clock;
	}

	/** Takes the (simulated) payment for a new booking. */
	@Transactional
	Payment charge(Booking booking) {
		byte[] bytes = new byte[12];
		this.random.nextBytes(bytes);
		return this.payments.save(new Payment(booking.getId(), "sim_" + HexFormat.of().formatHex(bytes),
				booking.getPriceAmount(), booking.getCurrency(), this.clock.instant()));
	}

	/** Refunds a just-cancelled booking according to who cancelled and when. */
	@Transactional
	void refundCancelled(Booking booking) {
		this.payments.findByBookingId(booking.getId()).ifPresent((payment) -> {
			BigDecimal fee = Boolean.TRUE.equals(booking.getLateCancellation())
					? percent(payment.getAmount(), BookingPolicy.LATE_CANCELLATION_FEE_PERCENT) : BigDecimal.ZERO;
			payment.refund(payment.getAmount().subtract(fee), this.clock.instant());
		});
	}

	/**
	 * A provider's earnings so far.
	 *
	 * @param earnedAmount completed jobs plus late-cancellation fees, before commission
	 * @param upcomingAmount paid bookings that aren't done yet (not earned)
	 */
	record Earnings(String currency, int completedJobs, int lateCancellations, BigDecimal earnedAmount,
			int commissionPercent, BigDecimal commission, BigDecimal netEarnings, int upcomingJobs,
			BigDecimal upcomingAmount) {
	}

	@Transactional(readOnly = true)
	Earnings earnings(UUID providerId) {
		List<EarningsLine> lines = this.payments.findProviderLines(providerId);
		int completed = 0;
		int late = 0;
		int upcoming = 0;
		BigDecimal earned = BigDecimal.ZERO;
		BigDecimal upcomingAmount = BigDecimal.ZERO;
		for (EarningsLine line : lines) {
			BigDecimal retained = line.amount().subtract(line.refundedAmount());
			switch (line.status()) {
				case COMPLETED -> {
					completed++;
					earned = earned.add(retained);
				}
				case CANCELLED -> {
					if (retained.signum() > 0) {
						late++;
						earned = earned.add(retained);
					}
				}
				case CONFIRMED, IN_PROGRESS -> {
					upcoming++;
					upcomingAmount = upcomingAmount.add(line.amount());
				}
			}
		}
		BigDecimal commission = percent(earned, BookingPolicy.COMMISSION_PERCENT);
		String currency = lines.isEmpty() ? "GBP" : lines.get(0).currency();
		return new Earnings(currency, completed, late, money(earned), BookingPolicy.COMMISSION_PERCENT, commission,
				money(earned.subtract(commission)), upcoming, money(upcomingAmount));
	}

	private static BigDecimal percent(BigDecimal amount, int percent) {
		return money(amount.multiply(BigDecimal.valueOf(percent)).divide(BigDecimal.valueOf(100)));
	}

	private static BigDecimal money(BigDecimal amount) {
		return amount.setScale(2, RoundingMode.HALF_UP);
	}

}
