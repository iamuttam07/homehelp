package com.uel.homehelp.review;

/** Query result: a provider's average rating (null with no reviews) and review count. */
record RatingStats(Double average, Long count) {
}
