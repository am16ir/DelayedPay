package com.DelayedPay.DelayedPay.notifications.repository;

import com.DelayedPay.DelayedPay.notifications.domain.Notification;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {}
