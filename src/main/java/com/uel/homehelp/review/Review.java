package com.uel.homehelp.review;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

/** A customer's rating of a completed booking (migration V15). */
@Entity
@Table(name = "reviews")
class Review {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "booking_id", nullable = false, updatable = false)
	private UUID bookingId;

	@Column(name = "customer_id", nullable = false, updatable = false)
	private UUID customerId;

	@Column(name = "provider_id", nullable = false, updatable = false)
	private UUID providerId;

	/** Copied from the booking, so listing reviews needs no extra lookups. */
	@Column(name = "service_name", nullable = false, updatable = false, length = 120)
	private String serviceName;

	@Column(nullable = false, updatable = false)
	private int rating;

	@Column(updatable = false, length = 1000)
	private String comment;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected Review() {
		// for JPA
	}

	Review(UUID bookingId, UUID customerId, UUID providerId, String serviceName, int rating, String comment) {
		this.bookingId = bookingId;
		this.customerId = customerId;
		this.providerId = providerId;
		this.serviceName = serviceName;
		this.rating = rating;
		this.comment = comment;
	}

	UUID getBookingId() {
		return this.bookingId;
	}

	UUID getCustomerId() {
		return this.customerId;
	}

	UUID getProviderId() {
		return this.providerId;
	}

	String getServiceName() {
		return this.serviceName;
	}

	int getRating() {
		return this.rating;
	}

	String getComment() {
		return this.comment;
	}

	Instant getCreatedAt() {
		return this.createdAt;
	}

}
