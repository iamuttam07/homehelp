package com.uel.homehelp.review;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.uel.homehelp.common.web.PageResponse;

/** Request and response shapes for reviews. */
final class ReviewDtos {

	private ReviewDtos() {
	}

	/** Body of {@code POST /api/bookings/{id}/review}. */
	record ReviewRequest(@NotNull @Min(1) @Max(5) @Schema(example = "5") Integer rating,
			@Size(max = 1000) @Schema(example = "Quick, tidy, and fixed the leak first time.") String comment) {
	}

	/**
	 * One review. Only the customer's first name is shown.
	 */
	record ReviewResponse(UUID bookingId, int rating, String comment, String customerFirstName, String serviceName,
			Instant createdAt) {
	}

	/**
	 * A provider's rating.
	 *
	 * @param averageRating rounded to one decimal; null until the first review
	 */
	record ProviderReviews(UUID providerId, String providerName, BigDecimal averageRating, long reviewCount,
			PageResponse<ReviewResponse> reviews) {
	}

}
