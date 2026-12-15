package com.ssafy.etf.recommendation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * ETF 임베딩 입력 조회와 저장, 임베딩 작업({@code EMBEDDING})의 실패 종목 기록. SQL은 {@code mapper/EtfEmbeddingMapper.xml}에 있다.
 */
@Mapper
public interface EtfEmbeddingMapper {

	/**
	 * 임베딩 대상 ETF의 기초지수명과 상위 10종목 스냅샷의 구성종목명을 종목코드·순위 순으로 읽는다 (MVP-L09). 상장 ETF는 전부, 상장폐지 ETF는 임베딩이 없고
	 * 지금 폐지 기간의 '생성 불가' 기록이 없는 종목만 나온다
	 */
	List<EtfEmbeddingSource> findSources();

	/** 저장된 임베딩의 해시와 모델 */
	List<EtfEmbeddingState> findStates();

	/** 이 모델로 만든 임베딩 벡터. 상장폐지 ETF의 마지막 임베딩도 읽는다 (MVP-L04, ADR 0024) */
	List<EtfEmbeddingVectorRow> findVectors(String model);

	/** 종목의 임베딩을 새로 넣거나 덮어쓴다 */
	void upsert(EtfEmbeddingRow row);

	/** 이전 임베딩이 있는 상장폐지 ETF의 재시도 가능한 실패 행(①·②)을 지운다. 다시 시도할 일이 없다 */
	void deleteRetryableFailedItemsOfDelistedWithEmbedding();

	/** 종목의 {@code EMBEDDING} 실패 행을 기준일과 관계없이 모두 지운다. 임베딩을 만들었을 때 쓴다 */
	void deleteFailedItems(
		@Param("ticker")
		String ticker);

	/** 종목의 재시도 가능한 {@code EMBEDDING} 실패 행(①·②)을 기준일과 관계없이 지운다 */
	void deleteRetryableFailedItems(
		@Param("ticker")
		String ticker);

	/** 종목의 재시도 가능한 {@code EMBEDDING} 실패 행(①·②) 중 다른 기준일 행만 지운다. 같은 기준일 행은 처음 실패한 시각을 지키려고 남긴다 */
	void deleteRetryableFailedItemsOnOtherDates(
		@Param("baseDate")
		LocalDate baseDate,
		@Param("ticker")
		String ticker);

	/** {@code EMBEDDING} 실패 행을 남긴다. 같은 기준일에 이미 있으면 유형·사유만 바꾼다 */
	void upsertFailedItem(
		@Param("baseDate")
		LocalDate baseDate,
		@Param("ticker")
		String ticker,
		@Param("errorType")
		BatchErrorType errorType,
		@Param("errorMessage")
		String errorMessage,
		@Param("now")
		LocalDateTime now);

	/** 재시도 가능한 실패(①·②)를 남긴다. 종목마다 최신 기준일 하나만 둔다 */
	default void replaceRetryableFailedItem(LocalDate baseDate, String ticker, BatchErrorType errorType,
		String errorMessage, LocalDateTime now) {
		deleteRetryableFailedItemsOnOtherDates(baseDate, ticker);
		upsertFailedItem(baseDate, ticker, errorType, errorMessage, now);
	}

	/** '생성 불가'를 ④로 남기고, 다시 시도할 일이 없어진 ①·② 행을 지운다 */
	default void recordGenerationImpossible(LocalDate baseDate, String ticker, String errorMessage,
		LocalDateTime now) {
		deleteRetryableFailedItemsOnOtherDates(baseDate, ticker);
		upsertFailedItem(baseDate, ticker, BatchErrorType.VALIDATION, errorMessage, now);
	}
}
