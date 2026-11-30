package com.uel.homehelp.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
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

/** Who gets told about each kind of booking change. */
@SpringBootTest
@Import({ TestcontainersConfiguration.class, TestUsers.class })
@AutoConfigureMockMvc
class BookingNotificationTests {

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
	void providerHearsAboutANewBookingButTheCustomerDoesNot() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");

		List<Map<String, Object>> raviInbox = inbox(this.ravi);
		assertThat(raviInbox).hasSize(1);
		assertThat(raviInbox.get(0)).containsEntry("type", "BOOKING_CREATED")
			.containsEntry("title", "New booking")
			.containsEntry("bookingId", id)
			.containsEntry("read", false);
		assertThat((String) raviInbox.get(0).get("body")).startsWith("Leak repair on Mon").endsWith("at 09:00.");
		assertThat(inbox(this.asha)).isEmpty();
	}

	@Test
	void providerCancellationTellsTheCustomerWhy() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");

		this.api.post(this.ravi, "/api/provider/bookings/" + id + "/cancel", "{\"reason\": \"Van broke down\"}")
			.andExpect(status().isOk());

		assertThat(types(this.asha)).containsExactly("BOOKING_CANCELLED");
		assertThat((String) inbox(this.asha).get(0).get("body")).endsWith("Reason: Van broke down");
		assertThat(types(this.ravi)).containsExactly("BOOKING_CREATED");
	}

	@Test
	void customerCancellationTellsTheProvider() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");

		this.api.post(this.asha, "/api/bookings/" + id + "/cancel", null).andExpect(status().isOk());

		assertThat(types(this.ravi)).containsExactly("BOOKING_CANCELLED", "BOOKING_CREATED");
		assertThat(inbox(this.asha)).isEmpty();
	}

	@Test
	void adminCancellationTellsBothSides() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");
		LoggedInUser admin = this.testUsers.create("admin@example.com", Role.ADMIN);

		this.api.post(admin, "/api/admin/bookings/" + id + "/cancel", "{\"reason\": \"Duplicate booking\"}")
			.andExpect(status().isOk());

		assertThat(types(this.asha)).containsExactly("BOOKING_CANCELLED");
		assertThat(types(this.ravi)).containsExactly("BOOKING_CANCELLED", "BOOKING_CREATED");
		assertThat(inbox(admin)).isEmpty();
	}

	@Test
	void reschedulingTellsTheProviderTheNewTime() throws Exception {
		String id = this.api.holdAndBook(this.asha, this.ashaHome, this.monday, "09:00");

		this.api.post(this.asha, "/api/bookings/" + id + "/reschedule",
				"{\"start\": \"%s\"}".formatted(BookingFixtures.londonTime(this.monday, "11:00")))
			.andExpect(status().isOk());

		assertThat(types(this.ravi)).containsExactly("BOOKING_RESCHEDULED", "BOOKING_CREATED");
		assertThat((String) inbox(this.ravi).get(0).get("body")).endsWith("at 11:00.");
	}

	@Test
	void movingToAnotherProviderTellsBothProviders() throws Exception {
		LoggedInUser lee = BookingFixtures.approvedProvider(this.jdbc, this.testUsers, "lee@example.com");
		String body = this.api.book(this.asha, this.api.holdId(this.asha, this.ashaHome, this.monday, "09:00"))
			.andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(body, "$.id");
		boolean raviHasIt = this.ravi.user().getId().toString().equals(JsonPath.read(body, "$.provider.id"));
		LoggedInUser first = raviHasIt ? this.ravi : lee;
		LoggedInUser second = raviHasIt ? lee : this.ravi;
		BookingFixtures.booking(this.jdbc, this.testUsers.create("sam@example.com", Role.CUSTOMER).user().getId(),
				first.user().getId(), BookingFixtures.londonTime(this.monday, "11:00"), "CONFIRMED");

		this.api.post(this.asha, "/api/bookings/" + id + "/reschedule",
				"{\"start\": \"%s\"}".formatted(BookingFixtures.londonTime(this.monday, "11:00")))
			.andExpect(status().isOk());

		assertThat(types(first)).containsExactly("BOOKING_REASSIGNED", "BOOKING_CREATED");
		assertThat(types(second)).containsExactly("BOOKING_CREATED");
	}

	@Test
	void customerHearsWhenTheJobStartsAndCompletes() throws Exception {
		Instant soon = Instant.now().plus(Duration.ofMinutes(20)).truncatedTo(ChronoUnit.MINUTES);
		UUID id = BookingFixtures.booking(this.jdbc, this.asha.user().getId(), this.ravi.user().getId(), soon,
				"CONFIRMED");

		this.api.post(this.ravi, "/api/provider/bookings/" + id + "/start", null).andExpect(status().isOk());
		this.api.post(this.ravi, "/api/provider/bookings/" + id + "/complete", null).andExpect(status().isOk());

		assertThat(types(this.asha)).containsExactly("BOOKING_COMPLETED", "BOOKING_STARTED");
		assertThat(inbox(this.ravi)).isEmpty();
	}

	@Test
	void refusedChangesNotifyNobody() throws Exception {
		Instant later = Instant.now().plus(Duration.ofHours(3)).truncatedTo(ChronoUnit.MINUTES);
		UUID id = BookingFixtures.booking(this.jdbc, this.asha.user().getId(), this.ravi.user().getId(), later,
				"CONFIRMED");

		this.api.post(this.ravi, "/api/provider/bookings/" + id + "/start", null).andExpect(status().isConflict());

		assertThat(inbox(this.asha)).isEmpty();
	}

	private List<Map<String, Object>> inbox(LoggedInUser user) throws Exception {
		return JsonPath.read(this.api.get(user, "/api/notifications").andReturn().getResponse().getContentAsString(),
				"$.items");
	}

	private List<String> types(LoggedInUser user) throws Exception {
		return inbox(user).stream().map((n) -> (String) n.get("type")).toList();
	}

}
