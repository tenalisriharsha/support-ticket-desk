package com.supportdesk.backend.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI supportTicketDeskOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Support Ticket Desk API")
                        .description("Helpdesk REST API: tickets, comments, attachments metadata, "
                                + "activity history and (in later phases) SLA tracking.")
                        .version("v1")
                        .contact(new Contact().name("Support Ticket Desk")))
                .components(new io.swagger.v3.oas.models.Components()
                        .addSecuritySchemes("basicAuth",
                                new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic")));
    }
}
