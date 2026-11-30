package com.uel.homehelp.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.uel.homehelp.TestUsers;
import com.uel.homehelp.TestUsers.LoggedInUser;
import com.uel.homehelp.TestcontainersConfiguration;
import com.uel.homehelp.user.Role;

/** Simulated payments: paid on booking, refunds by cancellation rule, provider earnings. Leak repair is £75. */
@SpringBootTest
@Import({ TestcontainersConfiguration.class, TestUsers.class })
@AutoConfigureMockMvc
class PaymentTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private StringRedisTemplate redis;

	private BookingTestSupport api;

	private LocalDate monday;

	private LoggedInUser asha;

	private UUID ashaHome;

	private LoggedInUser ravi;

	@BeforeEach
	void setUp() {
		this.api = new BookingTestSupport(this.mockMvc);
		BookingFixtures.flushRedis(this.redis);
		BookingFixtures.clearBookingsAndUsers(this.jdbc);
		this.monday = BookingFixtures.nextMonday();
		this.asha = this.testUsers.create("asha@example.com", Role.CUSTOMER);
		this.ashaHome = BookingFixtures.address(this.jdbc, this.asha, 51.5202, -0.0716);
		this.ravi = BookingFixtures.approvedProvider(this.jdbc, this.testUsers, "ravi@example.com");
	}

	@AfterEach
	void cleanUp() {
		BookingFixtures.clearBookingsAndUsers(this.jdbc);
	}

	@Test
	void aNewBookingIsPaidInFull() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");

		this.api.get(this.asha, "/api/bookings/" + id)
			.andExpect(jsonPath("$.payment.status").value("PAID"))
			.andExpect(jsonPath("$.payment.amount").value(75.0))
			.andExpect(jsonPath("$.payment.refundedAmount").value(0.0))
			.andExpect(jsonPath("$.payment.currency").value("GBP"))
			.andExpect(jsonPath("$.payment.reference", startsWith("sim_")))
			.andExpect(jsonPath("$.payment.paidAt").isNotEmpty())
			.andExpect(jsonPath("$.payment.refundedAt").doesNotExist());
		this.api.get(this.asha, "/api/bookings").andExpect(jsonPath("$.items[0].payment.status").value("PAID"));
	}

	@Test
	void earlyCustomerCancellationRefundsEverything() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");

		this.api.post(this.asha, "/api/bookings/" + id + "/cancel", null)
			.andExpect(jsonPath("$.cancellation.late").value(false))
			.andExpect(jsonPath("$.payment.status").value("REFUNDED"))
			.andExpect(jsonPath("$.payment.refundedAmount").value(75.0))
			.andExpect(jsonPath("$.payment.refundedAt").isNotEmpty());
	}

	@Test
	void lateCustomerCancellationKeepsAQuarter() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");
		moveStart(id, Duration.ofHours(5));

		this.api.post(this.asha, "/api/bookings/" + id + "/cancel", null)
			.andExpect(jsonPath("$.cancellation.late").value(true))
			.andExpect(jsonPath("$.payment.status").value("PARTIALLY_REFUNDED"))
			.andExpect(jsonPath("$.payment.refundedAmount").value(56.25));
	}

	@Test
	void providerCancellationAlwaysRefundsInFull() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");
		moveStart(id, Duration.ofHours(5));

		this.api.post(this.ravi, "/api/provider/bookings/" + id + "/cancel", "{\"reason\": \"Ill\"}")
			.andExpect(jsonPath("$.payment.status").value("REFUNDED"))
			.andExpect(jsonPath("$.payment.refundedAmount").value(75.0));
	}

	@Test
	void adminCancellingAJobInProgressRefundsInFull() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");
		moveStart(id, Duration.ofMinutes(-10));
		this.jdbc.update("UPDATE bookings SET status = 'IN_PROGRESS' WHERE id = ?::uuid", id);
		LoggedInUser admin = this.testUsers.create("admin@example.com", Role.ADMIN);

		this.api.post(admin, "/api/admin/bookings/" + id + "/cancel", "{\"reason\": \"Complaint\"}")
			.andExpect(jsonPath("$.payment.status").value("REFUNDED"));
	}

	@Test
	void aFailedBookingTakesNoPayment() throws Exception {
		String holdId = this.api.holdId(this.asha, this.ashaHome, this.monday, "09:00");
		this.jdbc.update("UPDATE provider_profiles SET status = 'PENDING_REVIEW' WHERE user_id = ?",
				this.ravi.user().getId());

		this.api.book(this.asha, holdId).andExpect(status().isConflict());

		assertThat(this.jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class)).isZero();
	}

	@Test
	void providerEarningsCountCompletedJobsAndLateFeesMinusCommission() throws Exception {
		String completed = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");
		String lateCancelled = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "10:00");
		this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "11:00");
		this.jdbc.update("UPDATE bookings SET status = 'COMPLETED', completed_at = now() WHERE id = ?::uuid", completed);
		moveStart(lateCancelled, Duration.ofHours(5));
		this.api.post(this.asha, "/api/bookings/" + lateCancelled + "/cancel", null).andExpect(status().isOk());

		// Earned: £75 completed + £18.75 late fee = £93.75; commission 20% = £18.75.
		this.api.get(this.ravi, "/api/provider/earnings")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.currency").value("GBP"))
			.andExpect(jsonPath("$.completedJobs").value(1))
			.andExpect(jsonPath("$.lateCancellations").value(1))
			.andExpect(jsonPath("$.earnedAmount").value(93.75))
			.andExpect(jsonPath("$.commissionPercent").value(20))
			.andExpect(jsonPath("$.commission").value(18.75))
			.andExpect(jsonPath("$.netEarnings").value(75.0))
			.andExpect(jsonPath("$.upcomingJobs").value(1))
			.andExpect(jsonPath("$.upcomingAmount").value(75.0));
	}

	@Test
	void earlyCancellationsEarnNothing() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");
		this.api.post(this.asha, "/api/bookings/" + id + "/cancel", null).andExpect(status().isOk());

		this.api.get(this.ravi, "/api/provider/earnings")
			.andExpect(jsonPath("$.lateCancellations").value(0))
			.andExpect(jsonPath("$.earnedAmount").value(0.0))
			.andExpect(jsonPath("$.upcomingJobs").value(0));
	}

	@Test
	void earningsAreForProvidersOnly() throws Exception {
		this.api.get(this.asha, "/api/provider/earnings").andExpect(status().isForbidden());
	}

	private void moveStart(String bookingId, Duration fromNow) {
		Instant start = Instant.now().plus(fromNow).truncatedTo(ChronoUnit.MINUTES);
		this.jdbc.update("UPDATE bookings SET start_at = ?, end_at = ? WHERE id = ?::uuid", java.sql.Timestamp.from(start),
				java.sql.Timestamp.from(start.plusSeconds(3600)), bookingId);
	}

}
