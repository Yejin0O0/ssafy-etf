package com.ssafy.etf.member;

import org.springframework.stereotype.Service;

import com.ssafy.etf.auth.KakaoUnlinkClient;

/**
 * 회원 탈퇴 (MVP-A06). 국내 삭제를 커밋한 뒤 카카오 계정이면 카카오에 연결 끊기를 요청한다.
 * 연결 끊기 실패는 국내 삭제를 되돌리지 않는다. 트랜잭션 밖에서 불러야 외부 요청이 커밋 뒤에 나간다.
 */
@Service
public class MemberWithdrawalService {
	private final MemberDeletion deletion;
	private final KakaoUnlinkClient kakaoUnlink;

	public MemberWithdrawalService(MemberDeletion deletion, KakaoUnlinkClient kakaoUnlink) {
		this.deletion = deletion;
		this.kakaoUnlink = kakaoUnlink;
	}

	/**
	 * @param password 이메일 계정의 현재 비밀번호. 카카오 계정은 보지 않는다
	 */
	public void withdraw(long memberId, String password) {
		// 비밀번호 확인과 삭제는 로그인과 교착하지 않도록 다른 트랜잭션이다 (MemberDeletion.confirmPassword)
		String confirmedPasswordHash = deletion.confirmPassword(memberId, password);
		deletion.withdraw(memberId, confirmedPasswordHash)
			.ifPresent(kakaoUserId -> kakaoUnlink.unlink(memberId, kakaoUserId));
	}
}
