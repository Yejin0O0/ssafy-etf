package com.ssafy.etf.global.config;

import static io.swagger.v3.oas.annotations.enums.SecuritySchemeType.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;

/**
 * API 명세 공통 설정 (API 규약 8절). 명세 그룹을 나눠도 모든 그룹에 적용한다.
 * <ul>
 *   <li>로그인이 필요한 API는 {@code @SecurityRequirement(name = BEARER_AUTH)}로 표시한다 (API 규약 9절).</li>
 *   <li>모든 4xx·5xx 응답의 본문은 {@code application/problem+json} + {@link ProblemResponse}로 바꾼다 (API 규약 6절).
 *   {@code @ApiResponse}에 {@code content}가 없으면 springdoc이 정상 반환형을 오류 응답에도 붙이기 때문이다.
 *   컨트롤러는 오류 응답에 상태 코드와 오류 코드({@code description})만 적는다.</li>
 *   <li>{@code @Schema(nullable = true)}인 객체 필드는 {@code $ref}와 {@code null}의 {@code oneOf}로 바꾼다. springdoc이 내는
 *   {@code {"type": "null", "$ref": ...}}은 FE 생성 타입(openapi-typescript)이 {@code type}을 무시해 {@code null}이 빠진다.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@SecurityScheme(name = OpenApiConfig.BEARER_AUTH, type = HTTP, scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {

	public static final String BEARER_AUTH = "bearerAuth";

	@Bean
	GlobalOpenApiCustomizer problemResponseCustomizer() {
		return openApi -> {
			Components components = openApi.getComponents() != null ? openApi.getComponents() : new Components();
			openApi.setComponents(components);
			// ProblemResponse와 그 안의 FieldErrorResponse를 스키마로 등록한다
			ModelConverters.getInstance().readAll(new AnnotatedType(ProblemResponse.class))
				.forEach(components::addSchemas);
			Content problem = new Content().addMediaType(ProblemResponse.MEDIA_TYPE,
				new MediaType().schema(new Schema<>().$ref("#/components/schemas/ProblemResponse")));
			if (openApi.getPaths() == null) {
				return;
			}
			openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
				if (operation.getResponses() == null) {
					return;
				}
				operation.getResponses().forEach((status, response) -> {
					if (isError(status)) {
						response.setContent(problem);
					}
				});
			}));
		};
	}

	@Bean
	GlobalOpenApiCustomizer nullableObjectCustomizer() {
		return openApi -> {
			if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
				return;
			}
			openApi.getComponents().getSchemas().values().forEach(schema -> {
				Map<String, Schema> properties = schema.getProperties();
				if (properties != null) {
					properties.replaceAll((name, property) -> nullableRef(property));
				}
			});
		};
	}

	/** {@code $ref}에 null이 붙은 필드면 {@code oneOf: [$ref, null]}로 바꾸고, 아니면 그대로 둔다 */
	private static Schema nullableRef(Schema property) {
		boolean nullable = Boolean.TRUE.equals(property.getNullable())
			|| property.getTypes() != null && property.getTypes().contains("null")
			|| "null".equals(property.getType());
		if (property.get$ref() == null || !nullable) {
			return property;
		}
		Schema<Object> ref = new JsonSchema().$ref(property.get$ref());
		Schema<Object> none = new JsonSchema().types(Set.of("null"));
		Schema<Object> replaced = new JsonSchema().oneOf(List.of(ref, none));
		replaced.setSpecVersion(SpecVersion.V31);
		replaced.setDescription(property.getDescription());
		return replaced;
	}

	private static boolean isError(String status) {
		return status.startsWith("4") || status.startsWith("5");
	}
}
