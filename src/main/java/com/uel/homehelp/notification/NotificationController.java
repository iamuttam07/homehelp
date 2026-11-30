package com.uel.homehelp.notification;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uel.homehelp.auth.CurrentUserId;
import com.uel.homehelp.common.web.PageResponse;
import com.uel.homehelp.common.web.ResourceNotFoundException;

/** The logged-in user's notifications. The frontend polls these. */
@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "In-app messages about bookings and onboarding")
class NotificationController {

	private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

	private final NotificationRepository notifications;

	private final Clock clock;

	NotificationController(NotificationRepository notifications, Clock clock) {
		this.notifications = notifications;
		this.clock = clock;
	}

	/**
	 * One notification.
	 *
	 * @param bookingId the booking it's about, if any (open it with GET /api/bookings/{id})
	 */
	record NotificationResponse(UUID id, NotificationType type, String title, String body, UUID bookingId, boolean read,
			Instant createdAt) {

		static NotificationResponse from(Notification n) {
			return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getBookingId(),
					n.getReadAt() != null, n.getCreatedAt());
		}

	}

	@GetMapping
	@Operation(summary = "List my notifications", description = "Newest first.")
	@Transactional(readOnly = true)
	PageResponse<NotificationResponse> list(@CurrentUserId UUID userId,
			@RequestParam(name = "unreadOnly", defaultValue = "false") boolean unreadOnly,
			@RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
			@RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(50) int size) {
		PageRequest request = PageRequest.of(page, size, NEWEST_FIRST);
		var result = unreadOnly ? this.notifications.findByUserIdAndReadAtIsNull(userId, request)
				: this.notifications.findByUserId(userId, request);
		return PageResponse.from(result, NotificationResponse::from);
	}

	@GetMapping("/unread-count")
	@Operation(summary = "Count my unread notifications", description = "For a badge in the UI.")
	@Transactional(readOnly = true)
	Map<String, Long> unreadCount(@CurrentUserId UUID userId) {
		return Map.of("count", this.notifications.countByUserIdAndReadAtIsNull(userId));
	}

	@PostMapping("/{id}/read")
	@Operation(summary = "Mark one notification as read", description = "Safe to repeat. 404 if it isn't mine.")
	@Transactional
	ResponseEntity<Void> markRead(@CurrentUserId UUID userId, @PathVariable UUID id) {
		if (this.notifications.markRead(userId, id, this.clock.instant()) == 0) {
			throw new ResourceNotFoundException("Notification");
		}
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/read-all")
	@Operation(summary = "Mark all my notifications as read")
	@Transactional
	Map<String, Integer> markAllRead(@CurrentUserId UUID userId) {
		return Map.of("updated", this.notifications.markAllRead(userId, this.clock.instant()));
	}

}
