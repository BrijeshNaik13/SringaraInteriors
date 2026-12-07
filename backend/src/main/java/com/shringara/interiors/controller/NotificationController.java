package com.shringara.interiors.controller;
import com.shringara.interiors.dto.AnnouncementRequest;
import com.shringara.interiors.dto.NotificationResponse;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
@RestController
public class NotificationController {
    private final NotificationService notifications;
    public NotificationController(NotificationService notifications) { this.notifications=notifications; }
    @GetMapping("/api/notifications") public List<NotificationResponse> customerList(@AuthenticationPrincipal User user) { return notifications.customerList(user.getId()); }
    @GetMapping("/api/notifications/unread-count") public Map<String,Long> unread(@AuthenticationPrincipal User user) { return Map.of("count",notifications.unread(user.getId())); }
    @PatchMapping("/api/notifications/{id}/read") @ResponseStatus(HttpStatus.NO_CONTENT) public void read(@AuthenticationPrincipal User user,@PathVariable Long id) { notifications.read(user.getId(),id); }
    @PatchMapping("/api/notifications/read-all") @ResponseStatus(HttpStatus.NO_CONTENT) public void readAll(@AuthenticationPrincipal User user) { notifications.readAll(user.getId()); }
    @DeleteMapping("/api/notifications/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@AuthenticationPrincipal User user,@PathVariable Long id) { notifications.delete(user.getId(),id); }
    @GetMapping("/api/admin/notifications") public List<NotificationResponse> adminList() { return notifications.adminList(); }
    @PostMapping("/api/admin/notifications/announcement") public Map<String,Integer> announce(@Valid @RequestBody AnnouncementRequest body) { return Map.of("recipients",notifications.announce(body)); }
}
