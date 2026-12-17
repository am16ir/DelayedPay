package com.DelayedPay.DelayedPay.notifications.repository;

import com.DelayedPay.DelayedPay.notifications.domain.NotificationAttempt;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationAttemptRepository extends JpaRepository<NotificationAttempt, UUID> {

  List<NotificationAttempt> findByNotificationIdOrderByAttemptNumberAsc(UUID notificationId);
}
