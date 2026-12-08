package com.ssafy.etf.global.config;

import static io.swagger.v3.oas.annotations.enums.SecuritySchemeType.*;

import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;

/**
 * API 명세 공통 설정 (API 규약 8절). 명세 그룹을 나눠도 모든 그룹에 적용한다.
 * <ul>
 *   <li>로그인이 필요한 API는 {@code @SecurityRequirement(name = BEARER_AUTH)}로 표시한다 (API 규약 9절).</li>
 *   <li>모든 4xx·5xx 응답의 본문은 {@code application/problem+json} + {@link ProblemResponse}로 바꾼다 (API 규약 6절).
 *   {@code @ApiResponse}에 {@code content}가 없으면 springdoc이 정상 반환형을 오류 응답에도 붙이기 때문이다.
 *   컨트롤러는 오류 응답에 상태 코드와 오류 코드({@code description})만 적는다.</li>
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

	private static boolean isError(String status) {
		return status.startsWith("4") || status.startsWith("5");
	}
}
