package com.DelayedPay.DelayedPay.notifications.repository;

import com.DelayedPay.DelayedPay.notifications.domain.Notification;
import com.DelayedPay.DelayedPay.payment.domain.NotificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
  List<Notification> findByStatusAndNextAttemptAtLessThanEqual(
      NotificationStatus status, Instant now);
}
