package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * ETF 자체 변화 소식 (UPD-07 보충 '받는 유형', data-pipeline.md 'ETF 소식 수집', Issue #350). 따로 작업을 두지 않고 공개 트랜잭션
 * ({@code DAILY_PUBLISH}) 안에서 부른다. 그래서 공개가 롤백되면 소식·{@code etf_info_change}·출처 상태가 남지 않는다.
 * <ol>
 *   <li>{@link #detect()}: 준비 테이블을 공개 테이블로 옮기기 전에 이전(공개)·이후(준비) 값을 비교해 읽는다.</li>
 *   <li>{@link #record(EtfChanges, LocalDate)}: 옮긴 뒤(보수 변경 기록 포함)에 이력과 소식을 쓰고 출처 상태 {@code ETF}를 갱신한다.</li>
 * </ol>
 * 공개본이 없던 DB의 첫 공개는 기준본이라 소식을 만들지 않는다(모든 ETF가 처음 나타나 신규 상장·분배금으로 잘못 잡힌다).
 * <p>
 * 소식은 부가 기능이라 핵심인 공개를 막지 않는다. 소식 하나(이력 포함)를 savepoint 안에서 쓰고, 실패하면 그것만 되돌려 오류 로그를 남기고 넘어간다. 공개
 * 트랜잭션 자체가 롤백되면 소식도 함께 롤백된다.
 */
@Service
public class EtfChangeUpdateService {

	private static final Logger log = LoggerFactory.getLogger(EtfChangeUpdateService.class);

	private final EtfChangeMapper mapper;
	private final TemplateUpdateWriter writer;
	private final UpdateSourceStateMapper stateMapper;
	private final Clock clock;

	public EtfChangeUpdateService(EtfChangeMapper mapper, TemplateUpdateWriter writer,
		UpdateSourceStateMapper stateMapper, Clock clock) {
		this.mapper = mapper;
		this.writer = writer;
		this.stateMapper = stateMapper;
		this.clock = clock;
	}

	/** 공개 직전의 변화. 첫 공개면 비어 있다 */
	@Transactional(propagation = Propagation.MANDATORY)
	public EtfChanges detect() {
		if (!mapper.hasPublishState()) {
			return EtfChanges.firstPublish();
		}
		return new EtfChanges(false, mapper.findInfoPairs(), mapper.findNewListings(), mapper.findNewDelistings(),
			mapper.findRelisted(), mapper.findNewDistributions());
	}

	/**
	 * 이력과 소식을 쓴다. 공개 테이블로 옮기고 보수 변경을 기록한 뒤에 부른다.
	 *
	 * @param baseDate 공개하는 목표 거래일
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(EtfChanges changes, LocalDate baseDate) {
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		if (!changes.baseline()) {
			mapper.findFeeChanges(baseDate).forEach(row -> isolated(UpdateType.FEE_CHANGE, row.ticker(),
				() -> writer.save(EtfChangeTemplate.feeChange(row, baseDate))));
			changes.infos().forEach(row -> {
				isolated(UpdateType.INDEX_CHANGE, row.ticker(), () -> recordIndex(row, baseDate, now));
				isolated(UpdateType.NAME_CHANGE, row.ticker(), () -> recordName(row, baseDate, now));
			});
			changes.distributions().forEach(row -> isolated(UpdateType.DISTRIBUTION, row.ticker(),
				() -> writer.save(EtfChangeTemplate.distribution(row, baseDate))));
			changes.listings().forEach(row -> isolated(UpdateType.LISTING, row.ticker(),
				() -> writer.save(EtfChangeTemplate.listing(row, baseDate))));
			changes.delistings().forEach(row -> isolated(UpdateType.DELISTING, row.ticker(),
				() -> writer.save(EtfChangeTemplate.delisting(row))));
			// 이미 보이는 상장폐지 소식을 숨기는 정정이라 건너뛰지 않는다. 실패하면 공개를 롤백해 다음 실행이 다시 감지하게 한다
			changes.relisted().forEach(writer::hideDelisting);
		}
		stateMapper.upsert(UpdateSource.ETF, now, baseDate);
	}

	/** 소식 하나를 savepoint 안에서 쓴다. 실패하면 그것만 되돌리고 넘어간다. 로그에는 값 없이 유형·종목·예외 종류만 남긴다 */
	private void isolated(UpdateType type, String ticker, Runnable work) {
		try {
			writer.inSavepoint(work);
		} catch (RuntimeException e) {
			log.error("ETF 자체 변화 소식을 만들지 못해 건너뛴다. 공개는 이어 간다: type={}, ticker={}, error={}", type, ticker,
				e.getClass().getSimpleName());
		}
	}

	private void recordIndex(EtfChangeRows.Info row, LocalDate baseDate, LocalDateTime now) {
		if (changed(row.beforeIndex(), row.afterIndex())) {
			mapper.insertInfoChange(row.ticker(), baseDate, EtfInfoField.INDEX_NAME, row.beforeIndex(),
				row.afterIndex(), now);
			writer.save(EtfChangeTemplate.indexChange(row.ticker(), row.afterName(), row.beforeIndex(),
				row.afterIndex(), baseDate));
		}
	}

	private void recordName(EtfChangeRows.Info row, LocalDate baseDate, LocalDateTime now) {
		if (changed(row.beforeName(), row.afterName())) {
			mapper.insertInfoChange(row.ticker(), baseDate, EtfInfoField.NAME, row.beforeName(), row.afterName(), now);
			writer.save(EtfChangeTemplate.nameChange(row.ticker(), row.beforeName(), row.afterName(), baseDate));
		}
	}

	/** 이전·이후 값이 모두 있고 공백(유니코드 공백 포함)을 모두 지워도 다르면 변경이다(UPD-07 보충 '받는 유형') */
	static boolean changed(String before, String after) {
		if (before == null || after == null) {
			return false;
		}
		return !Objects.equals(withoutSpaces(before), withoutSpaces(after));
	}

	private static String withoutSpaces(String value) {
		// NBSP·전각 공백 같은 유니코드 공백도 공백으로 본다
		return value.replaceAll("[\\s\\p{Z}]+", "");
	}

	/**
	 * 공개 직전에 읽은 변화.
	 *
	 * @param baseline 공개본이 없던 첫 공개라 소식을 만들지 않는다
	 */
	public record EtfChanges(boolean baseline, List<EtfChangeRows.Info> infos, List<EtfChangeRows.Listing> listings,
		List<EtfChangeRows.Delisting> delistings, List<String> relisted,
		List<EtfChangeRows.Distribution> distributions) {

		static EtfChanges firstPublish() {
			return new EtfChanges(true, List.of(), List.of(), List.of(), List.of(), List.of());
		}
	}
}
