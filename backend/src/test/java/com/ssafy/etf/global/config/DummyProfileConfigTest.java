package com.ssafy.etf.global.config;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.yaml.snakeyaml.Yaml;

/**
 * 더미 DB와 dummy 프로필 설정 (Issue #27). 더미 데이터는 운영 DB·운영 jar·운영 코드와 떨어져 있어야 한다.
 * <p>
 * 설정 파일을 직접 읽어 확인하므로 개발자의 {@code backend/.env}나 환경변수에 영향받지 않는다.
 * 실제 DB에 적용되는지는 {@link DummyProfileMigrationTest}, {@link LocalProfileMigrationTest}가 본다.
 */
class DummyProfileConfigTest {

	private static final Path COMPOSE_FILE = Path.of("compose.yaml");
	private static final Path MAIN_SOURCE = Path.of("src", "main", "java");
	private static final String DUMMY_DATA_LOCATION = "filesystem:dummy-data";

	@Test
	@DisplayName("더미 DB는 compose dummy 프로필로만 뜨고, 운영 DB와 다른 데이터베이스·포트·볼륨을 쓴다")
	void composeStartsDummyDbOnlyWithDummyProfile() throws IOException {
		Map<String, Object> services = section(readCompose(), "services");
		Map<String, Object> etfDb = section(services, "mysql");
		Map<String, Object> dummyDb = section(services, "mysql-dummy");

		assertThat(etfDb).doesNotContainKey("profiles");
		assertThat(dummyDb.get("profiles")).isEqualTo(List.of("dummy"));
		assertThat(section(dummyDb, "environment")).containsEntry("MYSQL_DATABASE", "etf_dummy");
		assertThat(dummyDb.get("ports")).isEqualTo(List.of("127.0.0.1:3307:3306"));
	}

	@Test
	@DisplayName("더미 DB 볼륨은 운영 DB 볼륨과 따로 있어 지워도 etf DB에 영향이 없다")
	void dummyDbUsesSeparateVolume() throws IOException {
		Map<String, Object> compose = readCompose();
		Map<String, Object> services = section(compose, "services");

		assertThat(section(services, "mysql").get("volumes")).isEqualTo(List.of("mysql-data:/var/lib/mysql"));
		assertThat(section(services, "mysql-dummy").get("volumes"))
			.isEqualTo(List.of("mysql-dummy-data:/var/lib/mysql"));
		assertThat(section(compose, "volumes")).containsKeys("mysql-data", "mysql-dummy-data");
	}

	@Test
	@DisplayName("dummy 프로필은 DUMMY_DB_URL이 없으면 Docker 더미 DB(3307의 etf_dummy)에 붙는다")
	void dummyProfileDefaultsToDockerDummyDb() throws IOException {
		Binder binder = binder(Map.of(), "application.yml", "application-dummy.yml");

		assertThat(binder.bind("spring.datasource.url", String.class).get())
			.startsWith("jdbc:mysql://localhost:3307/etf_dummy?");
	}

	@Test
	@DisplayName("dummy 프로필은 DUMMY_DB_URL을 주면 그 주소의 더미 DB에 붙는다")
	void dummyProfileUsesDummyDbUrl() throws IOException {
		String url = "jdbc:mysql://localhost:3306/etf_dummy?serverTimezone=Asia/Seoul";
		Binder binder = binder(Map.of("DUMMY_DB_URL", url), "application.yml", "application-dummy.yml");

		assertThat(binder.bind("spring.datasource.url", String.class).get()).isEqualTo(url);
	}

	@Test
	@DisplayName("dummy 프로필은 .env에 DART 키·SEC 연락처가 있어도 비워 ETF 소식 수집이 외부를 부르지 않게 한다")
	void dummyProfileBlanksUpdateSources() throws IOException {
		Binder binder = binder(Map.of("DART_API_KEY", "fake-key", "SEC_USER_AGENT", "Fake contact"), "application.yml",
			"application-dummy.yml");

		assertThat(binder.bind("etf.updates.dart.api-key", String.class).orElse("")).isEmpty();
		assertThat(binder.bind("etf.updates.sec.user-agent", String.class).orElse("")).isEmpty();
		assertThat(binder(Map.of("DART_API_KEY", "fake-key"), "application.yml")
			.bind("etf.updates.dart.api-key", String.class).get()).isEqualTo("fake-key");
	}

	@Test
	@DisplayName("dummy 프로필은 운영과 같은 마이그레이션에 더미 데이터 위치를 더한다")
	void dummyProfileAddsDummyDataToMigrations() throws IOException {
		Binder binder = binder(Map.of(), "application.yml", "application-dummy.yml");

		assertThat(binder.bind("spring.flyway.locations", Bindable.listOf(String.class)).get())
			.containsExactly("classpath:db/migration", DUMMY_DATA_LOCATION);
	}

	@Test
	@DisplayName("dummy 프로필만 Flyway 거래일 placeholder를 켠다 (Issue #241)")
	void onlyDummyProfileEnablesTradingDayPlaceholders() throws IOException {
		String property = "etf.flyway.trading-day-placeholders";

		assertThat(binder(Map.of(), "application.yml", "application-dummy.yml").bind(property, Boolean.class).get())
			.isTrue();
		for (String profile : List.of("application-local.yml", "application-prod.yml")) {
			assertThat(binder(Map.of(), "application.yml", profile).bind(property, Boolean.class).isBound())
				.as(profile).isFalse();
		}
	}

	@Test
	@DisplayName("dummy 프로필은 배치 자동 실행을 끈다")
	void dummyProfileDisablesBatch() throws IOException {
		Binder binder = binder(Map.of(), "application.yml", "application-dummy.yml");

		assertThat(binder.bind("etf.batch.enabled", Boolean.class).get()).isFalse();
	}

	@Test
	@DisplayName("local 프로필은 3306의 etf DB에 붙고 더미 데이터 위치를 쓰지 않는다")
	void localProfileUsesEtfWithoutDummyData() throws IOException {
		Binder binder = binder(Map.of(), "application.yml", "application-local.yml");

		assertThat(binder.bind("spring.datasource.url", String.class).get())
			.startsWith("jdbc:mysql://localhost:3306/etf?");
		assertThat(binder.bind("spring.flyway.locations", Bindable.listOf(String.class)).get())
			.doesNotContain(DUMMY_DATA_LOCATION);
	}

	@Test
	@DisplayName("local 프로필은 배치 자동 실행을 기본으로 끄고 ETF_BATCH_ENABLED로 켠다(Issue #268)")
	void localProfileDisablesBatchByDefault() throws IOException {
		assertThat(binder(Map.of(), "application.yml", "application-local.yml").bind("etf.batch.enabled",
			Boolean.class).get()).isFalse();
		assertThat(binder(Map.of("ETF_BATCH_ENABLED", "true"), "application.yml", "application-local.yml")
			.bind("etf.batch.enabled", Boolean.class).get()).isTrue();
	}

	@Test
	@DisplayName("prod 프로필은 배치 자동 실행 설정을 두지 않아 켜진다")
	void prodProfileLeavesBatchEnabled() throws IOException {
		assertThat(binder(Map.of(), "application.yml", "application-prod.yml").bind("etf.batch.enabled",
			Boolean.class).isBound()).isFalse();
	}

	@Test
	@DisplayName("더미 데이터 파일은 클래스패스(빌드한 jar)에 들어가지 않는다")
	void dummyDataIsNotOnClasspath() throws IOException {
		var resolver = new PathMatchingResourcePatternResolver();

		assertThat(Files.isDirectory(Path.of("dummy-data"))).isTrue();
		assertThat(resolver.getClassLoader().getResource("dummy-data")).isNull();
		assertThat(resolver.getResources("classpath*:db/**/R__*.sql")).isEmpty();
	}

	@Test
	@DisplayName("운영 코드는 더미를 알지 않는다")
	void mainSourceDoesNotMentionDummy() throws IOException {
		List<Path> mentioning = new ArrayList<>();
		try (Stream<Path> files = Files.walk(MAIN_SOURCE)) {
			for (Path file : files.filter(Files::isRegularFile).toList()) {
				if (Files.readString(file, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT).contains("dummy")) {
					mentioning.add(file);
				}
			}
		}

		assertThat(mentioning).isEmpty();
	}

	private static Map<String, Object> readCompose() throws IOException {
		try (InputStream in = Files.newInputStream(COMPOSE_FILE)) {
			return new Yaml().load(in);
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> section(Map<String, Object> parent, String key) {
		assertThat(parent).containsKey(key);
		return (Map<String, Object>)parent.get(key);
	}

	/**
	 * 뒤에 적은 설정 파일이 앞의 값을 덮는다(프로필 파일이 application.yml을 덮는 것과 같다). 환경변수는 env로만 준다.
	 */
	private static Binder binder(Map<String, Object> env, String... files) throws IOException {
		MutablePropertySources sources = new MutablePropertySources();
		sources.addFirst(new MapPropertySource("env", env));
		YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
		for (String file : files) {
			for (PropertySource<?> source : loader.load(file, new ClassPathResource(file))) {
				sources.addAfter("env", source);
			}
		}
		return new Binder(ConfigurationPropertySources.from(sources), new PropertySourcesPlaceholdersResolver(sources));
	}
}
