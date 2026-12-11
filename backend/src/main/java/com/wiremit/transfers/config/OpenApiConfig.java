package com.wiremit.transfers.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI docs.
 * UI:   http://localhost:8080/swagger-ui.html
 * JSON: http://localhost:8080/v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI transfersOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Wiremit Transfers API")
                .version("v1")
                .description("Customers send USD to their saved recipients. "
                        + "Fee: 3% of the amount, minimum USD 2.00. Amount must be between USD 10 and USD 1,000."));
    }
}
