package com.uel.homehelp.notification;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface NotificationRepository extends JpaRepository<Notification, UUID> {

	Page<Notification> findByUserId(UUID userId, Pageable pageable);

	Page<Notification> findByUserIdAndReadAtIsNull(UUID userId, Pageable pageable);

	long countByUserIdAndReadAtIsNull(UUID userId);

	/** Marks one of the user's notifications read; returns 0 if it isn't theirs. Already-read ones keep their time. */
	@Modifying
	@Query("""
			update Notification n set n.readAt = coalesce(n.readAt, :now)
			where n.id = :id and n.userId = :userId""")
	int markRead(@Param("userId") UUID userId, @Param("id") UUID id, @Param("now") Instant now);

	@Modifying
	@Query("update Notification n set n.readAt = :now where n.userId = :userId and n.readAt is null")
	int markAllRead(@Param("userId") UUID userId, @Param("now") Instant now);

}
