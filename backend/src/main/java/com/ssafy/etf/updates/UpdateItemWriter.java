package com.ssafy.etf.updates;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 소식 원본과 원문 발췌를 한 트랜잭션에 쓴다. 발췌 없이 소식만 남지 않게 한다(다시 받을 때 이미 있는 소식은 건너뛰기 때문이다).
 */
@Service
public class UpdateItemWriter {

	private final UpdateItemMapper itemMapper;
	private final Clock clock;

	public UpdateItemWriter(UpdateItemMapper itemMapper, Clock clock) {
		this.itemMapper = itemMapper;
		this.clock = clock;
	}

	/**
	 * @param excerpt 원문 발췌. 원문이 없거나 해설하지 않는 소식이면 {@code null}
	 * @return 새로 넣었으면 참. 이미 있으면 아무것도 바꾸지 않고 거짓
	 */
	@Transactional
	public boolean save(NewUpdateItem item, String excerpt) {
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		if (itemMapper.exists(item.source(), item.sourceKey())) {
			return false;
		}
		try {
			itemMapper.insert(item, now);
		} catch (DuplicateKeyException e) {
			// 확인과 넣기 사이에 다른 실행이 넣었다. 소식 작업끼리는 한 잠금이라 드물다
			return false;
		}
		if (excerpt != null && !excerpt.isEmpty()) {
			long id = itemMapper.findId(item.source(), item.sourceKey());
			itemMapper.insertSourceText(id, excerpt, sha256(excerpt), now);
		}
		return true;
	}

	static String sha256(String text) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
				.digest(text.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256을 쓸 수 없다", e);
		}
	}
}
