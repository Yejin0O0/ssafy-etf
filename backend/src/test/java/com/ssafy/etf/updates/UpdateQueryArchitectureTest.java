package com.ssafy.etf.updates;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * 소식 조회는 요청 중에 외부 API와 LLM을 부르지 않는다 (UPD-01~05, ADR 0038, Issue #349). 조회 클래스가 출처 클라이언트·HTTP
 * 클라이언트에 기대지 않는지 본다.
 */
@AnalyzeClasses(packages = "com.ssafy.etf.updates", importOptions = ImportOption.DoNotIncludeTests.class)
class UpdateQueryArchitectureTest {

	@ArchTest
	static final ArchRule queryCallsNoExternalApi = noClasses()
		.that().haveSimpleNameStartingWith("UpdateQuery").or().haveSimpleName("UpdateController")
		.or().haveSimpleName("UpdateBoard").or().haveSimpleName("UpdateHoldingIndex")
		.should().dependOnClassesThat().haveSimpleNameEndingWith("Client")
		.orShould().dependOnClassesThat().haveSimpleName("UpdateCaller")
		.orShould().dependOnClassesThat().resideInAnyPackage("org.springframework.web.client..", "java.net.http..");
}
