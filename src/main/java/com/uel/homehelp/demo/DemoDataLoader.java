package com.uel.homehelp.demo;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates demo accounts and data for the frontend when {@code HOMEHELP_DEMO_DATA=true}.
 * Runs once: if the demo customer already exists, it does nothing. All accounts use the
 * password {@value #PASSWORD}. Never enable this outside local development.
 *
 * <p>Writes straight to the database (like a seed script), so it stays independent of
 * the feature packages' internals.
 */
@Component
@ConditionalOnProperty(name = "homehelp.demo-data.enabled", havingValue = "true")
class DemoDataLoader implements ApplicationRunner {

	static final String PASSWORD = "demo-password";

	static final String CUSTOMER = "demo.customer@homehelp.dev";

	static final String PLUMBER = "demo.plumber@homehelp.dev";

	static final String CLEANER = "demo.cleaner@homehelp.dev";

	static final String PENDING = "demo.pending@homehelp.dev";

	static final String ADMIN = "demo.admin@homehelp.dev";

	private static final ZoneId LONDON = ZoneId.of("Europe/London");

	private static final Logger logger = LoggerFactory.getLogger(DemoDataLoader.class);

	private final JdbcTemplate jdbc;

	private final PasswordEncoder passwordEncoder;

	DemoDataLoader(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
		this.jdbc = jdbc;
		this.passwordEncoder = passwordEncoder;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		Integer existing = this.jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class,
				CUSTOMER);
		if (existing != null && existing > 0) {
			logger.info("Demo data already present; skipping.");
			return;
		}
		String hash = this.passwordEncoder.encode(PASSWORD);

		UUID admin = user(ADMIN, hash, "Demo Admin", null, "ADMIN");
		UUID customer = user(CUSTOMER, hash, "Asha Patel", "+447700900123", "CUSTOMER");
		UUID home = this.jdbc.queryForObject("""
				INSERT INTO addresses (user_id, label, line1, line2, city, postcode, country_code, latitude, longitude,
				    is_default)
				VALUES (?, 'Home', '12 Brick Lane', 'Flat 3', 'London', 'E1 6AN', 'GB', 51.5202, -0.0716, true)
				RETURNING id""", UUID.class, customer);

		UUID plumber = provider(PLUMBER, hash, "Ravi Kumar", "Gas Safe registered plumber. Leaks, taps, and boilers.",
				12, "APPROVED", 51.5150, -0.0750, admin,
				List.of("leak-repair", "tap-replacement", "toilet-repair", "boiler-service"),
				List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
						DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
				"09:00", "17:00");
		UUID cleaner = provider(CLEANER, hash, "Grace Okafor", "Thorough, friendly cleaning. Own supplies.", 6,
				"APPROVED", 51.5300, -0.1000, admin,
				List.of("standard-home-clean", "deep-clean", "oven-clean", "end-of-tenancy-clean"),
				List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
						DayOfWeek.FRIDAY),
				"08:00", "16:00");
		provider(PENDING, hash, "Sam Lee", "Mobile barber.", 3, "PENDING_REVIEW", 51.5100, -0.0900, null,
				List.of("mens-haircut", "womens-haircut"), List.of(DayOfWeek.SATURDAY), "10:00", "16:00");

		// A finished, paid, and reviewed job last week...
		Instant lastWeek = LocalDate.now(LONDON).minusDays(7).atTime(10, 0).atZone(LONDON).toInstant();
		UUID done = booking(customer, plumber, home, "leak-repair", lastWeek, "COMPLETED");
		event(done, "CREATED", null, "CONFIRMED", customer, "CUSTOMER", lastWeek.minus(3, ChronoUnit.DAYS));
		event(done, "STARTED", "CONFIRMED", "IN_PROGRESS", plumber, "PROVIDER", lastWeek);
		event(done, "COMPLETED", "IN_PROGRESS", "COMPLETED", plumber, "PROVIDER", lastWeek.plus(1, ChronoUnit.HOURS));
		this.jdbc.update("""
				INSERT INTO reviews (booking_id, customer_id, provider_id, service_name, rating, comment)
				VALUES (?, ?, ?, 'Leak repair', 5, 'Arrived on time and fixed the leak in twenty minutes.')""",
				done, customer, plumber);

		// ...and an upcoming one, on the next weekday at least two days away.
		LocalDate day = LocalDate.now(LONDON).plusDays(2);
		while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
			day = day.plusDays(1);
		}
		Instant upcomingStart = day.atTime(LocalTime.of(10, 0)).atZone(LONDON).toInstant();
		UUID upcoming = booking(customer, cleaner, home, "standard-home-clean", upcomingStart, "CONFIRMED");
		event(upcoming, "CREATED", null, "CONFIRMED", customer, "CUSTOMER", Instant.now());

		logger.info("Demo data created. Log in as {}, {}, {}, or {} (see README for the password).", CUSTOMER, PLUMBER,
				CLEANER, ADMIN);
	}

	private UUID user(String email, String hash, String name, String phone, String role) {
		return this.jdbc.queryForObject("""
				INSERT INTO users (email, password_hash, full_name, phone, role) VALUES (?, ?, ?, ?, ?)
				RETURNING id""", UUID.class, email, hash, name, phone, role);
	}

	private UUID provider(String email, String hash, String name, String bio, int years, String status,
			double latitude, double longitude, UUID reviewedBy, List<String> skills, List<DayOfWeek> days, String start,
			String end) {
		UUID id = user(email, hash, name, null, "PROVIDER");
		this.jdbc.update("""
				INSERT INTO provider_profiles (user_id, bio, years_of_experience, status, base_latitude, base_longitude,
				    service_radius_km, time_zone, submitted_at, reviewed_at, reviewed_by)
				VALUES (?, ?, ?, ?, ?, ?, 10, 'Europe/London', now(), CASE WHEN ? = 'APPROVED' THEN now() END, ?)""",
				id, bio, years, status, latitude, longitude, status, reviewedBy);
		for (String slug : skills) {
			this.jdbc.update("INSERT INTO provider_services (provider_id, service_id) SELECT ?, id FROM services WHERE slug = ?",
					id, slug);
		}
		for (DayOfWeek day : days) {
			this.jdbc.update("""
					INSERT INTO provider_availability (provider_id, day_of_week, start_time, end_time)
					VALUES (?, ?, ?::time, ?::time)""", id, day.getValue(), start, end);
		}
		return id;
	}

	/** A paid booking at the demo address, copying the service's current name, price, and duration. */
	private UUID booking(UUID customer, UUID provider, UUID address, String serviceSlug, Instant start,
			String status) {
		Timestamp at = Timestamp.from(start);
		boolean completed = "COMPLETED".equals(status);
		UUID id = this.jdbc.queryForObject("""
				INSERT INTO bookings (customer_id, provider_id, service_id, service_slug, service_name, duration_minutes,
				    price_amount, currency, address_line1, address_line2, address_city, address_postcode,
				    address_country_code, latitude, longitude, start_at, end_at, status, started_at, completed_at, notes)
				SELECT ?, ?, s.id, s.slug, s.name, s.duration_minutes, s.base_price, s.currency,
				       a.line1, a.line2, a.city, a.postcode, a.country_code, a.latitude, a.longitude,
				       ?::timestamptz, ?::timestamptz + s.duration_minutes * interval '1 minute', ?,
				       CASE WHEN ? THEN ?::timestamptz END,
				       CASE WHEN ? THEN ?::timestamptz + s.duration_minutes * interval '1 minute' END,
				       'Demo booking'
				FROM services s, addresses a WHERE s.slug = ? AND a.id = ?
				RETURNING id""", UUID.class, customer, provider, at, at, status, completed, at, completed, at,
				serviceSlug, address);
		this.jdbc.update("""
				INSERT INTO payments (booking_id, reference, amount, currency, status, paid_at)
				SELECT id, 'sim_demo_' || substr(replace(id::text, '-', ''), 1, 16), price_amount, currency, 'PAID', now()
				FROM bookings WHERE id = ?""", id);
		return id;
	}

	private void event(UUID booking, String type, String from, String to, UUID actor, String role, Instant at) {
		this.jdbc.update("""
				INSERT INTO booking_events (booking_id, type, from_status, to_status, actor_id, actor_role, occurred_at)
				VALUES (?, ?, ?, ?, ?, ?, ?)""", booking, type, from, to, actor, role, Timestamp.from(at));
	}

}
