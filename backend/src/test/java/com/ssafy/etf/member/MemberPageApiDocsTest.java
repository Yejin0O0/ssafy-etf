package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.json.JsonMapper;

/** 실제 springdoc 명세를 DB 없이 검증하고 FE 타입 생성에도 사용한다. */
@SpringBootTest(properties = {
	"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
	"spring.flyway.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MemberPageApiDocsTest {

	/**
	 * DB 없이 앱을 띄우려고 모든 {@code @Mapper}를 Mock으로 등록한다. 매퍼를 이름으로 나열하지 않아서
	 * develop에 매퍼가 늘어도 이 테스트를 고치지 않는다. 명세만 읽으므로 Mock은 동작하지 않아도 된다.
	 */
	@TestConfiguration(proxyBeanMethods = false)
	static class MockAllMappers {

		@Bean
		static BeanDefinitionRegistryPostProcessor mockAllMappers() {
			return registry -> {
				var scanner = new ClassPathScanningCandidateComponentProvider(false) {
					@Override
					protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
						return definition.getMetadata().isInterface();
					}
				};
				scanner.addIncludeFilter(new AnnotationTypeFilter(Mapper.class));
				for (var candidate : scanner.findCandidateComponents("com.ssafy.etf")) {
					Class<?> type = loadClass(candidate.getBeanClassName());
					registry.registerBeanDefinition(type.getName(), mockDefinition(type));
				}
			};
		}

		private static <T> RootBeanDefinition mockDefinition(Class<T> type) {
			return new RootBeanDefinition(type, () -> Mockito.mock(type));
		}

		private static Class<?> loadClass(String name) {
			try {
				return Class.forName(name);
			} catch (ClassNotFoundException ex) {
				throw new IllegalStateException(ex);
			}
		}
	}

	@Autowired
	private MockMvc mvc;

	@Test
	@DisplayName("공개 회원 명세에 개인정보가 없고 nullable 필드와 오류를 명시한다")
	void publicSchema() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		var docs = JsonMapper.builder().build().readTree(body);
		var schema = docs.at("/components/schemas/MemberPageResponse");
		assertThat(schema.path("properties").has("email")).isFalse();
		assertThat(schema.path("properties").has("loginType")).isFalse();
		assertThat(schema.path("properties").has("following")).isTrue();
		assertThat(docs
			.at("/paths/~1api~1v1~1members~1{memberId}/get/responses/404/content/application~1problem+json/schema/$ref")
			.asText())
			.isEqualTo("#/components/schemas/ProblemResponse");
		var followItem = docs.at("/components/schemas/FollowMemberItem/properties");
		assertThat(followItem.has("email")).isFalse();
		assertThat(followItem.path("profileType").path("type").toString()).contains("null");
		for (String path : new String[] {"followers", "following"}) {
			var operation = docs.at("/paths/~1api~1v1~1members~1{memberId}~1" + path + "/get");
			assertThat(operation.at("/responses/200/content/*~1*/schema/$ref").asText())
				.isEqualTo("#/components/schemas/FollowMemberListResponse");
			assertThat(operation.at("/responses/404/content/application~1problem+json/schema/$ref").asText())
				.isEqualTo("#/components/schemas/ProblemResponse");
		}
		String output = System.getProperty("member.apiDocsOutput");
		if (output != null) {
			Files.writeString(Path.of(output), body);
		}
	}
}
