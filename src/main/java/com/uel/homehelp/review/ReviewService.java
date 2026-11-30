package com.uel.homehelp.review;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uel.homehelp.booking.BookingInfo;
import com.uel.homehelp.booking.BookingLookup;
import com.uel.homehelp.booking.BookingStatus;
import com.uel.homehelp.common.Strings;
import com.uel.homehelp.common.web.PageResponse;
import com.uel.homehelp.common.web.ResourceNotFoundException;
import com.uel.homehelp.review.ReviewDtos.ProviderReviews;
import com.uel.homehelp.review.ReviewDtos.ReviewRequest;
import com.uel.homehelp.review.ReviewDtos.ReviewResponse;
import com.uel.homehelp.user.Role;
import com.uel.homehelp.user.User;
import com.uel.homehelp.user.UserRepository;

/** Customers review completed bookings; anyone logged in can read a provider's rating. */
@Service
class ReviewService {

	private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

	private final ReviewRepository reviews;

	private final BookingLookup bookings;

	private final UserRepository users;

	private final ApplicationEventPublisher publisher;

	ReviewService(ReviewRepository reviews, BookingLookup bookings, UserRepository users,
			ApplicationEventPublisher publisher) {
		this.reviews = reviews;
		this.bookings = bookings;
		this.users = users;
		this.publisher = publisher;
	}

	/**
	 * @throws ResourceNotFoundException if the booking isn't the customer's
	 * @throws ReviewRuleException if the booking isn't completed or already reviewed
	 */
	@Transactional
	ReviewResponse submit(UUID customerId, UUID bookingId, ReviewRequest request) {
		BookingInfo booking = this.bookings.find(bookingId)
			.filter((b) -> b.customerId().equals(customerId))
			.orElseThrow(() -> new ResourceNotFoundException("Booking"));
		if (booking.status() != BookingStatus.COMPLETED) {
			throw ReviewRuleException.notCompleted();
		}
		if (this.reviews.existsByBookingId(bookingId)) {
			throw ReviewRuleException.alreadyReviewed();
		}
		Review review;
		try {
			review = this.reviews.saveAndFlush(new Review(bookingId, customerId, booking.providerId(),
					booking.serviceName(), request.rating(), Strings.trimToNull(request.comment())));
		}
		catch (DataIntegrityViolationException ex) {
			// Two submissions at the same moment: the unique constraint keeps only one.
			throw ReviewRuleException.alreadyReviewed();
		}
		this.publisher.publishEvent(
				new ReviewSubmittedEvent(booking.providerId(), bookingId, review.getRating(), booking.serviceName()));
		return response(review, usersById(Set.of(customerId)));
	}

	/** The booking's review, for its customer, its provider, or an admin. */
	@Transactional(readOnly = true)
	ReviewResponse forBooking(UUID userId, boolean admin, UUID bookingId) {
		this.bookings.find(bookingId)
			.filter((b) -> admin || b.customerId().equals(userId) || b.providerId().equals(userId))
			.orElseThrow(() -> new ResourceNotFoundException("Booking"));
		Review review = this.reviews.findByBookingId(bookingId)
			.orElseThrow(() -> new ResourceNotFoundException("Review"));
		return response(review, usersById(Set.of(review.getCustomerId())));
	}

	@Transactional(readOnly = true)
	ProviderReviews forProvider(UUID providerId, int page, int size) {
		User provider = this.users.findById(providerId)
			.filter((u) -> u.getRole() == Role.PROVIDER)
			.orElseThrow(() -> new ResourceNotFoundException("Provider"));
		RatingStats stats = this.reviews.statsFor(providerId);
		Page<Review> result = this.reviews.findByProviderId(providerId, PageRequest.of(page, size, NEWEST_FIRST));
		Map<UUID, User> customers = usersById(
				result.getContent().stream().map(Review::getCustomerId).collect(Collectors.toSet()));
		PageResponse<ReviewResponse> items = PageResponse.from(result, (r) -> response(r, customers));
		BigDecimal average = (stats.average() != null)
				? BigDecimal.valueOf(stats.average()).setScale(1, RoundingMode.HALF_UP) : null;
		return new ProviderReviews(providerId, provider.getFullName(), average, stats.count(), items);
	}

	private Map<UUID, User> usersById(Set<UUID> ids) {
		return this.users.findAllById(ids).stream().collect(Collectors.toMap(User::getId, Function.identity()));
	}

	private static ReviewResponse response(Review review, Map<UUID, User> customers) {
		User customer = customers.get(review.getCustomerId());
		String firstName = (customer != null) ? customer.getFullName().strip().split("\\s+")[0] : null;
		return new ReviewResponse(review.getBookingId(), review.getRating(), review.getComment(), firstName,
				review.getServiceName(), review.getCreatedAt());
	}

}
