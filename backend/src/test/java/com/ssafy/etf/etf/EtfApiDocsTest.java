package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.support.MockAllMappers;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 목록 행의 분류 코드가 명세에 값 목록으로 나와 FE 타입이 유니언이 된다 (ERD 분류 코드, Issue #65). DB 없이 돈다. */
@SpringBootTest(properties = {
	"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
	"spring.flyway.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MockAllMappers.class)
class EtfApiDocsTest {

	@Autowired
	private MockMvc mvc;

	@ParameterizedTest
	@ValueSource(strings = {"EtfListItem", "InterestEtfListItem", "EtfDetailResponse"})
	@DisplayName("목록 행과 상세의 자산 유형·투자 지역은 ERD 코드 값만 받는다")
	void classificationCodes(String schemaName) throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode properties = JsonMapper.builder().build().readTree(body)
			.at("/components/schemas/" + schemaName + "/properties");
		assertThat(values(properties.path("assetClass").path("enum")))
			.containsExactly("STOCK", "BOND", "COMMODITY", "REAL_ESTATE", "CURRENCY", "MIXED", "OTHER");
		assertThat(values(properties.path("region").path("enum")))
			.containsExactly("DOMESTIC", "US", "OTHER_OVERSEAS");
	}

	@Test
	@DisplayName("목록 API의 sort 파라미터는 네 정렬 값과 관련도순만 받는다고 명세에 나온다 (MVP-L08·S02)")
	void listSortValues() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode parameters = JsonMapper.builder().build().readTree(body).at("/paths/~1api~1v1~1etfs/get/parameters");
		JsonNode sort = null;
		for (JsonNode parameter : parameters) {
			if ("sort".equals(parameter.path("name").asText())) {
				sort = parameter;
			}
		}
		assertThat(sort).isNotNull();
		assertThat(values(sort.path("schema").path("enum")))
			.containsExactly("netAssets,desc", "totalFee,asc", "changeRate,desc", "tradeValue,desc", "relevance");
		assertThat(sort.path("schema").path("default").asText()).isEqualTo("netAssets,desc");
	}

	@Test
	@DisplayName("상세의 상장 상태와 영역 출처는 코드 값만 받는다 (MVP-D01·D07)")
	void detailStatusAndSourceCodes() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode schemas = JsonMapper.builder().build().readTree(body).at("/components/schemas");
		assertThat(values(schemas.at("/EtfDetailResponse/properties/listingStatus/enum")))
			.containsExactly("LISTED", "DELISTED");
		assertThat(values(schemas.at("/EtfDetailPrice/properties/source/enum"))).containsExactly("KRX", "ETFRO");
		assertThat(values(schemas.at("/EtfDetailReturns/properties/source/enum"))).containsExactly("KRX", "ETFRO");
		assertThat(values(schemas.at("/EtfDetailHoldings/properties/source/enum"))).containsExactly("KRX", "ETFRO");
		assertThat(values(schemas.at("/EtfDetailFees/properties/source/enum"))).containsExactly("KRX", "ETFRO");
		assertThat(values(schemas.at("/EtfDetailDistributions/properties/source/enum")))
			.containsExactly("KRX", "ETFRO");
	}

	@Test
	@DisplayName("상세의 구성종목 영역은 기준일·출처·지연과 목록을 항상 주고, 이름·비중은 비어 올 수 있다고 명세에 나온다 (MVP-D03)")
	void detailHoldingsSchema() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode schemas = JsonMapper.builder().build().readTree(body).at("/components/schemas");
		assertThat(values(schemas.at("/EtfDetailResponse/required"))).contains("holdings");
		assertThat(values(schemas.at("/EtfDetailHoldings/required")))
			.containsExactlyInAnyOrder("items", "baseDate", "source", "delayed", "partiallyDisclosed");
		assertThat(schemas.at("/EtfDetailHoldings/properties/items/items/$ref").asText())
			.endsWith("/EtfDetailHolding");
		assertThat(values(schemas.at("/EtfDetailHolding/required")))
			.containsExactlyInAnyOrder("rank", "name", "weight", "cashOrDerivative");
		// OpenAPI 3.1은 비어 올 수 있는 값을 type 목록의 "null"로 나타낸다
		assertThat(values(schemas.at("/EtfDetailHolding/properties/name/type"))).contains("null");
		assertThat(values(schemas.at("/EtfDetailHolding/properties/weight/type"))).contains("null");
		assertThat(values(schemas.at("/EtfDetailHolding/properties/rank/type"))).doesNotContain("null");
	}

	@Test
	@DisplayName("상세 분배금의 지급 주기는 여섯 코드 값만 받고 null은 정보 미확인이다 (MVP-D06)")
	void detailDistributionFrequencyCodes() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode frequency = JsonMapper.builder().build().readTree(body)
			.at("/components/schemas/EtfDetailDistributions/properties/frequency");
		assertThat(values(frequency.path("enum")))
			.containsExactly("MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL", "NONE", "UNDETERMINED");
	}

	@Test
	@DisplayName("상세 위험 영역의 산출 방식은 세 코드 값만 받는다 (MVP-D05)")
	void detailRiskMethodCodes() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode schemas = JsonMapper.builder().build().readTree(body).at("/components/schemas");
		assertThat(values(schemas.at("/EtfDetailRisk/properties/method/enum")))
			.containsExactly("STANDARD", "SHORT_HISTORY", "ASSET_CLASS");
	}

	@Test
	@DisplayName("상세의 일부 공개 여부는 항상 오고, 최근 12개월 분배율과 위험 계산 기간은 비어 올 수 있다고 명세에 나온다 (MVP-D03·D05·D06)")
	void detailMissingFieldsSchema() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode schemas = JsonMapper.builder().build().readTree(body).at("/components/schemas");
		assertThat(values(schemas.at("/EtfDetailHoldings/required"))).contains("partiallyDisclosed");
		assertThat(values(schemas.at("/EtfDetailHoldings/properties/partiallyDisclosed/type"))).doesNotContain("null");
		assertThat(values(schemas.at("/EtfDetailDistributions/required"))).contains("rate");
		assertThat(values(schemas.at("/EtfDetailDistributions/properties/rate/type"))).contains("null");
		assertThat(values(schemas.at("/EtfDetailRisk/required"))).contains("calcPeriodStart", "calcPeriodEnd");
		assertThat(values(schemas.at("/EtfDetailRisk/properties/calcPeriodStart/type"))).contains("null");
		assertThat(values(schemas.at("/EtfDetailRisk/properties/calcPeriodEnd/type"))).contains("null");
	}

	@Test
	@DisplayName("비교 후보 ETF API가 명세에 나오고, 두 목록은 항상 오며 총보수·순자산총액은 비어 올 수 있다 (CMP-03)")
	void compareCandidatesSchema() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode root = JsonMapper.builder().build().readTree(body);
		JsonNode operation = root.at("/paths/~1api~1v1~1etfs~1{ticker}~1compare-candidates/get");
		assertThat(operation.path("operationId").asText()).isEqualTo("getEtfCompareCandidates");
		assertThat(operation.path("responses").has("404")).isTrue();
		JsonNode schemas = root.at("/components/schemas");
		assertThat(values(schemas.at("/EtfCompareCandidatesResponse/required")))
			.containsExactlyInAnyOrder("sameIndex", "holdingOverlap");
		assertThat(values(schemas.at("/SameIndexCandidate/required")))
			.containsExactlyInAnyOrder("ticker", "name", "indexName", "totalFee", "netAssets", "yieldMultiple");
		assertThat(values(schemas.at("/HoldingOverlapCandidate/required")))
			.containsExactlyInAnyOrder("ticker", "name", "overlapCount", "overlapNames", "totalFee", "netAssets");
		assertThat(values(schemas.at("/SameIndexCandidate/properties/totalFee/type"))).contains("null");
		assertThat(values(schemas.at("/HoldingOverlapCandidate/properties/netAssets/type"))).contains("null");
		assertThat(values(schemas.at("/HoldingOverlapCandidate/properties/overlapCount/type")))
			.doesNotContain("null");
	}

	private static List<String> values(JsonNode array) {
		List<String> result = new ArrayList<>();
		array.forEach(node -> {
			if (!node.isNull()) {
				result.add(node.asText());
			}
		});
		return result;
	}
}
