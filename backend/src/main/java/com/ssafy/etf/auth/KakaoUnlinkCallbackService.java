package com.ssafy.etf.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.MemberDeletion;

/**
 * 카카오 연결 끊기 알림(연결 해제 웹훅)을 처리한다 (MVP-A06, 인증 설계 04). 카카오는 {@code Authorization: KakaoAK <대표 어드민 키>}로
 * 보낸다. 키가 맞을 때만 회원 탈퇴와 같은 국내 삭제를 하고, 카카오가 이미 연결을 끊었으므로 연결 끊기는 요청하지 않는다.
 */
@Service
public class KakaoUnlinkCallbackService {
	private static final Logger log = LoggerFactory.getLogger(KakaoUnlinkCallbackService.class);
	private static final String PREFIX = "KakaoAK ";

	private final byte[] expectedAuthorization;
	private final MemberDeletion deletion;
	private final Clock clock;

	public KakaoUnlinkCallbackService(KakaoProperties properties, MemberDeletion deletion, Clock clock) {
		// 키를 비워 두면 어떤 요청도 카카오 알림으로 받지 않는다
		this.expectedAuthorization = properties.adminKey().isBlank() ? null
			: (PREFIX + properties.adminKey()).getBytes(StandardCharsets.UTF_8);
		this.deletion = deletion;
		this.clock = clock;
	}

	/**
	 * @param authorization 요청의 Authorization 헤더. 기록하지 않는다
	 * @param kakaoUserId 알림의 {@code user_id}(카카오 회원번호)
	 * @throws BusinessException 카카오가 보낸 요청이 아니면 {@code UNAUTHORIZED}. 이때는 아무것도 지우지 않는다
	 */
	public void handle(String authorization, String kakaoUserId) {
		// 알림을 받은 시각. 이보다 뒤에 연결된(다시 가입한) 카카오 계정은 이 알림의 대상이 아니다
		Instant receivedAt = clock.instant();
		if (!fromKakao(authorization)) {
			log.warn("카카오 연결 끊기 알림의 인증 헤더가 맞지 않아 거절했다");
			throw new BusinessException(CommonErrorCode.UNAUTHORIZED, "카카오 연결 끊기 알림의 인증 정보가 올바르지 않습니다.");
		}
		if (kakaoUserId == null || kakaoUserId.isBlank()) {
			// 카카오는 오류여도 200을 기대한다. 지울 대상이 없으므로 기록만 한다
			log.warn("카카오 연결 끊기 알림에 회원번호가 없어 처리하지 않았다");
			return;
		}
		// 처리 전에 받았다는 기록을 남긴다. 커밋 전에 서버가 멈추면 이 줄만 남아, '처리했다'가 없는 수신을 미완료로 찾는다
		log.info("카카오 연결 끊기 알림을 받았다. kakaoUserId={}, receivedAt={}", kakaoUserId, receivedAt);
		boolean deleted;
		try {
			deleted = deletion.deleteKakaoMember(kakaoUserId, receivedAt);
		} catch (RuntimeException ex) {
			// 카카오는 이 알림을 다시 보내지 않는다. 사람이 찾아 지울 수 있게 회원번호와 받은 시각을 남긴다.
			// 받은 시각 뒤에 연결된(다시 가입한) 계정은 지우면 안 된다(인증 설계 04)
			log.error("카카오 연결 끊기 알림의 삭제에 실패했다. 사람이 확인해 지워야 한다. kakaoUserId={}, receivedAt={}", kakaoUserId,
				receivedAt, ex);
			throw ex;
		}
		log.info("카카오 연결 끊기 알림을 처리했다. kakaoUserId={}, receivedAt={}, deleted={}", kakaoUserId, receivedAt, deleted);
	}

	private boolean fromKakao(String authorization) {
		if (expectedAuthorization == null || authorization == null) {
			return false;
		}
		// 키를 한 글자씩 맞혀 보는 시간 차 공격을 막으려고 일정 시간 비교를 쓴다
		return MessageDigest.isEqual(expectedAuthorization, authorization.getBytes(StandardCharsets.UTF_8));
	}
}
