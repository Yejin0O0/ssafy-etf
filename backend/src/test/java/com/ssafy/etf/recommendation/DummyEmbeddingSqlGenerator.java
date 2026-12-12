package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.TestTransaction;

import com.ssafy.etf.support.DbTest;

/**
 * 더미 ETF 임베딩 SQL(dummy-data/R__etf_embedding.sql)을 GMS로 만든다 (Issue #177, ADR 0024). 평소 테스트에는 들지 않는다(이름이
 * {@code *Test}가 아니고, {@code DUMMY_EMBEDDING_GENERATE=true}일 때만 돈다). 더미 구성종목·기초지수명을 바꿨을 때만 키가 있는 사람이 직접 돌린다.
 *
 * <pre>
 * # backend/에서. GMS_BASE_URL·GMS_API_KEY는 backend/.env 또는 환경변수로 준다
 * DUMMY_EMBEDDING_GENERATE=true TEST_DB=local \
 *   ./mvnw test -Dtest=DummyEmbeddingSqlGenerator -Dsurefire.failIfNoSpecifiedTests=false
 * </pre>
 *
 * 더미 스크립트를 테스트 트랜잭션 안에서 실행해 입력 텍스트를 만들고, GMS를 부르기 전에 롤백한다(응답을 기다리는 동안 로컬 DB 행을 잠그지 않는다).
 * 모든 응답을 받은 뒤 임시 파일에 써서 한 번에 바꾼다(중간에 멈춰도 이전 파일이 남는다). GMS에는 지어낸 기초지수명과 구성종목명만 보낸다. 키는 파일·로그에 남기지 않는다.
 */
@DbTest
@EnabledIfEnvironmentVariable(named = "DUMMY_EMBEDDING_GENERATE", matches = "true")
class DummyEmbeddingSqlGenerator {
	/** 공개 기준일(2026-12-07) 공개 뒤 */
	private static final String CREATED_AT = "2026-12-07 05:00:00";

	@Autowired
	private DataSource dataSource;
	@Autowired
	private Environment environment;

	@Test
	@DisplayName("더미 ETF 임베딩 SQL을 GMS로 다시 만든다")
	void generate() throws IOException {
		DummyEmbeddingInputs.runScript(dataSource, DummyEmbeddingInputs.ETF_SCRIPT);
		Map<String, String> texts = DummyEmbeddingInputs.texts(new JdbcTemplate(dataSource));
		texts.keySet().removeAll(DummyEmbeddingInputs.WITHOUT_EMBEDDING);
		TestTransaction.flagForRollback();
		TestTransaction.end();
		EtfEmbeddingProperties properties = Binder.get(environment)
			.bindOrCreate("etf.embedding", EtfEmbeddingProperties.class);
		// dummy 프로필은 기본 모델의 임베딩만 읽는다
		assertThat(properties.model()).as("EMBEDDING_MODEL").isEqualTo(DummyEmbeddingInputs.MODEL);
		EmbeddingClient client = new GmsEmbeddingClient(properties);

		List<String> rows = new ArrayList<>();
		texts.forEach((ticker, text) -> rows.add("('%s', UNHEX('%s'), '%s', '%s', '%s', '%s')".formatted(ticker,
			HexFormat.of().withUpperCase().formatHex(EtfEmbeddingVector.toBytes(client.embed(text))),
			text.replace("'", "''").replace("\n", "\\n"), EtfEmbeddingText.hash(text), client.model(), CREATED_AT)));

		assertThat(rows).isNotEmpty();
		Path target = DummyEmbeddingInputs.EMBEDDING_SCRIPT.toAbsolutePath();
		Path temp = Files.createTempFile(target.getParent(), "R__etf_embedding", ".tmp");
		Files.writeString(temp, header(texts.size()) + String.join(",\n       ", rows) + ";\n", StandardCharsets.UTF_8);
		Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	private static String header(int count) {
		return """
			-- 더미 ETF 임베딩 (ADR 0024, ADR 0031, Issue #177). dummy 프로필에서만 적용된다. R__etf.sql 다음에 적용된다
			-- 이 파일은 손으로 고치지 않는다. src/test/.../recommendation/DummyEmbeddingSqlGenerator가 GMS로 만든다
			-- 입력 텍스트는 임베딩 생성 배치와 같다(기초지수명 + 현금·파생을 뺀 상위 10개 구성종목명). 지어낸 이름만 GMS에 보냈다
			-- 구성종목·기초지수명을 바꾸면 DummyEmbeddingDataTest가 실패한다. 그때 생성기로 다시 만든다
			-- D00029·D00030은 관심 ETF 반영 대기·후보 제외를 확인하려고 일부러 임베딩을 넣지 않는다
			-- vector는 float32 배열(little-endian)의 hex, text_hash는 input_text의 SHA-256 hex다. %d개

			DELETE FROM etf_embedding WHERE ticker LIKE 'D%%';

			INSERT INTO etf_embedding (ticker, vector, input_text, text_hash, model, created_at)
			VALUES
			""".formatted(count).replace("VALUES\n", "VALUES ");
	}
}
