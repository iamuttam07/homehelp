package com.uel.homehelp.notification;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.uel.homehelp.TestUsers;
import com.uel.homehelp.TestUsers.LoggedInUser;
import com.uel.homehelp.TestcontainersConfiguration;
import com.uel.homehelp.user.Role;

/** The notification endpoints themselves, with notifications inserted directly. */
@SpringBootTest
@Import({ TestcontainersConfiguration.class, TestUsers.class })
@AutoConfigureMockMvc
class NotificationApiTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private TestUsers testUsers;

	@Autowired
	private JdbcTemplate jdbc;

	private LoggedInUser asha;

	private LoggedInUser sam;

	@BeforeEach
	void setUp() {
		this.jdbc.update("DELETE FROM bookings");
		this.jdbc.update("DELETE FROM users");
		this.asha = this.testUsers.create("asha@example.com", Role.CUSTOMER);
		this.sam = this.testUsers.create("sam@example.com", Role.CUSTOMER);
	}

	@Test
	void listsNewestFirst() throws Exception {
		insert(this.asha, "First", "1 hour");
		insert(this.asha, "Second", "1 minute");
		insert(this.sam, "Not Asha's", "1 minute");

		get(this.asha, "/api/notifications")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[*].title").value(contains("Second", "First")))
			.andExpect(jsonPath("$.items[0].type").value("BOOKING_CREATED"))
			.andExpect(jsonPath("$.items[0].read").value(false))
			.andExpect(jsonPath("$.totalItems").value(2));
	}

	@Test
	void marksOneAsReadAndCountsUnread() throws Exception {
		UUID first = insert(this.asha, "First", "1 hour");
		insert(this.asha, "Second", "1 minute");
		get(this.asha, "/api/notifications/unread-count").andExpect(jsonPath("$.count").value(2));

		post(this.asha, "/api/notifications/" + first + "/read").andExpect(status().isNoContent());
		post(this.asha, "/api/notifications/" + first + "/read").andExpect(status().isNoContent());

		get(this.asha, "/api/notifications/unread-count").andExpect(jsonPath("$.count").value(1));
		get(this.asha, "/api/notifications?unreadOnly=true")
			.andExpect(jsonPath("$.items[*].title").value(contains("Second")));
		get(this.asha, "/api/notifications").andExpect(jsonPath("$.items[1].read").value(true));
	}

	@Test
	void cannotMarkSomeoneElsesNotification() throws Exception {
		UUID samsNotification = insert(this.sam, "Sam's", "1 minute");

		post(this.asha, "/api/notifications/" + samsNotification + "/read")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.type").value("urn:homehelp:problem:notification-not-found"));
		get(this.sam, "/api/notifications/unread-count").andExpect(jsonPath("$.count").value(1));
	}

	@Test
	void marksAllAsRead() throws Exception {
		insert(this.asha, "First", "1 hour");
		insert(this.asha, "Second", "1 minute");
		insert(this.sam, "Sam's", "1 minute");

		post(this.asha, "/api/notifications/read-all").andExpect(status().isOk()).andExpect(jsonPath("$.updated").value(2));
		post(this.asha, "/api/notifications/read-all").andExpect(jsonPath("$.updated").value(0));

		get(this.asha, "/api/notifications/unread-count").andExpect(jsonPath("$.count").value(0));
		get(this.sam, "/api/notifications/unread-count").andExpect(jsonPath("$.count").value(1));
	}

	@Test
	void pagesThroughNotifications() throws Exception {
		for (int i = 0; i < 3; i++) {
			insert(this.asha, "N" + i, i + " minutes");
		}

		get(this.asha, "/api/notifications?size=2").andExpect(jsonPath("$.items", hasSize(2)))
			.andExpect(jsonPath("$.hasNext").value(true));
		get(this.asha, "/api/notifications?size=51").andExpect(status().isBadRequest());
	}

	@Test
	void needsLogin() throws Exception {
		this.mockMvc.perform(MockMvcRequestBuilders.get("/api/notifications")).andExpect(status().isUnauthorized());
	}

	private UUID insert(LoggedInUser user, String title, String age) {
		return this.jdbc.queryForObject("""
				INSERT INTO notifications (user_id, type, title, body, created_at)
				VALUES (?, 'BOOKING_CREATED', ?, 'Body', now() - ?::interval) RETURNING id""", UUID.class,
				user.user().getId(), title, age);
	}

	private ResultActions get(LoggedInUser user, String path) throws Exception {
		return this.mockMvc.perform(MockMvcRequestBuilders.get(path).header(HttpHeaders.AUTHORIZATION, user.bearer()));
	}

	private ResultActions post(LoggedInUser user, String path) throws Exception {
		return this.mockMvc.perform(MockMvcRequestBuilders.post(path).header(HttpHeaders.AUTHORIZATION, user.bearer()));
	}

}
