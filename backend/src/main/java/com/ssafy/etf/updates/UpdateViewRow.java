package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 화면에 보일 수 있는 소식 한 행({@code EXPLAINED}·{@code FALLBACK}). 기업·ETF·해설을 함께 읽는다. 칼럼 순서는
 * {@code UpdateQueryMapper.xml}의 {@code viewColumns}와 같다.
 *
 * @param title 저장된 제목. 기업 공시는 원래 값이라 화면용 제목은 {@link UpdateTitle}이 만든다
 * @param publishedAt SEC 접수 시각(UTC). 다른 출처는 {@code null}
 * @param companyCik 연결 행의 지금 CIK. 국내 기업은 {@code null}
 * @param etfListed ETF 소식의 ETF가 상장 중인지. ETF 소식이 아니면 {@code null}
 * @param explanationContent 해설 JSON. 없으면(해설 실패, 보관 정리) {@code null}
 * @param generator 해설을 만든 방식({@code LLM}·{@code TEMPLATE}). 해설이 없으면 {@code null}
 * @param superseded 화면에 보일 수 있는 정정본이 이 소식을 정정했는지. 목록에는 최신 정정본만 보인다
 */
public record UpdateViewRow(long id, UpdateSource source, UpdateType updateType, String title,
	LocalDate publishedDate, LocalDateTime publishedAt, String sourceUrl, UpdateTargetKind targetKind,
	Long companyId, String companyName, CompanyMarket companyMarket, String companyKey, String companyCik,
	String etfTicker, String etfName, Boolean etfListed, Long correctsItemId, boolean isCorrection,
	UpdateStatus status, String explanationContent, String generator, boolean superseded) {
}
