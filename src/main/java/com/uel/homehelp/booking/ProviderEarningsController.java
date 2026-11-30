package com.uel.homehelp.booking;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.uel.homehelp.auth.CurrentUserId;

/** A provider's earnings from simulated payments. {@code /api/provider/**} is PROVIDER-only. */
@RestController
@RequestMapping("/api/provider/earnings")
@Tag(name = "Provider jobs")
class ProviderEarningsController {

	private final PaymentService payments;

	ProviderEarningsController(PaymentService payments) {
		this.payments = payments;
	}

	@GetMapping
	@Operation(summary = "My earnings",
			description = "Completed jobs plus late-cancellation fees, minus 20% commission. Paid jobs that aren't done "
					+ "yet are shown separately as upcoming.")
	PaymentService.Earnings earnings(@CurrentUserId UUID userId) {
		return this.payments.earnings(userId);
	}

}
