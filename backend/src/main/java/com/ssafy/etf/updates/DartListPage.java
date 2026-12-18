package com.ssafy.etf.updates;

import java.util.List;

/**
 * 공시검색 한 페이지. 결과가 없으면({@code 013}) 빈 목록과 전체 페이지 0이다.
 */
public record DartListPage(List<DartDisclosure> disclosures, int totalPage) {
}
