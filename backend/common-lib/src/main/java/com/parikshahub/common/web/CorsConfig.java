package com.parikshahub.common.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Without this, Spring rejects every cross-origin request with a flat 403
 * "Invalid CORS request" - including the browser's preflight OPTIONS call -
 * before it even reaches a controller. The frontend (served from its own
 * origin, e.g. http://localhost:5173 in dev or http://localhost:4173 from
 * Docker) is a different origin from any backend port, so without this
 * config the UI cannot call the API at all.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Value("${cors.allowed-origins:http://localhost:5173,http://localhost:4173}")
    private String[] allowedOrigins;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }
}
