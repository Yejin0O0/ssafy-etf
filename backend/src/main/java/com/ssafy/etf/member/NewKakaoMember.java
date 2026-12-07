package com.ssafy.etf.member;

/**
 * 카카오 계정 가입에 필요한 값.
 *
 * @param kakaoUserId 카카오 회원번호
 * @param nickname 닉네임
 * @param termsVersion 동의한 약관 버전
 */
public record NewKakaoMember(String kakaoUserId, String nickname, String termsVersion) {
}
