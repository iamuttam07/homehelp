package com.uel.homehelp.review;

import org.springframework.http.HttpStatus;

import com.uel.homehelp.common.web.ApiException;

/** A review that isn't allowed: the booking isn't completed, or it's already reviewed. */
class ReviewRuleException extends ApiException {

	private ReviewRuleException(String type, String title, String detail) {
		super(HttpStatus.CONFLICT, type, title, detail);
	}

	static ReviewRuleException notCompleted() {
		return new ReviewRuleException("booking-not-completed", "Booking not completed",
				"Only completed bookings can be reviewed.");
	}

	static ReviewRuleException alreadyReviewed() {
		return new ReviewRuleException("already-reviewed", "Already reviewed", "This booking already has a review.");
	}

}
