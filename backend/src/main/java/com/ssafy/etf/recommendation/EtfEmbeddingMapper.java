package com.ssafy.etf.recommendation;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

/** ETF 임베딩 입력 조회와 저장. SQL은 {@code mapper/EtfEmbeddingMapper.xml}에 있다. */
@Mapper
public interface EtfEmbeddingMapper {

	/** 상장 ETF의 기초지수명과 현금·파생을 뺀 구성종목명을 종목코드·순위 순으로 읽는다 (MVP-L09) */
	List<EtfEmbeddingSource> findSources();

	/** 저장된 임베딩의 해시와 모델 */
	List<EtfEmbeddingState> findStates();

	/** 종목의 임베딩을 새로 넣거나 덮어쓴다 */
	void upsert(EtfEmbeddingRow row);
}
