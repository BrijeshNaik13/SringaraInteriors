package com.shringara.interiors.repository;
import com.shringara.interiors.entity.NotificationAudience;
import com.shringara.interiors.entity.StoreNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface StoreNotificationRepository extends JpaRepository<StoreNotification,Long> {
    List<StoreNotification> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<StoreNotification> findByIdAndUserId(Long id,Long userId);
    long countByUserIdAndReadFalse(Long userId);
    List<StoreNotification> findAllByAudienceOrderByCreatedAtDesc(NotificationAudience audience);
}
