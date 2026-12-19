package com.ssafy.etf.updates;

/**
 * 정정 잇기 후보로 읽는 소식. 칼럼 순서는 {@code UpdateItemMapper.xml}의 select와 같다.
 */
public record UpdateItemRef(long id, String title, boolean isCorrection) {
}
