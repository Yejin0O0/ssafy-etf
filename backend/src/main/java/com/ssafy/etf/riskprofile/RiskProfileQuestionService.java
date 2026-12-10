package com.ssafy.etf.riskprofile;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;

/**
 * 투자성향 테스트 문항 조회 (MVP-T02).
 */
@Service
public class RiskProfileQuestionService {

	private final RiskProfileQuestions questions;

	public RiskProfileQuestionService(RiskProfileQuestions questions) {
		this.questions = questions;
	}

	/** 요청마다 표시 순서로 섞은 문항 */
	public RiskProfileQuestionListResponse list() {
		return RiskProfileQuestionListResponse.from(questions.shuffled(ThreadLocalRandom.current()));
	}
}
