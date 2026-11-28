package com.dj.payment.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Allows the live dashboard (served by notification-service on :8083) to submit payments.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/payments/**")
                .allowedOrigins("http://localhost:8083")
                .allowedMethods("GET", "POST")
                .exposedHeaders("X-Correlation-Id");
    }
}
