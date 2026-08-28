package com.razorpay.recovery.repository;

import com.razorpay.recovery.entity.OutcomeTracking;
import com.razorpay.recovery.enums.StoppedReason;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OutcomeTrackingRepository extends JpaRepository<OutcomeTracking, Long> {

    Optional<OutcomeTracking> findByEventId(UUID eventId);

    List<OutcomeTracking> findByRetrySuccess(boolean success);

    long countByRetrySuccess(boolean success);

    long countByStoppedReason(StoppedReason reason);
}
