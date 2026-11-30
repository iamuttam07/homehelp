package com.uel.homehelp.booking;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.uel.homehelp.TestUsers;
import com.uel.homehelp.TestUsers.LoggedInUser;
import com.uel.homehelp.TestcontainersConfiguration;
import com.uel.homehelp.user.Role;

/**
 * Step 5 reviews (endpoints live in the review package). Kept here to reuse the
 * booking fixtures; bookings are inserted as COMPLETED directly.
 */
@SpringBootTest
@Import({ TestcontainersConfiguration.class, TestUsers.class })
@AutoConfigureMockMvc
class ReviewApiTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private JdbcTemplate jdbc;

	private BookingTestSupport api;

	private LoggedInUser asha;

	private LoggedInUser ravi;

	@BeforeEach
	void setUp() {
		this.api = new BookingTestSupport(this.mockMvc);
		BookingFixtures.clearBookingsAndUsers(this.jdbc);
		this.asha = this.testUsers.create("asha@example.com", Role.CUSTOMER);
		this.ravi = BookingFixtures.approvedProvider(this.jdbc, this.testUsers, "ravi@example.com");
	}

	@AfterEach
	void cleanUp() {
		BookingFixtures.clearBookingsAndUsers(this.jdbc);
	}

	@Test
	void customerReviewsACompletedBooking() throws Exception {
		UUID booking = booking("COMPLETED", 1);

		review(this.asha, booking, "{\"rating\": 5, \"comment\": \"  Fixed it first time.  \"}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.bookingId").value(booking.toString()))
			.andExpect(jsonPath("$.rating").value(5))
			.andExpect(jsonPath("$.comment").value("Fixed it first time."))
			.andExpect(jsonPath("$.customerFirstName").value("Test"))
			.andExpect(jsonPath("$.serviceName").value("Leak repair"));

		String path = "/api/bookings/" + booking + "/review";
		this.api.get(this.asha, path).andExpect(status().isOk()).andExpect(jsonPath("$.rating").value(5));
		this.api.get(this.ravi, path).andExpect(status().isOk());
		this.api.get(this.testUsers.create("admin@example.com", Role.ADMIN), path).andExpect(status().isOk());
		this.api.get(this.testUsers.create("sam@example.com", Role.CUSTOMER), path).andExpect(status().isNotFound());
	}

	@Test
	void commentIsOptional() throws Exception {
		review(this.asha, booking("COMPLETED", 1), "{\"rating\": 3}")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.comment").doesNotExist());
	}

	@Test
	void onlyOneReviewPerBooking() throws Exception {
		UUID booking = booking("COMPLETED", 1);
		review(this.asha, booking, "{\"rating\": 5}").andExpect(status().isCreated());

		review(this.asha, booking, "{\"rating\": 1}")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.type").value("urn:homehelp:problem:already-reviewed"));
	}

	@Test
	void onlyCompletedBookingsCanBeReviewed() throws Exception {
		for (String status : new String[] { "CONFIRMED", "CANCELLED" }) {
			review(this.asha, booking(status, 3), "{\"rating\": 5}")
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.type").value("urn:homehelp:problem:booking-not-completed"));
		}
	}

	@Test
	void onlyTheBookingsCustomerCanReview() throws Exception {
		UUID booking = booking("COMPLETED", 1);

		review(this.testUsers.create("sam@example.com", Role.CUSTOMER), booking, "{\"rating\": 1}")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.type").value("urn:homehelp:problem:booking-not-found"));
		review(this.ravi, booking, "{\"rating\": 5}").andExpect(status().isNotFound());
	}

	@Test
	void rejectsInvalidRatingsAndLongComments() throws Exception {
		UUID booking = booking("COMPLETED", 1);

		for (String body : new String[] { "{\"rating\": 0}", "{\"rating\": 6}", "{}" }) {
			review(this.asha, booking, body)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("rating"));
		}
		review(this.asha, booking, "{\"rating\": 4, \"comment\": \"%s\"}".formatted("x".repeat(1001)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("comment"));
	}

	@Test
	void reviewIsNotFoundUntilWritten() throws Exception {
		this.api.get(this.asha, "/api/bookings/" + booking("COMPLETED", 1) + "/review")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.type").value("urn:homehelp:problem:review-not-found"));
	}

	@Test
	void providerRatingAveragesAllReviewsNewestFirst() throws Exception {
		review(this.asha, booking("COMPLETED", 3), "{\"rating\": 5, \"comment\": \"oldest\"}");
		review(this.asha, booking("COMPLETED", 2), "{\"rating\": 4}");
		review(this.asha, booking("COMPLETED", 1), "{\"rating\": 4, \"comment\": \"newest\"}");

		// Readable by any logged-in user, including customers.
		this.api.get(this.asha, "/api/providers/" + this.ravi.user().getId() + "/reviews")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.providerName").value("Test User"))
			.andExpect(jsonPath("$.averageRating").value(4.3))
			.andExpect(jsonPath("$.reviewCount").value(3))
			.andExpect(jsonPath("$.reviews.items", hasSize(3)))
			.andExpect(jsonPath("$.reviews.items[0].comment").value("newest"))
			.andExpect(jsonPath("$.reviews.items[*].rating").value(contains(4, 4, 5)));
	}

	@Test
	void providerWithoutReviewsHasNoAverage() throws Exception {
		this.api.get(this.asha, "/api/providers/" + this.ravi.user().getId() + "/reviews")
			.andExpect(jsonPath("$.averageRating").doesNotExist())
			.andExpect(jsonPath("$.reviewCount").value(0))
			.andExpect(jsonPath("$.reviews.items", hasSize(0)));
	}

	@Test
	void unknownOrNonProviderIsNotFound() throws Exception {
		this.api.get(this.asha, "/api/providers/" + UUID.randomUUID() + "/reviews")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.type").value("urn:homehelp:problem:provider-not-found"));
		this.api.get(this.asha, "/api/providers/" + this.asha.user().getId() + "/reviews")
			.andExpect(status().isNotFound());
	}

	@Test
	void providerIsNotifiedOfANewReview() throws Exception {
		review(this.asha, booking("COMPLETED", 1), "{\"rating\": 4}");

		this.api.get(this.ravi, "/api/notifications")
			.andExpect(jsonPath("$.items[0].type").value("REVIEW_RECEIVED"))
			.andExpect(jsonPath("$.items[0].body").value("You were rated 4/5 for Leak repair."));
	}

	/** A booking for Asha with Ravi, {@code days} in the past (or in the future for CONFIRMED). */
	private UUID booking(String status, int days) {
		Duration offset = "CONFIRMED".equals(status) ? Duration.ofDays(days) : Duration.ofDays(-days);
		Instant start = Instant.now().plus(offset).truncatedTo(ChronoUnit.HOURS);
		return BookingFixtures.booking(this.jdbc, this.asha.user().getId(), this.ravi.user().getId(), start, status);
	}

	private ResultActions review(LoggedInUser user, UUID bookingId, String json) throws Exception {
		ResultActions result = this.api.post(user, "/api/bookings/" + bookingId + "/review", json);
		Thread.sleep(5); // distinct created_at for ordering
		return result;
	}

}
