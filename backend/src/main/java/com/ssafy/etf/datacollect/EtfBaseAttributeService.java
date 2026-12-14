package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * ETFro 종목 응답을 준비 테이블({@code etf_staging})의 기본 속성으로 반영한다 (MVP-L03·L06·D02·D06, Issue #207). 공개 테이블 {@code etf}에는
 * 쓰지 않는다(ADR 0030). ETFro 호출은 ETFro 수집이 종목마다 한 번 하고, 같은 종목 트랜잭션 안에서 이 기능을 부른다.
 */
@Service
public class EtfBaseAttributeService {

	private static final Logger log = LoggerFactory.getLogger(EtfBaseAttributeService.class);

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final EtfStagingBaseAttributeMapper mapper;
	private final Clock clock;

	public EtfBaseAttributeService(EtfStagingBaseAttributeMapper mapper, Clock clock) {
		this.mapper = mapper;
		this.clock = clock;
	}

	/**
	 * 응답에서 기본 속성·분류 원본을 읽고 분류 값과 분배 주기를 계산해 그 종목의 준비 테이블 행을 덮어쓴다. 분류는 KRX 상품명·기초지수명으로 판정한다.
	 *
	 * @param ticker 종목코드
	 * @param response ETFro 종목 응답({@code /etf/{코드}.json})
	 * @param targetDate 목표 거래일. 분배 주기 판단 기준일이다
	 * @throws StagingRowMissingException 준비 테이블에 종목이 없을 때. KRX 수집이 추가하지 않은 종목의 행을 지어내지 않는다
	 */
	@Transactional
	public void apply(String ticker, JsonNode response, LocalDate targetDate) {
		EtfStagingKrxNames names = mapper.findKrxNames(ticker);
		if (names == null) {
			throw new StagingRowMissingException(ticker);
		}
		EtfroProduct product = EtfroProductParser.parse(response);
		EtfClassification classification = EtfClassifier.classify(new EtfClassificationSource(names.name(),
			names.indexNameKrx(), product.assetPath(), product.marketPath(), product.themeCode(),
			product.yieldMultiple()));
		DistributionFrequency distributionFrequency = DistributionFrequency.decide(product.listedDate(),
			product.ttmPayCount(), targetDate);

		String indexNameKrx = names.indexNameKrx() == null ? null : names.indexNameKrx().strip();
		if (indexNameKrx != null && !indexNameKrx.isEmpty() && product.indexName() != null
			&& !Objects.equals(indexNameKrx, product.indexName())) {
			// 지수명 원문은 남기지 않는다(CONTRIBUTING '스크린샷과 데이터')
			log.warn("KRX 지수명과 ETFro 지수명이 다르다. 둘 다 저장한다: ticker={}", ticker);
		}
		int updated = mapper.updateBaseAttributes(ticker, product, classification,
			JSON.writeValueAsString(classification.themes()), distributionFrequency, LocalDateTime.now(clock));
		if (updated == 0) {
			throw new StagingRowMissingException(ticker);
		}
	}

	/**
	 * 준비 테이블에 저장된 ETFro 분류 원본과 현재 KRX 상품명·기초지수명으로 분류 값만 다시 계산한다. KRX 수집이 기존 종목의 이름을 바꾼 뒤 그 종목의 ETFro
	 * 수집이 실패해도, 공개되는 분류가 바뀐 이름을 따르게 하기 위해서다(classification.md '규칙이 바뀌면 원본으로 다시 계산한다'). 기본 속성·분배 주기는
	 * 이름과 관계없어 그대로 둔다.
	 *
	 * @param ticker 종목코드
	 * @throws StagingRowMissingException 준비 테이블에 종목이 없을 때
	 */
	@Transactional
	public void reclassify(String ticker) {
		EtfClassificationSource source = mapper.findClassificationSource(ticker);
		if (source == null) {
			throw new StagingRowMissingException(ticker);
		}
		EtfClassification classification = EtfClassifier.classify(source);
		int updated = mapper.updateClassification(ticker, classification,
			JSON.writeValueAsString(classification.themes()), LocalDateTime.now(clock));
		if (updated == 0) {
			throw new StagingRowMissingException(ticker);
		}
	}
}
