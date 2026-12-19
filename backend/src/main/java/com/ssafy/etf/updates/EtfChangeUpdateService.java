package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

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
 */
@Service
public class EtfChangeUpdateService {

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
			mapper.findFeeChanges(baseDate).forEach(row -> writer.save(EtfChangeTemplate.feeChange(row, baseDate)));
			changes.infos().forEach(row -> recordInfo(row, baseDate, now));
			changes.distributions().forEach(row -> writer.save(EtfChangeTemplate.distribution(row, baseDate)));
			changes.listings().forEach(row -> writer.save(EtfChangeTemplate.listing(row, baseDate)));
			changes.delistings().forEach(row -> writer.save(EtfChangeTemplate.delisting(row)));
			changes.relisted().forEach(writer::hideDelisting);
		}
		stateMapper.upsert(UpdateSource.ETF, now, baseDate);
	}

	private void recordInfo(EtfChangeRows.Info row, LocalDate baseDate, LocalDateTime now) {
		if (changed(row.beforeIndex(), row.afterIndex())) {
			mapper.insertInfoChange(row.ticker(), baseDate, EtfInfoField.INDEX_NAME, row.beforeIndex(),
				row.afterIndex(), now);
			writer.save(EtfChangeTemplate.indexChange(row.ticker(), row.afterName(), row.beforeIndex(),
				row.afterIndex(), baseDate));
		}
		if (changed(row.beforeName(), row.afterName())) {
			mapper.insertInfoChange(row.ticker(), baseDate, EtfInfoField.NAME, row.beforeName(), row.afterName(), now);
			writer.save(EtfChangeTemplate.nameChange(row.ticker(), row.beforeName(), row.afterName(), baseDate));
		}
	}

	/** 이전·이후 값이 모두 있고 공백을 모두 지워도 다르면 변경이다(UPD-07 보충 '받는 유형') */
	static boolean changed(String before, String after) {
		if (before == null || after == null) {
			return false;
		}
		return !Objects.equals(withoutSpaces(before), withoutSpaces(after));
	}

	private static String withoutSpaces(String value) {
		return value.replaceAll("\\s+", "");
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
