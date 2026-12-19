package com.ssafy.etf.updates;

import java.time.LocalDate;

/**
 * 금통위 통화정책방향 결정회의 하나({@code bok_rate_meeting}, ERD 9절). 칼럼 순서는 {@code BokRateMeetingMapper.xml}의 select와 같다.
 *
 * @param statementUrl 그 결정의 한국은행 보도자료 링크. 사람이 나중에 채운다
 */
public record BokRateMeeting(LocalDate meetingDate, String statementUrl) {
}
