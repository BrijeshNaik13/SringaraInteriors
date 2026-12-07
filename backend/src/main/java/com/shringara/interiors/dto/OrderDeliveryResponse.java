package com.shringara.interiors.dto;

public record OrderDeliveryResponse(String recipientName, String phone, String addressLine1,
                                    String addressLine2, String city, String region,
                                    String postalCode, String countryCode) {}
