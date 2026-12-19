package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;

/**
 * 소식 원본·원문 발췌를 메모리에 둔 가짜 Mapper. SQL은 {@code UpdateItemMapperTest}(DbTest)가 본다.
 */
class FakeUpdateItemMapper implements UpdateItemMapper {

	record Row(long id, NewUpdateItem item) {
	}

	final List<Row> rows = new ArrayList<>();
	final Map<Long, String> texts = new HashMap<>();
	/** 이 소식 키를 저장하려 하면 DB 오류처럼 예외를 던진다 */
	String failOnInsert;

	@Override
	public boolean exists(UpdateSource source, String sourceKey) {
		return find(source, sourceKey) != null;
	}

	@Override
	public void insert(NewUpdateItem item, LocalDateTime now) {
		if (item.sourceKey().equals(failOnInsert)) {
			throw new IllegalStateException("가짜 DB 오류");
		}
		if (exists(item.source(), item.sourceKey())) {
			throw new DuplicateKeyException("가짜 중복 키");
		}
		rows.add(new Row(rows.size() + 1L, item));
	}

	@Override
	public Long findId(UpdateSource source, String sourceKey) {
		Row row = find(source, sourceKey);
		return row == null ? null : row.id();
	}

	@Override
	public void insertSourceText(long itemId, String text, String textHash, LocalDateTime now) {
		texts.put(itemId, text);
	}

	@Override
	public List<UpdateItemRef> findDartItemsOn(long companyId, LocalDate publishedDate) {
		return rows.stream()
			.filter(row -> row.item().source() == UpdateSource.DART && row.item().companyId() == companyId
				&& row.item().publishedDate().equals(publishedDate))
			.map(row -> new UpdateItemRef(row.id(), row.item().title(), row.item().isCorrection())).toList();
	}

	Row find(UpdateSource source, String sourceKey) {
		return rows.stream().filter(row -> row.item().source() == source && row.item().sourceKey().equals(sourceKey))
			.findFirst().orElse(null);
	}
}
