package com.shringara.interiors.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
@EnableConfigurationProperties(RazorpayProperties.class)
public class RazorpayConfiguration {
    private static final Logger log = LoggerFactory.getLogger(RazorpayConfiguration.class);

    @org.springframework.context.annotation.Bean
    ApplicationRunner reportTestPaymentConfiguration(RazorpayProperties properties) {
        return args -> {
            if (!properties.isTestModeConfigured()) {
                log.error("Razorpay payments are disabled: configure a Razorpay TEST key ID (rzp_test_...) and its matching secret using RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET.");
            }
        };
    }
}
