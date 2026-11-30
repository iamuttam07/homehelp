package com.uel.homehelp.booking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A simulated payment for one booking (migration V14). There is no gateway: the
 * booking is paid in full when created, and cancellations refund all or part of it.
 */
@Entity
@Table(name = "payments")
class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "booking_id", nullable = false, updatable = false)
	private UUID bookingId;

	@Column(nullable = false, updatable = false, length = 40)
	private String reference;

	@Column(nullable = false, updatable = false, precision = 10, scale = 2)
	private BigDecimal amount;

	@Column(nullable = false, updatable = false, length = 3)
	private String currency;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PaymentStatus status = PaymentStatus.PAID;

	@Column(name = "refunded_amount", nullable = false, precision = 10, scale = 2)
	private BigDecimal refundedAmount = BigDecimal.ZERO.setScale(2);

	@Column(name = "paid_at", nullable = false, updatable = false)
	private Instant paidAt;

	@Column(name = "refunded_at")
	private Instant refundedAt;

	protected Payment() {
		// for JPA
	}

	Payment(UUID bookingId, String reference, BigDecimal amount, String currency, Instant paidAt) {
		this.bookingId = bookingId;
		this.reference = reference;
		this.amount = amount;
		this.currency = currency;
		this.paidAt = paidAt;
	}

	/** Refunds {@code refund} of the amount; a zero refund changes nothing. */
	void refund(BigDecimal refund, Instant now) {
		if (refund.signum() <= 0 || this.status != PaymentStatus.PAID) {
			return;
		}
		this.refundedAmount = refund;
		this.refundedAt = now;
		this.status = (refund.compareTo(this.amount) >= 0) ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED;
	}

	UUID getBookingId() {
		return this.bookingId;
	}

	String getReference() {
		return this.reference;
	}

	BigDecimal getAmount() {
		return this.amount;
	}

	String getCurrency() {
		return this.currency;
	}

	PaymentStatus getStatus() {
		return this.status;
	}

	BigDecimal getRefundedAmount() {
		return this.refundedAmount;
	}

	/** What the platform kept: the amount minus any refund. */
	BigDecimal getRetainedAmount() {
		return this.amount.subtract(this.refundedAmount);
	}

	Instant getPaidAt() {
		return this.paidAt;
	}

	Instant getRefundedAt() {
		return this.refundedAt;
	}

}
