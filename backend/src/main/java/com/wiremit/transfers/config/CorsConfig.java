package com.wiremit.transfers.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Which web pages may call this API from a browser.
 *
 * With docker compose the web page is served by nginx, which proxies /api to this service, so the
 * browser never makes a cross-origin call. CORS is needed when:
 *  - frontend/index.html is opened straight from disk: browsers then send {@code Origin: null};
 *  - the page is served from another local port (e.g. a "Live Server" on localhost:5500).
 *
 * Allowing "null" is fine for this local demo because the API has no login and no cookies.
 * In production you would set CORS_ALLOWED_ORIGINS to the real site only.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    static final String DEFAULT_ORIGINS = "http://localhost:*,http://127.0.0.1:*,null";

    private final String[] allowedOrigins;

    public CorsConfig(@Value("${app.cors.allowed-origins:" + DEFAULT_ORIGINS + "}") String[] allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns(allowedOrigins)
                .allowedMethods("GET", "POST", "PATCH", "OPTIONS")
                .allowedHeaders("Content-Type");
    }
}
