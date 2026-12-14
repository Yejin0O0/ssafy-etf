package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * ETF 평가는 추천 점수에 영향을 주지 않는다 (MVP-D08, Issue #238). 추천 Mapper SQL은 Java 의존이 아니라
 * ArchitectureTest가 잡지 못하므로 평가 테이블 이름이 없는지 확인한다.
 */
class RecommendationRatingIndependenceTest {

	private static final Path MAPPER_DIR = Path.of("src/main/resources/mapper");
	private static final String RECOMMENDATION_NAMESPACE = "namespace=\"com.ssafy.etf.recommendation.";

	@Test
	@DisplayName("추천 Mapper SQL은 ETF 평가 테이블을 읽지 않는다")
	void recommendationMappersDoNotReadRatings() throws IOException {
		List<Path> recommendationMappers;
		try (Stream<Path> files = Files.list(MAPPER_DIR)) {
			recommendationMappers = files.filter(file -> file.toString().endsWith(".xml"))
				.filter(RecommendationRatingIndependenceTest::isRecommendationMapper)
				.toList();
		}

		assertThat(recommendationMappers).isNotEmpty();
		for (Path mapper : recommendationMappers) {
			assertThat(Files.readString(mapper, StandardCharsets.UTF_8)).as(mapper.toString())
				.doesNotContain("etf_rating");
		}
	}

	private static boolean isRecommendationMapper(Path file) {
		try {
			return Files.readString(file, StandardCharsets.UTF_8).contains(RECOMMENDATION_NAMESPACE);
		} catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}
}
