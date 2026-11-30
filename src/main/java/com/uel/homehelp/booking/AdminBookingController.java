package com.uel.homehelp.booking;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.uel.homehelp.auth.CurrentUserId;
import com.uel.homehelp.booking.BookingDtos.BookingResponse;
import com.uel.homehelp.booking.BookingDtos.ReasonRequest;
import com.uel.homehelp.common.web.PageResponse;

/** Admin booking list and actions. {@code /api/admin/**} is ADMIN-only. Admins read one booking via GET /api/bookings/{id}. */
@RestController
@RequestMapping("/api/admin/bookings")
@Tag(name = "Admin: bookings", description = "Intervene in bookings (admins only)")
class AdminBookingController {

	private final BookingService bookings;

	private final BookingViews views;

	AdminBookingController(BookingService bookings, BookingViews views) {
		this.bookings = bookings;
		this.views = views;
	}

	@GetMapping
	@Operation(summary = "List all bookings", description = "Soonest first, optionally by status. Includes customer and provider.")
	PageResponse<BookingResponse> list(@RequestParam(name = "status", required = false) BookingStatus status,
			@RequestParam(name = "page", defaultValue = "0") @Min(0) int page,
			@RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(50) int size,
			@RequestParam(name = "timeZone", defaultValue = SlotService.DEFAULT_TIME_ZONE) @Size(max = 50) String timeZone) {
		return this.views.page(this.bookings.listAll(status, page, size), SlotHoldService.zone(timeZone));
	}

	@PostMapping("/{id}/cancel")
	@Operation(summary = "Cancel any booking", description = "CONFIRMED or IN_PROGRESS. A reason is required.")
	BookingResponse cancel(@CurrentUserId UUID adminId, @PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
			@RequestParam(name = "timeZone", defaultValue = SlotService.DEFAULT_TIME_ZONE) @Size(max = 50) String timeZone) {
		return this.views.detail(this.bookings.cancelByAdmin(adminId, id, request.reason()),
				SlotHoldService.zone(timeZone));
	}

}
