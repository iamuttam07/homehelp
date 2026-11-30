package com.uel.homehelp.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.uel.homehelp.TestcontainersConfiguration;

/** Starts with HOMEHELP_DEMO_DATA=true (own database) and uses the demo accounts like the frontend would. */
@SpringBootTest(properties = "homehelp.demo-data.enabled=true")
@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
class DemoDataTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private DemoDataLoader loader;

	@Test
	void everyDemoAccountCanLogIn() throws Exception {
		for (String email : List.of(DemoDataLoader.CUSTOMER, DemoDataLoader.PLUMBER, DemoDataLoader.CLEANER,
				DemoDataLoader.PENDING, DemoDataLoader.ADMIN)) {
			login(email);
		}
	}

	@Test
	void customerHasAPastAndAnUpcomingBooking() throws Exception {
		String token = login(DemoDataLoader.CUSTOMER);

		get(token, "/api/bookings")
			.andExpect(jsonPath("$.totalItems").value(2))
			.andExpect(jsonPath("$.items[0].status").value("COMPLETED"))
			.andExpect(jsonPath("$.items[0].payment.status").value("PAID"))
			.andExpect(jsonPath("$.items[1].status").value("CONFIRMED"))
			.andExpect(jsonPath("$.items[1].service.slug").value("standard-home-clean"));
		String completed = JsonPath.read(get(token, "/api/bookings").andReturn().getResponse().getContentAsString(),
				"$.items[0].id");
		get(token, "/api/bookings/" + completed + "/review").andExpect(jsonPath("$.rating").value(5));
		get(token, "/api/bookings/" + completed)
			.andExpect(jsonPath("$.history[*].type").value(org.hamcrest.Matchers.contains("CREATED", "STARTED", "COMPLETED")));
	}

	@Test
	void customerCanFindSlotsAtTheDemoAddress() throws Exception {
		String token = login(DemoDataLoader.CUSTOMER);
		String address = JsonPath.read(get(token, "/api/users/me/addresses").andReturn().getResponse()
			.getContentAsString(), "$[0].id");
		LocalDate monday = LocalDate.now(ZoneId.of("Europe/London")).plusDays(2)
			.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

		String body = get(token, "/api/slots?service=leak-repair&date=%s&addressId=%s".formatted(monday, address))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		List<Object> slots = JsonPath.read(body, "$.slots");
		assertThat(slots).hasSize(15); // 09:00-16:00 every half hour for a 1-hour job
	}

	@Test
	void plumberHasAFiveStarRatingAndEarnings() throws Exception {
		String token = login(DemoDataLoader.PLUMBER);
		String plumberId = JsonPath.read(get(token, "/api/users/me").andReturn().getResponse().getContentAsString(),
				"$.id");

		get(token, "/api/providers/" + plumberId + "/reviews")
			.andExpect(jsonPath("$.averageRating").value(5.0))
			.andExpect(jsonPath("$.reviewCount").value(1));
		get(token, "/api/provider/earnings").andExpect(jsonPath("$.completedJobs").value(1));
		get(token, "/api/provider/onboarding").andExpect(jsonPath("$.status").value("APPROVED"));
	}

	@Test
	void adminSeesThePendingProvider() throws Exception {
		get(login(DemoDataLoader.ADMIN), "/api/admin/providers")
			.andExpect(jsonPath("$.items[0].email").value(DemoDataLoader.PENDING));
	}

	@Test
	void runningAgainChangesNothing() throws Exception {
		Integer before = this.jdbc.queryForObject("SELECT count(*) FROM users", Integer.class);

		this.loader.run(null);

		assertThat(this.jdbc.queryForObject("SELECT count(*) FROM users", Integer.class)).isEqualTo(before);
	}

	private String login(String email) throws Exception {
		String body = this.mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, DemoDataLoader.PASSWORD)))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.accessToken");
	}

	private ResultActions get(String token, String path) throws Exception {
		return this.mockMvc.perform(
				org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path)
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

}
