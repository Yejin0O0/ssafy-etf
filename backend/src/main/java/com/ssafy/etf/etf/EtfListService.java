package com.ssafy.etf.etf;

import java.time.LocalDate;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.pagination.PageInfo;

/**
 * 일반 목록 조회 (MVP-L01·L02). page/size 페이지네이션과 기준일 확인은 ADR 0013을 따른다.
 */
@Service
public class EtfListService {

	private final EtfListMapper etfListMapper;

	public EtfListService(EtfListMapper etfListMapper) {
		this.etfListMapper = etfListMapper;
	}

	/**
	 * 한 페이지를 조회한다. 읽기 전용 트랜잭션 하나로 기준일·개수·행을 같은 스냅샷에서 읽는다.
	 *
	 * @param baseDate 첫 페이지에서 받은 기준일. 주면 서버 기준일과 같아야 하고, 다르면 기준일 바뀜(409)이다
	 */
	@Transactional(readOnly = true)
	public EtfListResponse list(EtfListSort sort, int page, int size, LocalDate baseDate) {
		LocalDate publishedBaseDate = etfListMapper.findPublishedBaseDate();
		if (baseDate != null && !Objects.equals(baseDate, publishedBaseDate)) {
			String server = publishedBaseDate == null ? "아직 공개 전" : publishedBaseDate.toString();
			throw new BusinessException(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED,
				"요청 기준일 " + baseDate + "이 서버 기준일(" + server + ")과 다릅니다.");
		}
		long offset = (long)page * size;
		long totalCount = etfListMapper.countListed();
		var items = etfListMapper.findPage(sort, offset, size).stream().map(EtfListItem::from).toList();
		return new EtfListResponse(items, publishedBaseDate,
			new PageInfo(page, size, offset + size < totalCount, totalCount));
	}
}
