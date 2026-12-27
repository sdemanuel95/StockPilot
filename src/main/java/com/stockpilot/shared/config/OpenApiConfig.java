package com.stockpilot.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.tags.Tag;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI stockPilotOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("StockPilot API")
                        .version("v1")
                        .description("Order and inventory management API built as a modular monolith. "
                                + "All errors use the shared ApiErrorResponse contract."))
                .tags(List.of(
                        new Tag().name("Catalog").description("Product catalog and status lifecycle"),
                        new Tag().name("Inventory").description("Balances, movement history and stock reservations"),
                        new Tag().name("Inventory (Legacy)").description("Backward-compatible stock endpoints"),
                        new Tag().name("Customers").description("Customer management"),
                        new Tag().name("Orders").description("Order lifecycle with stock holds and idempotency"),
                        new Tag().name("System").description("Health information")
                ));
    }
}
