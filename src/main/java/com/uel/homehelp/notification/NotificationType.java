package com.uel.homehelp.notification;

/** What a notification is about. Stable values the frontend can switch on. */
public enum NotificationType {

	BOOKING_CREATED, BOOKING_RESCHEDULED, BOOKING_REASSIGNED, BOOKING_STARTED, BOOKING_COMPLETED, BOOKING_CANCELLED,

	PROVIDER_APPROVED, PROVIDER_REJECTED,

	REVIEW_RECEIVED

}
