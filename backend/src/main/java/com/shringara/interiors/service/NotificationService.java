package com.shringara.interiors.service;

import com.shringara.interiors.dto.AnnouncementRequest;
import com.shringara.interiors.dto.NotificationResponse;
import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.StoreNotificationRepository;
import com.shringara.interiors.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@Transactional(readOnly=true)
public class NotificationService {
    private final StoreNotificationRepository notifications;
    private final UserRepository users;
    public NotificationService(StoreNotificationRepository notifications,UserRepository users) { this.notifications=notifications;this.users=users; }
    @Transactional public void customer(Long userId,String type,String title,String message,Long orderId) {
        if(userId!=null) notifications.save(new StoreNotification(userId,NotificationAudience.CUSTOMER,type,title,message,orderId));
    }
    @Transactional public void admins(String type,String title,String message,Long orderId) { notifications.save(new StoreNotification(null,NotificationAudience.ADMIN,type,title,message,orderId)); }
    public List<NotificationResponse> customerList(Long userId) { return notifications.findAllByUserIdOrderByCreatedAtDesc(userId).stream().map(this::view).toList(); }
    public long unread(Long userId) { return notifications.countByUserIdAndReadFalse(userId); }
    @Transactional public void read(Long userId,Long id) { StoreNotification item=notifications.findByIdAndUserId(id,userId).orElseThrow(()->new EntityNotFoundException("Notification not found."));item.markRead(); }
    @Transactional public void readAll(Long userId) { notifications.findAllByUserIdOrderByCreatedAtDesc(userId).stream().filter(n->!n.isRead()).forEach(StoreNotification::markRead); }
    @Transactional public void delete(Long userId,Long id) { StoreNotification item=notifications.findByIdAndUserId(id,userId).orElseThrow(()->new EntityNotFoundException("Notification not found."));notifications.delete(item); }
    public List<NotificationResponse> adminList() { return notifications.findAllByAudienceOrderByCreatedAtDesc(NotificationAudience.ADMIN).stream().map(this::view).toList(); }
    @Transactional public int announce(AnnouncementRequest body) {
        List<User> customers=users.findAllByRoleAndAccountStatus(UserRole.CUSTOMER,AccountStatus.ACTIVE);
        notifications.saveAll(customers.stream().map(u->new StoreNotification(u.getId(),NotificationAudience.CUSTOMER,"ANNOUNCEMENT",body.title().trim(),body.message().trim(),null)).toList());
        return customers.size();
    }
    private NotificationResponse view(StoreNotification n) { return new NotificationResponse(n.getId(),n.getType(),n.getTitle(),n.getMessage(),n.getOrderId(),n.isRead(),n.getCreatedAt()); }
}
