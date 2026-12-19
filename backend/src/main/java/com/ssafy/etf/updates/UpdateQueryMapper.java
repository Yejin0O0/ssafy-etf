package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * ETF 소식 조회(UPD-01~05)의 읽기 쿼리. 화면에 보일 수 있는 소식은 {@code EXPLAINED}·{@code FALLBACK}뿐이다. 단순 조회라 관심 ETF·ETF
 * 데이터 테이블을 직접 읽는다(BE 컨벤션 5절). SQL은 {@code UpdateQueryMapper.xml}에 있다.
 */
@Mapper
public interface UpdateQueryMapper {

	/** 발표일이 그 기간(한국 날짜, 양 끝 포함) 안인 화면에 보일 수 있는 소식 */
	List<UpdateViewRow> findVisibleBetween(
		@Param("from")
		LocalDate from,
		@Param("to")
		LocalDate to);

	/** 화면에 보일 수 있는 소식 하나. 없거나 보일 수 없는 상태면 {@code null} */
	UpdateViewRow findVisible(
		@Param("id")
		long id);

	/** 그 원 공시를 정정한 화면에 보일 수 있는 정정본 중 가장 늦은 것(발표일 → ID). 없으면 {@code null} */
	Long findLatestCorrectionId(
		@Param("id")
		long id);

	/** 그 CIK들의 미국 기업 연결 행. 같은 CIK의 다른 티커를 함께 찾는다 */
	List<UpdateCompany> findCompaniesByCiks(
		@Param("ciks")
		Collection<String> ciks);

	/** 그 키들의 기업 연결 행 */
	List<UpdateCompany> findCompaniesByKeys(
		@Param("krKeys")
		Collection<String> krKeys,
		@Param("usKeys")
		Collection<String> usKeys);

	/**
	 * 상장 중인 ETF의 현금·파생이 아니고 ETF가 아닌 구성종목 중, 그 ETF들의 행이거나 그 기업들로 이어질 수 있는 행. 기업으로 잇는 정확한 판정은
	 * {@link UpdateTargetJudge}가 한다.
	 *
	 * @param etfTickers 모든 행을 읽을 ETF(상장 중인 관심 ETF)
	 * @param krPrefixes 국내 본주 종목코드의 앞 5자리(우선주를 함께 찾는다)
	 * @param usCodes 미국 정규화 티커('.'을 '-'로 바꾼 값)
	 */
	List<UpdateHoldingWeightRow> findListedHoldings(
		@Param("etfTickers")
		Collection<String> etfTickers,
		@Param("krPrefixes")
		Collection<String> krPrefixes,
		@Param("usCodes")
		Collection<String> usCodes);

	/** 회원의 관심 ETF. 관심 ETF로 담은 순(최근 순)이다 */
	List<UpdateInterestEtfRow> findInterestEtfs(
		@Param("memberId")
		long memberId);

	/**
	 * 출처별 마지막 성공 수집 시각(UTC) 중 가장 오래된 것. 한 번도 성공하지 않은 출처가 있으면 {@code null}
	 *
	 * @param sourceCount 출처 수({@link UpdateSource})
	 */
	LocalDateTime findOldestLastSuccessAt(
		@Param("sourceCount")
		int sourceCount);
}
