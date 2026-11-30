package com.uel.homehelp.notification;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.uel.homehelp.booking.BookingChangedEvent;
import com.uel.homehelp.provider.ProviderReviewedEvent;
import com.uel.homehelp.review.ReviewSubmittedEvent;
import com.uel.homehelp.user.Role;

/**
 * Turns booking and onboarding events into notifications, in the same transaction as
 * the change. Everyone involved is told, except the person who made the change
 * (when an admin acts, both customer and provider are told).
 */
@Component
class NotificationListener {

	/** Times in messages are shown in London time for now; the API itself returns proper timestamps. */
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE d MMM 'at' HH:mm", Locale.UK)
		.withZone(ZoneId.of("Europe/London"));

	private final NotificationRepository notifications;

	NotificationListener(NotificationRepository notifications) {
		this.notifications = notifications;
	}

	@EventListener
	void onBookingChanged(BookingChangedEvent e) {
		String job = "%s on %s".formatted(e.serviceName(), when(e.startAt()));
		switch (e.type()) {
			case CREATED -> notify(e.providerId(), NotificationType.BOOKING_CREATED, "New booking", job + ".", e);
			case RESCHEDULED -> {
				boolean moved = e.previousProviderId() != null && !e.previousProviderId().equals(e.providerId());
				if (moved) {
					notify(e.previousProviderId(), NotificationType.BOOKING_REASSIGNED, "Booking reassigned",
							"%s was moved to another provider.".formatted(e.serviceName()), e);
					notify(e.providerId(), NotificationType.BOOKING_CREATED, "New booking", job + ".", e);
				}
				else {
					notify(e.providerId(), NotificationType.BOOKING_RESCHEDULED, "Booking rescheduled",
							"%s is now on %s.".formatted(e.serviceName(), when(e.startAt())), e);
				}
			}
			case STARTED -> notify(e.customerId(), NotificationType.BOOKING_STARTED, "Job started",
					"Your provider has started %s.".formatted(e.serviceName()), e);
			case COMPLETED -> notify(e.customerId(), NotificationType.BOOKING_COMPLETED, "Job completed",
					"%s is complete.".formatted(e.serviceName()), e);
			case CANCELLED -> {
				String body = (e.reason() != null) ? "%s was cancelled. Reason: %s".formatted(job, e.reason())
						: "%s was cancelled.".formatted(job);
				for (UUID userId : otherParties(e)) {
					notify(userId, NotificationType.BOOKING_CANCELLED, "Booking cancelled", body, e);
				}
			}
		}
	}

	@EventListener
	void onProviderReviewed(ProviderReviewedEvent e) {
		if (e.approved()) {
			save(e.providerId(), NotificationType.PROVIDER_APPROVED, "Profile approved",
					"Your profile is approved. You can now receive bookings.", null);
		}
		else {
			save(e.providerId(), NotificationType.PROVIDER_REJECTED, "Profile needs changes",
					"Your profile wasn't approved yet. Reason: %s".formatted(e.reason()), null);
		}
	}

	@EventListener
	void onReviewSubmitted(ReviewSubmittedEvent e) {
		save(e.providerId(), NotificationType.REVIEW_RECEIVED, "New review",
				"You were rated %d/5 for %s.".formatted(e.rating(), e.serviceName()), e.bookingId());
	}

	/** Customer and provider, minus whoever made the change (admins are neither). */
	private static Set<UUID> otherParties(BookingChangedEvent e) {
		Set<UUID> parties = new LinkedHashSet<>();
		if (e.actorRole() != Role.CUSTOMER) {
			parties.add(e.customerId());
		}
		if (e.actorRole() != Role.PROVIDER) {
			parties.add(e.providerId());
		}
		return parties;
	}

	private void notify(UUID userId, NotificationType type, String title, String body, BookingChangedEvent e) {
		save(userId, type, title, body, e.bookingId());
	}

	private void save(UUID userId, NotificationType type, String title, String body, UUID bookingId) {
		this.notifications.save(new Notification(userId, type, title, body, bookingId));
	}

	private static String when(Instant instant) {
		return WHEN.format(instant);
	}

}
