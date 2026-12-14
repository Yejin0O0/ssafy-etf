package com.ssafy.etf;

import static com.tngtech.archunit.base.DescribedPredicate.*;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.*;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.*;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * BE 컨벤션 5절의 계층 규칙을 강제한다.
 */
@AnalyzeClasses(packages = "com.ssafy.etf", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	@ArchTest
	static final ArchRule CONTROLLER_DOES_NOT_CALL_REPOSITORY = noClasses()
		.that().haveSimpleNameEndingWith("Controller")
		.should().dependOnClassesThat().haveSimpleNameEndingWith("Repository")
		.orShould().dependOnClassesThat().haveSimpleNameEndingWith("Mapper")
		.because("Controller에서 Repository를 직접 호출하지 않는다 (BE 컨벤션 5절)")
		.allowEmptyShould(true);

	@ArchTest
	static final ArchRule NO_SERVICE_CYCLE_BETWEEN_DOMAINS = slices()
		.matching("com.ssafy.etf.(*)..")
		.should().beFreeOfCycles()
		.ignoreDependency(not(simpleNameEndingWith("Service")), alwaysTrue())
		.ignoreDependency(alwaysTrue(), not(simpleNameEndingWith("Service")))
		.because("도메인 간 Service가 서로를 참조하는 순환 의존을 만들지 않는다 (BE 컨벤션 5절)")
		.allowEmptyShould(true);

	@ArchTest
	static final ArchRule RECOMMENDATION_DOES_NOT_USE_EVALUATION = noClasses()
		.that().resideInAPackage("com.ssafy.etf.recommendation..")
		.should().dependOnClassesThat().resideInAPackage("com.ssafy.etf.evaluation..")
		.because("ETF 평가는 추천 점수에 영향을 주지 않는다 (MVP-D08)");
}
