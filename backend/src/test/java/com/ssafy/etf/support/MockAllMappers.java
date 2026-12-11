package com.ssafy.etf.support;

import org.apache.ibatis.annotations.Mapper;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.transaction.support.TransactionOperations;

/**
 * DB 없이 앱을 띄우려고 모든 {@code @Mapper}를 Mock으로 등록한다. 매퍼를 이름으로 나열하지 않아서
 * develop에 매퍼가 늘어도 이 테스트를 고치지 않는다. 명세만 읽으므로 Mock은 동작하지 않아도 된다.
 * 트랜잭션 관리자가 없으므로 서비스가 받는 {@link TransactionOperations}도 트랜잭션 없이 실행하는 것으로 둔다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class MockAllMappers {

	@Bean
	TransactionOperations transactionOperations() {
		return TransactionOperations.withoutTransaction();
	}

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
