package com.ssafy.etf.etf;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;
import com.ssafy.etf.global.text.UnicodeWhiteSpace;

/**
 * 정규화한 검색어 (MVP-S01 보충). 검색어를 받는 모든 API(일반 목록, AI 추천 카드의 검색어 반영)가 이 처리를 쓴다.
 * 종목명·종목코드에도 같은 정규화를 적용해 비교한다. 특수문자는 지우지 않고 글자 그대로 비교한다.
 *
 * @param value NFKC·소문자·{@code White_Space} 제거를 거친 값. 비어 있지 않다
 */
public record SearchKeyword(String value) {

	/** 앞뒤 공백을 뺀 뒤 코드 포인트로 센 최대 길이 */
	public static final int MAX_LENGTH = 50;
	/** 검색어 요청 파라미터 이름 */
	public static final String PARAM = "q";

	/**
	 * 요청 값을 검색어로 바꾼다.
	 *
	 * @return 정규화한 값이 비면(공백만 있거나 값이 없으면) 검색어 없음
	 * @throws BusinessException 앞뒤 공백을 뺀 길이가 50자를 넘으면 {@code INVALID_INPUT}({@code q}, {@code TOO_LONG})
	 */
	public static Optional<SearchKeyword> from(String raw) {
		if (raw == null) {
			return Optional.empty();
		}
		String stripped = UnicodeWhiteSpace.strip(raw);
		if (stripped.codePointCount(0, stripped.length()) > MAX_LENGTH) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "검색어가 너무 깁니다.",
				Map.of(BusinessException.ERRORS,
					List.of(new FieldErrorResponse(PARAM, "TOO_LONG", "검색어는 50자 이하여야 합니다."))));
		}
		String normalized = normalize(stripped);
		return normalized.isEmpty() ? Optional.empty() : Optional.of(new SearchKeyword(normalized));
	}

	/** NFKC로 정규화하고 소문자로 바꾼 뒤 모든 {@code White_Space} 문자를 지운다. */
	static String normalize(String text) {
		return UnicodeWhiteSpace.removeAll(Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT));
	}

	/**
	 * 종목명·종목코드가 이 검색어와 맞는 방식.
	 *
	 * @return 맞지 않으면 빈 값
	 */
	public Optional<SearchMatchType> match(String name, String ticker) {
		String normalizedName = normalize(name);
		String normalizedTicker = normalize(ticker);
		if (normalizedName.equals(value) || normalizedTicker.equals(value)) {
			return Optional.of(SearchMatchType.EXACT);
		}
		if (normalizedName.startsWith(value)) {
			return Optional.of(SearchMatchType.PREFIX);
		}
		if (normalizedName.contains(value) || normalizedTicker.contains(value)) {
			return Optional.of(SearchMatchType.CONTAINS);
		}
		return Optional.empty();
	}
}
