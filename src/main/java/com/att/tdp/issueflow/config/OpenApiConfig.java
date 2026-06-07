package com.att.tdp.issueflow.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes a "bearerAuth" scheme so Swagger UI renders an Authorize button: obtain a
 * token via POST /auth/login, paste it in, and every protected endpoint becomes
 * directly callable from the browser.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI issueFlowOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("IssueFlow API")
                        .description("Ticket Management Backend Platform — REST API for users, projects, "
                                + "tickets, comments, attachments, audit logs, and bulk import/export.")
                        .version("v1"))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                                .name(BEARER_SCHEME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
