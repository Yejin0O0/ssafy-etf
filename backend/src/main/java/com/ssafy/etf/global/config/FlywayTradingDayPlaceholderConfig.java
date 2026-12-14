package com.ssafy.etf.global.config;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.datacollect.TradingCalendar;

/**
 * {@code etf.flyway.trading-day-placeholders: true}이면 서버를 켤 때 {@link TradingDayPlaceholders}를 Flyway placeholder로 넘긴다
 * (Issue #241). 마이그레이션 SQL이 날짜를 고정하지 않고 그때의 기대 기준일에서 계산하게 한다.
 * <p>
 * repeatable 마이그레이션의 체크섬은 placeholder를 바꾼 뒤의 내용으로 계산한다. 그래서 기대 기준일이 바뀐 뒤 켜면 이 placeholder를 쓰는 repeatable
 * 마이그레이션을 다시 적용하고, 같은 기대 기준일에 다시 켜면 적용하지 않는다.
 */
@ConditionalOnProperty(name = "etf.flyway.trading-day-placeholders", havingValue = "true")
@Configuration(proxyBeanMethods = false)
class FlywayTradingDayPlaceholderConfig {

	private static final Logger log = LoggerFactory.getLogger(FlywayTradingDayPlaceholderConfig.class);

	@Bean
	FlywayConfigurationCustomizer tradingDayPlaceholders(Clock clock) {
		return configuration -> {
			TradingDayPlaceholders tradingDays = TradingDayPlaceholders
				.at(new TradingCalendar(holidays(configuration.getDataSource())), clock.instant());
			Map<String, String> placeholders = new HashMap<>(configuration.getPlaceholders());
			placeholders.putAll(tradingDays.placeholders());
			configuration.placeholders(placeholders);
			log.info("Flyway 거래일 placeholder를 넣었다. expectedBaseDate={}", tradingDays.expectedBaseDate());
		};
	}

	/**
	 * 마이그레이션 전에 들어 있는 휴장일. DB를 처음 만들 때는 표가 아직 없어 주말만 뺀다. 그때 고른 날은 휴장일을 넣은 달력의 기대 기준일과 같거나 더 최근이다
	 * <p>
	 * SQL을 Mapper XML에 두지 않은 예외다. MyBatis Mapper는 Flyway 마이그레이션이 끝난 뒤에 만들어지므로, 마이그레이션 전에 도는 이 설정에서는 쓸 수 없다
	 */
	private static List<LocalDate> holidays(DataSource dataSource) {
		try {
			return new JdbcTemplate(dataSource).queryForList("SELECT holiday_date FROM market_holiday",
				LocalDate.class);
		} catch (BadSqlGrammarException e) {
			return List.of();
		}
	}
}
