package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 소식 원본과 원문 발췌. SQL은 {@code UpdateItemMapper.xml}에 있다.
 */
@Mapper
public interface UpdateItemMapper {

	boolean exists(
		@Param("source")
		UpdateSource source,
		@Param("sourceKey")
		String sourceKey);

	/** 같은 (출처, 출처 키)가 있으면 {@code DuplicateKeyException}이다 */
	void insert(
		@Param("item")
		NewUpdateItem item,
		@Param("now")
		LocalDateTime now);

	Long findId(
		@Param("source")
		UpdateSource source,
		@Param("sourceKey")
		String sourceKey);

	void insertSourceText(
		@Param("itemId")
		long itemId,
		@Param("text")
		String text,
		@Param("textHash")
		String textHash,
		@Param("now")
		LocalDateTime now);

	/** 정정 잇기 후보: 그 기업의 그 발표일 DART 소식 */
	List<UpdateItemRef> findDartItemsOn(
		@Param("companyId")
		long companyId,
		@Param("publishedDate")
		LocalDate publishedDate);
}
