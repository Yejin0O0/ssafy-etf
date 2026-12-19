package com.ssafy.etf.updates;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * 정해 둔 응답을 차례로 돌려주는 가짜 해설 LLM. 응답이 비면 마지막 응답을 되풀이한다.
 */
class FakeUpdateExplainer implements UpdateExplainer {

	final Deque<String> responses = new ArrayDeque<>();
	final Deque<ReviewVerdict> verdicts = new ArrayDeque<>();
	final List<String> inputs = new ArrayList<>();
	int reviewCalls;
	/** 참이면 호출할 때 GMS 오류를 던진다 */
	boolean unavailable;
	/** 0보다 크면 생성 호출을 이 횟수만큼 받은 뒤부터 GMS 오류를 던진다 */
	int unavailableAfter;
	/** 참이면 호출할 때 GMS가 이 요청을 거절한다(HTTP 400) */
	boolean rejected;
	private String lastResponse;

	FakeUpdateExplainer respond(String... values) {
		responses.addAll(List.of(values));
		return this;
	}

	@Override
	public String explain(String llmInput, UpdateExplanationRules rules) {
		if (unavailable || unavailableAfter > 0 && inputs.size() >= unavailableAfter) {
			throw new UpdateExplainerUnavailableException(BatchErrorType.AUTH_REQUEST, "가짜 GMS 오류 status=401");
		}
		if (rejected) {
			throw new UpdateExplainerRejectedException("가짜 GMS 거절 status=400", null);
		}
		inputs.add(llmInput);
		if (!responses.isEmpty()) {
			lastResponse = responses.poll();
		}
		return lastResponse;
	}

	@Override
	public ReviewVerdict review(UpdateExplanation explanation, UpdateExplanationRules rules) {
		reviewCalls++;
		return verdicts.isEmpty() ? new ReviewVerdict(false, false) : verdicts.poll();
	}
}
