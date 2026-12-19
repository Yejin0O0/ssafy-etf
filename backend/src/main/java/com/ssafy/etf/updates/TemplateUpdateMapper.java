package com.ssafy.etf.updates;

import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 템플릿 소식의 해설 저장과 숨김(ETF 자체 변화·기준금리, Issue #350). SQL은 {@code TemplateUpdateMapper.xml}에 있다.
 */
@Mapper
public interface TemplateUpdateMapper {

	void insertExplanation(
		@Param("itemId")
		long itemId,
		@Param("content")
		String content,
		@Param("now")
		LocalDateTime now);

	/** 그 ETF의 숨기지 않은 상장폐지 소식을 {@code HIDDEN}으로 바꾼다. 바꾼 행 수 */
	int hideDelistingUpdates(
		@Param("ticker")
		String ticker,
		@Param("now")
		LocalDateTime now);
}
