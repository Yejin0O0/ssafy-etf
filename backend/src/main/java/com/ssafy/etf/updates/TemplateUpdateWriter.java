package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

/**
 * 템플릿 소식(ETF 자체 변화·기준금리)과 그 해설을 한 트랜잭션에 쓴다(ERD 9절). 해설 없이 소식만 남지 않게 한다. ETF 자체 변화는 공개 트랜잭션에
 * 함께 들어가 공개가 롤백되면 남지 않는다.
 */
@Service
public class TemplateUpdateWriter {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final UpdateItemMapper itemMapper;
	private final TemplateUpdateMapper templateMapper;
	private final Clock clock;

	public TemplateUpdateWriter(UpdateItemMapper itemMapper, TemplateUpdateMapper templateMapper, Clock clock) {
		this.itemMapper = itemMapper;
		this.templateMapper = templateMapper;
		this.clock = clock;
	}

	/**
	 * @return 새로 넣었으면 참. 같은 (출처, 출처 키)가 이미 있으면 아무것도 바꾸지 않고 거짓
	 */
	@Transactional
	public boolean save(TemplateUpdate update) {
		NewUpdateItem item = update.item();
		if (itemMapper.exists(item.source(), item.sourceKey())) {
			return false;
		}
		LocalDateTime now = now();
		itemMapper.insert(item, now);
		long id = itemMapper.findId(item.source(), item.sourceKey());
		templateMapper.insertExplanation(id, JSON.writeValueAsString(update.explanation()), now);
		return true;
	}

	/** 그 ETF의 상장폐지 소식을 숨긴다(상장폐지를 되돌린 ETF). 숨긴 수 */
	@Transactional
	public int hideDelisting(String ticker) {
		return templateMapper.hideDelistingUpdates(ticker, now());
	}

	private LocalDateTime now() {
		return LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
	}
}
