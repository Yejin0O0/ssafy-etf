package com.ssafy.etf.riskprofile;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberErrorCode;

import tools.jackson.databind.json.JsonMapper;

/**
 * 투자성향 테스트 제출·채점 (MVP-T04, MVP-T10, MVP-T12 저장)과 회원 결과 조회 (MVP-T06, MVP-T12).
 */
@Service
public class RiskProfileResultService {

	/** 재전송으로 결과를 복구할 수 있는 기간 (MVP-T04 보충) */
	static final Duration RECOVERY_PERIOD = Duration.ofHours(24);

	/** 비회원 임시 결과를 두는 기간 (MVP-T12 보충) */
	private static final Duration GUEST_RESULT_RETENTION = Duration.ofHours(24);

	/** 정리 DELETE 한 번에 지우는 최대 행 수 */
	private static final int GUEST_RESULT_CLEANUP_BATCH_SIZE = 1000;

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final RiskProfileQuestions questions;
	private final RiskProfileResultMapper riskProfileResultMapper;
	private final Clock clock;

	public RiskProfileResultService(RiskProfileQuestions questions, RiskProfileResultMapper riskProfileResultMapper,
		Clock clock) {
		this.questions = questions;
		this.riskProfileResultMapper = riskProfileResultMapper;
		this.clock = clock;
	}

	/**
	 * 답을 채점하고 응답 로그와 결과를 한 트랜잭션에서 저장한다. 비회원이면 임시 결과를, 회원이면 회원 결과를 덮어쓴다. 같은 시도의
	 * 재전송과 동시 요청에는 첫 결과를 그대로 돌려주고 아무것도 새로 저장하지 않는다.
	 *
	 * @param memberId 회원 ID. 비회원이면 null
	 * @throws BusinessException 같은 시도에 다른 답이나 다른 제출자면 {@code RISK_PROFILE_ATTEMPT_CONFLICT}, 복구 기간이
	 *     지났으면 {@code RISK_PROFILE_ATTEMPT_EXPIRED}. 새 제출의 검증 실패는 {@link RiskProfileQuestions#validate}
	 */
	@Transactional
	public RiskProfileSubmitResult submit(Long memberId, RiskProfileSubmission submission) {
		Map<String, String> submitted = toMap(submission);
		var existing = riskProfileResultMapper.findLog(submission.attemptId());
		if (existing.isPresent()) {
			return resend(existing.get(), memberId, submitted);
		}
		Map<String, String> answers = questions.validate(submission.questionVersion(), submission.answers());
		RiskProfileScore score = questions.score(answers);
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
		String resultId = memberId == null ? UUID.randomUUID().toString() : null;
		String answersJson = JSON.writeValueAsString(new TreeMap<>(answers));
		try {
			riskProfileResultMapper.insertLog(submission.attemptId(), memberId, resultId, answersJson, score,
				submission.questionVersion(), submission.entryPath(), submission.channel(), now);
		} catch (DuplicateKeyException ex) {
			// 같은 시도의 동시 요청이 먼저 저장했다
			return resend(riskProfileResultMapper.findLogForShare(submission.attemptId()).orElseThrow(), memberId,
				submitted);
		}
		if (memberId == null) {
			riskProfileResultMapper.insertGuestResult(resultId, score, answersJson, submission.questionVersion(), now);
		} else {
			riskProfileResultMapper.upsertMemberResult(memberId, score, answersJson, submission.questionVersion(),
				now);
		}
		return new RiskProfileSubmitResult(resultId, submission.questionVersion(), score);
	}

	/**
	 * 회원 계정에 저장된 최신 결과를 읽는다. 결과 다시 보기와 결과 이전 선택창(MVP-T06, MVP-T12), 추천(MVP-L03)이 같이 쓴다.
	 *
	 * @throws BusinessException 회원이 없으면 {@code MEMBER_NOT_FOUND}, 결과가 없으면 {@code RISK_PROFILE_RESULT_NOT_FOUND}
	 */
	@Transactional(readOnly = true)
	public RiskProfileMemberResult getMemberResult(long memberId) {
		return findMemberResult(memberId).orElseThrow(() -> {
			if (!riskProfileResultMapper.existsMember(memberId)) {
				return new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다.");
			}
			return new BusinessException(RiskProfileErrorCode.RISK_PROFILE_RESULT_NOT_FOUND, "저장된 테스트 결과가 없습니다.");
		});
	}

	/**
	 * 회원 계정에 저장된 최신 결과. 위험 한도와 근거 문장은 저장한 유형·투자 기간으로 다시 만든다.
	 *
	 * @return 테스트를 하지 않았거나 회원이 없으면 빈 값
	 */
	@Transactional(readOnly = true)
	public Optional<RiskProfileMemberResult> findMemberResult(long memberId) {
		return riskProfileResultMapper.findMemberResult(memberId).map(row -> new RiskProfileMemberResult(
			questions.restore(row.profileType(), row.investmentPeriod(), row.interestTopic(), row.questionVersion()),
			row.questionVersion(), row.questionVersion() != questions.questionVersion(), row.completedAt(),
			row.version()));
	}

	/**
	 * 결과 이전 (MVP-T12 보충). 비회원 임시 결과를 계정 결과로 옮기고 이전 기록을 한 트랜잭션에서 남긴다. 완료 시각은 비교하지 않는다.
	 * 같은 회원이 이미 옮긴 resultId를 다시 보내면(성공 응답 유실) 아무것도 바꾸지 않고 지금 계정 결과를 돌려준다.
	 *
	 * @param expectedVersion 사용자가 확인한 계정 결과의 버전. 결과가 없었으면 null
	 * @return 이전한 뒤 계정 결과
	 * @throws BusinessException 회원이 없으면 {@code MEMBER_NOT_FOUND}, 확인한 뒤 계정 결과가 바뀌었으면
	 *     {@code RISK_PROFILE_RESULT_VERSION_CHANGED}, 임시 결과가 없거나 만료됐거나 다른 계정이 옮겼으면
	 *     {@code RISK_PROFILE_GUEST_RESULT_UNAVAILABLE}
	 */
	// READ_COMMITTED: 같은 회원의 동시 재요청이 임시 결과 잠금을 기다린 뒤, 먼저 커밋된 계정 결과를 읽어 돌려준다
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public RiskProfileMemberResult claimGuestResult(long memberId, String resultId, Long expectedVersion) {
		// 회원 행을 공유 잠금으로 읽는다. 탈퇴(회원 행 잠금 뒤 삭제)는 이전이 끝날 때까지 기다리고, 이미 탈퇴했으면
		// 쓰기가 FK에 걸려 500이 되기 전에 가른다
		if (!riskProfileResultMapper.lockMember(memberId)) {
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다.");
		}
		RiskProfileGuestResultRow guest = riskProfileResultMapper.findGuestResultForUpdate(resultId)
			.orElseThrow(RiskProfileResultService::guestResultUnavailable);
		if (guest.claimedMemberId() != null) {
			if (guest.claimedMemberId() != memberId) {
				throw guestResultUnavailable();
			}
			return getMemberResult(memberId);
		}
		Instant createdAt = guest.createdAt().toInstant(ZoneOffset.UTC);
		if (!clock.instant().isBefore(createdAt.plus(GUEST_RESULT_RETENTION))) {
			throw guestResultUnavailable();
		}
		if (expectedVersion == null) {
			try {
				riskProfileResultMapper.insertMemberResultFromGuest(memberId, resultId);
			} catch (DuplicateKeyException ex) {
				throw resultVersionChanged();
			}
		} else if (riskProfileResultMapper.overwriteMemberResultFromGuest(memberId, resultId, expectedVersion) == 0) {
			throw resultVersionChanged();
		}
		riskProfileResultMapper.markGuestResultClaimed(resultId, memberId,
			LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
		return getMemberResult(memberId);
	}

	private static BusinessException guestResultUnavailable() {
		return new BusinessException(RiskProfileErrorCode.RISK_PROFILE_GUEST_RESULT_UNAVAILABLE,
			"계정에 저장할 수 없는 결과입니다.");
	}

	private static BusinessException resultVersionChanged() {
		return new BusinessException(RiskProfileErrorCode.RISK_PROFILE_RESULT_VERSION_CHANGED,
			"확인한 뒤 계정 결과가 바뀌었습니다.");
	}

	/**
	 * 하루 한 번 정리 (MVP-T12, ERD 3-1). 이전하지 않은 임시 결과는 만든 지, 이전한 임시 결과는 이전한 지 24시간이 지나면 지운다.
	 * 응답 로그는 지우지 않는다(MVP-T10).
	 */
	public void cleanUpGuestResults() {
		cleanUpGuestResults(GUEST_RESULT_CLEANUP_BATCH_SIZE);
	}

	/**
	 * 한 트랜잭션으로 묶지 않고 {@code batchSize}건씩 나눠 지운다. DELETE 하나가 끝날 때마다 잠금이 풀려 그 사이 비회원 제출이
	 * 기다리지 않는다.
	 */
	void cleanUpGuestResults(int batchSize) {
		LocalDateTime cutoff = LocalDateTime.ofInstant(clock.instant().minus(GUEST_RESULT_RETENTION), ZoneOffset.UTC);
		while (riskProfileResultMapper.deleteUnclaimedGuestResultsBefore(cutoff, batchSize) == batchSize) {
			// 남은 만료 행이 있을 수 있다
		}
		while (riskProfileResultMapper.deleteClaimedGuestResultsBefore(cutoff, batchSize) == batchSize) {
			// 남은 만료 행이 있을 수 있다
		}
	}

	private RiskProfileSubmitResult resend(RiskProfileResponseLogRow log, Long memberId,
		Map<String, String> submitted) {
		Map<String, String> stored = JSON.readValue(log.answers(),
			JSON.getTypeFactory().constructMapType(Map.class, String.class, String.class));
		// 비회원끼리는 회원 ID로 가를 수 없어 시도 ID(추측할 수 없는 UUID, 그 탭에만 있다)와 같은 답을 함께 가진 경우만 첫 결과를 준다
		if (!Objects.equals(log.memberId(), memberId) || !stored.equals(submitted)) {
			throw new BusinessException(RiskProfileErrorCode.RISK_PROFILE_ATTEMPT_CONFLICT,
				"같은 시도 ID로 다른 답이나 다른 제출자의 요청이 왔습니다.");
		}
		Instant submittedAt = log.createdAt().toInstant(ZoneOffset.UTC);
		if (!clock.instant().isBefore(submittedAt.plus(RECOVERY_PERIOD))) {
			throw new BusinessException(RiskProfileErrorCode.RISK_PROFILE_ATTEMPT_EXPIRED,
				"첫 제출 뒤 24시간이 지나 결과를 복구할 수 없습니다.");
		}
		return new RiskProfileSubmitResult(log.resultId(), log.questionVersion(), questions.replay(log.profileType(),
			log.investmentPeriod(), log.interestTopic(), log.riskLimit()));
	}

	/** 재전송 비교용. 같은 문항이 두 번 오면 다른 답으로 본다 */
	private static Map<String, String> toMap(RiskProfileSubmission submission) {
		Map<String, String> answers = new LinkedHashMap<>();
		for (RiskProfileAnswer answer : submission.answers()) {
			if (answers.put(answer.questionId(), answer.optionId()) != null) {
				answers.put(answer.questionId(), null);
			}
		}
		return answers;
	}
}
