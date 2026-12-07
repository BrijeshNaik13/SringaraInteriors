package com.shringara.interiors.dto;
import java.time.Instant;
public record NotificationResponse(Long id,String type,String title,String message,Long orderId,boolean read,Instant createdAt) {}
