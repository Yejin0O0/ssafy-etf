package com.ssafy.etf.global.pagination;

/**
 * 페이지네이션 메타 (API 규약 3절).
 */
public record PageInfo(int number, int size, boolean hasNext, long totalCount) {
}
