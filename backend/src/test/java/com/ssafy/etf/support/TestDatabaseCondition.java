package com.ssafy.etf.support;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.DockerClientFactory;

/**
 * DB 테스트를 돌릴 곳이 없으면(로컬 DB를 고르지 않았고 Docker도 없으면) 건너뛴다.
 */
public class TestDatabaseCondition implements ExecutionCondition {

	@Override
	public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
		if (TestDatabaseConfig.usesLocalDatabase()) {
			return ConditionEvaluationResult.enabled("TEST_DB=local: 로컬 MySQL 사용");
		}
		if (DockerClientFactory.instance().isDockerAvailable()) {
			return ConditionEvaluationResult.enabled("Testcontainers MySQL 사용");
		}
		return ConditionEvaluationResult.disabled("Docker가 없다. 로컬 MySQL로 돌리려면 TEST_DB=local");
	}
}
