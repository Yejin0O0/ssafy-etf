package com.ssafy.etf.global.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;

import javax.sql.DataSource;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import com.ssafy.etf.datacollect.TradingCalendar;

/** Flyway 없이 더미 SQL을 실행하는 테스트와 생성기가 거래일 치환을 공유한다. */
public final class DummyEtfScript {

	static final Path PATH = Path.of("dummy-data", "R__etf.sql");

	private DummyEtfScript() {
		// 인스턴스를 만들지 않는다
	}

	public static void apply(DataSource dataSource, TradingCalendar calendar, Instant now) {
		apply(dataSource, calendar, now, PATH);
	}

	/** dummy-data의 다른 스크립트(R__updates.sql 등)를 같은 거래일 치환으로 실행한다 */
	public static void apply(DataSource dataSource, TradingCalendar calendar, Instant now, Path script) {
		String sql;
		try {
			sql = Files.readString(script, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		for (Map.Entry<String, String> placeholder : TradingDayPlaceholders.at(calendar, now).placeholders()
			.entrySet()) {
			sql = sql.replace("${" + placeholder.getKey() + "}", placeholder.getValue());
		}
		ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
			new ByteArrayResource(sql.getBytes(StandardCharsets.UTF_8)));
		populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
		DatabasePopulatorUtils.execute(populator, dataSource);
	}
}
