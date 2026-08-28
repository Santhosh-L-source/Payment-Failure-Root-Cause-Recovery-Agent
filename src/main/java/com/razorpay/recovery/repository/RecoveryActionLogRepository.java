package com.razorpay.recovery.repository;

import com.razorpay.recovery.entity.RecoveryActionLog;
import com.razorpay.recovery.enums.FailureBucket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RecoveryActionLogRepository extends JpaRepository<RecoveryActionLog, UUID> {

    List<RecoveryActionLog> findByEventId(UUID eventId);

    List<RecoveryActionLog> findByPredictedBucket(FailureBucket bucket);

    long countByPredictedBucket(FailureBucket bucket);
}
