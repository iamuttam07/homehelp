package com.uel.homehelp.review;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ReviewRepository extends JpaRepository<Review, UUID> {

	Optional<Review> findByBookingId(UUID bookingId);

	boolean existsByBookingId(UUID bookingId);

	Page<Review> findByProviderId(UUID providerId, Pageable pageable);

	@Query("select new com.uel.homehelp.review.RatingStats(avg(r.rating), count(r)) from Review r where r.providerId = :providerId")
	RatingStats statsFor(@Param("providerId") UUID providerId);

}
