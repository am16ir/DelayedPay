package com.DelayedPay.DelayedPay.shared;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.lang.annotation.Annotation;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.SpringDocAnnotationsUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

  public static final String BEARER_AUTH_SCHEME = "bearerAuth";
  private static final String ERROR_SCHEMA_REF =
      "#/components/schemas/" + ApiErrorResponse.class.getSimpleName();
  private static final String JSON_MEDIA_TYPE = "application/json";
  private static final Set<String> ERROR_RESPONSE_CODES =
      Set.of("400", "401", "403", "404", "409", "422", "500", "503");

  @Bean
  public OpenAPI payLinkOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("PayLink API")
                .version("v1")
                .description("PayLink bill-payment and digital wallet backend API"))
        .components(
            new Components()
                .addSecuritySchemes(
                    BEARER_AUTH_SCHEME,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
  }

  @Bean
  public OpenApiCustomizer apiErrorResponseSchemaCustomizer() {
    return openApi -> {
      Components components = openApi.getComponents();
      if (components == null) {
        components = new Components();
        openApi.setComponents(components);
      }
      SpecVersion specVersion = openApi.getSpecVersion();
      if (specVersion == null) {
        specVersion =
            openApi.getOpenapi() != null && openApi.getOpenapi().startsWith("3.1")
                ? SpecVersion.V31
                : SpecVersion.V30;
      }
      SpringDocAnnotationsUtils.resolveSchemaFromType(
          ApiErrorResponse.class, components, null, new Annotation[0], specVersion);
      if (openApi.getPaths() == null) {
        return;
      }
      openApi
          .getPaths()
          .values()
          .forEach(pathItem ->
              operations(pathItem)
                  .forEach(operation -> {
                    if (operation.getResponses() == null) {
                      return;
                    }
                    operation
                        .getResponses()
                        .forEach((statusCode, response) -> {
                          if (ERROR_RESPONSE_CODES.contains(statusCode)) {
                            attachErrorSchema(response);
                          }
                        });
                  }));
    };
  }

  private static Stream<Operation> operations(PathItem pathItem) {
    return Stream.of(
            pathItem.getGet(),
            pathItem.getPut(),
            pathItem.getPost(),
            pathItem.getDelete(),
            pathItem.getOptions(),
            pathItem.getHead(),
            pathItem.getPatch(),
            pathItem.getTrace())
        .filter(Objects::nonNull);
  }

  private static void attachErrorSchema(ApiResponse response) {
    Content content = response.getContent();
    if (content == null) {
      content = new Content();
      response.setContent(content);
    }
    MediaType mediaType = content.get(JSON_MEDIA_TYPE);
    if (mediaType == null) {
      mediaType = new MediaType();
      content.addMediaType(JSON_MEDIA_TYPE, mediaType);
    }
    if (mediaType.getSchema() == null) {
      mediaType.setSchema(new Schema<>().$ref(ERROR_SCHEMA_REF));
    }
  }
}
