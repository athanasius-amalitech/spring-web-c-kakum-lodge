package com.kakum.lodge.config;

import com.kakum.lodge.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String API_ERROR = "ApiError";

    @Bean
    public OpenAPI lodgeApi() {
        return new OpenAPI().info(new Info()
                .title("Kakum Lodge Cabins API")
                .version("1.1.0")
                .description("Cabins, bookings, retry-safe booking, booking history and an "
                        + "availability calendar. Every error uses the ApiError body."));
    }

    /**
     * Every error in this API has the same body, so it is attached to every 4xx response here
     * once, instead of being repeated in each controller annotation.
     */
    @Bean
    public OpenApiCustomizer apiErrorOnEveryErrorResponse() {
        return openApi -> {
            Schema<?> apiError = ModelConverters.getInstance()
                    .readAllAsResolvedSchema(ApiError.class).schema;
            openApi.getComponents().addSchemas(API_ERROR, apiError);
            openApi.getPaths().values().forEach(path -> path.readOperations()
                    .forEach(operation -> operation.getResponses().forEach((code, response) -> {
                        if (code.startsWith("4")) {
                            response.setContent(apiErrorContent());
                        }
                    })));
        };
    }

    private static Content apiErrorContent() {
        Schema<?> reference = new Schema<>().$ref("#/components/schemas/" + API_ERROR);
        return new Content().addMediaType("application/json", new MediaType().schema(reference));
    }
}
