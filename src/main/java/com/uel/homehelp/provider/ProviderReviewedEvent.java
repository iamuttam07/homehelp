package com.uel.homehelp.provider;

import java.util.UUID;

/**
 * Published inside the transaction when an admin approves or rejects a provider.
 *
 * @param reason the rejection reason; null when approved
 */
public record ProviderReviewedEvent(UUID providerId, boolean approved, String reason) {
}
