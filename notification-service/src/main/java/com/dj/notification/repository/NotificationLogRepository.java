package com.dj.notification.repository;

import com.dj.notification.entity.Channel;
import com.dj.notification.entity.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, UUID> {

    Optional<NotificationLog> findByPaymentIdAndChannel(UUID paymentId, Channel channel);

    List<NotificationLog> findTop50ByOrderByUpdatedAtDesc();

    List<NotificationLog> findTop50ByAccountIdOrderByUpdatedAtDesc(String accountId);
}
