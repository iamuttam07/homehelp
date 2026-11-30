package com.uel.homehelp.review;

import java.net.URI;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uel.homehelp.auth.CurrentUserId;
import com.uel.homehelp.review.ReviewDtos.ProviderReviews;
import com.uel.homehelp.review.ReviewDtos.ReviewRequest;
import com.uel.homehelp.review.ReviewDtos.ReviewResponse;

@RestController
@Tag(name = "Reviews", description = "Rate completed bookings and see providers' ratings")
class ReviewController {

	private final ReviewService reviews;

	ReviewController(ReviewService reviews) {
		this.reviews = reviews;
	}

	@PostMapping("/api/bookings/{id}/review")
	@Operation(summary = "Review my completed booking", description = "Rating 1-5 and an optional comment. Once per booking.")
	ResponseEntity<ReviewResponse> submit(@CurrentUserId UUID userId, @PathVariable UUID id,
			@Valid @RequestBody ReviewRequest request) {
		ReviewResponse review = this.reviews.submit(userId, id, request);
		return ResponseEntity.created(URI.create("/api/bookings/" + id + "/review")).body(review);
	}

	@GetMapping("/api/bookings/{id}/review")
	@Operation(summary = "Get a booking's review", description = "For its customer, its provider, or an admin.")
	ReviewResponse forBooking(@CurrentUserId UUID userId, Authentication authentication, @PathVariable UUID id) {
		boolean admin = authentication.getAuthorities().stream().anyMatch((a) -> "ROLE_ADMIN".equals(a.getAuthority()));
		return this.reviews.forBooking(userId, admin, id);
	}

	@GetMapping("/api/providers/{id}/reviews")
	@Operation(summary = "A provider's rating and reviews", description = "Average rating, count, and reviews newest first.")
	ProviderReviews forProvider(@PathVariable UUID id,
			@RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
			@RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(50) int size) {
		return this.reviews.forProvider(id, page, size);
	}

}
