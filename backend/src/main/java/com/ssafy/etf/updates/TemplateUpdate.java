package com.ssafy.etf.updates;

/**
 * 템플릿 해설을 함께 쓰는 소식 한 건(ETF 자체 변화, 기준금리). 처음부터 {@code EXPLAINED}다(ERD 9절).
 */
public record TemplateUpdate(NewUpdateItem item, TemplateExplanation explanation) {
}
