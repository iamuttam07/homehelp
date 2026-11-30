package com.uel.homehelp.notification;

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
import org.hibernate.annotations.CreationTimestamp;

/** One in-app message for one user (migration V13). */
@Entity
@Table(name = "notifications")
class Notification {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 40)
	private NotificationType type;

	@Column(nullable = false, updatable = false, length = 120)
	private String title;

	@Column(nullable = false, updatable = false, length = 600)
	private String body;

	@Column(name = "booking_id", updatable = false)
	private UUID bookingId;

	@Column(name = "read_at")
	private Instant readAt;

	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected Notification() {
		// for JPA
	}

	Notification(UUID userId, NotificationType type, String title, String body, UUID bookingId) {
		this.userId = userId;
		this.type = type;
		this.title = title;
		this.body = body;
		this.bookingId = bookingId;
	}

	UUID getId() {
		return this.id;
	}

	NotificationType getType() {
		return this.type;
	}

	String getTitle() {
		return this.title;
	}

	String getBody() {
		return this.body;
	}

	UUID getBookingId() {
		return this.bookingId;
	}

	Instant getReadAt() {
		return this.readAt;
	}

	Instant getCreatedAt() {
		return this.createdAt;
	}

}
