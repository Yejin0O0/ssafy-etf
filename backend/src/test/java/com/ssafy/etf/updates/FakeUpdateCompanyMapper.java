package com.ssafy.etf.updates;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 기업 연결표를 메모리에 둔 가짜 Mapper. SQL은 {@code UpdateCompanyMapperTest}(DbTest)가 본다.
 */
class FakeUpdateCompanyMapper implements UpdateCompanyMapper {

	private final Map<UpdateCompanyRef, UpdateCompany> rows = new LinkedHashMap<>();
	private long nextId = 1;

	@Override
	public List<UpdateCompany> findByMarket(CompanyMarket market) {
		return rows.values().stream().filter(row -> row.market() == market).toList();
	}

	@Override
	public List<UpdateCompany> findBackfillTargets(CompanyMarket market) {
		return findByMarket(market).stream().filter(row -> row.isTarget() && row.needsBackfill())
			.sorted(Comparator.comparing(UpdateCompany::id)).toList();
	}

	@Override
	public List<UpdateCompany> findTargets(CompanyMarket market) {
		return findByMarket(market).stream().filter(UpdateCompany::isTarget)
			.sorted(Comparator.comparing(UpdateCompany::id)).toList();
	}

	@Override
	public void upsertAll(List<UpdateCompanyEntry> entries, LocalDateTime syncedAt) {
		for (UpdateCompanyEntry entry : entries) {
			UpdateCompanyRef ref = new UpdateCompanyRef(entry.market(), entry.companyKey());
			UpdateCompany old = rows.get(ref);
			long id = old == null ? nextId++ : old.id();
			boolean target = old != null && old.isTarget();
			boolean backfill = old != null && old.needsBackfill();
			rows.put(ref, new UpdateCompany(id, entry.market(), entry.companyKey(), entry.corpCode(), entry.cik(),
				entry.name(), target, backfill));
		}
	}

	@Override
	public void updateFlags(List<Long> ids, boolean isTarget, boolean needsBackfill) {
		replace(ids, row -> new UpdateCompany(row.id(), row.market(), row.companyKey(), row.corpCode(), row.cik(),
			row.name(), isTarget, needsBackfill));
	}

	@Override
	public void clearBackfill(long id) {
		replace(List.of(id), row -> new UpdateCompany(row.id(), row.market(), row.companyKey(), row.corpCode(),
			row.cik(), row.name(), row.isTarget(), false));
	}

	@Override
	public void clearBackfillByMarket(CompanyMarket market) {
		replace(findByMarket(market).stream().map(UpdateCompany::id).toList(),
			row -> new UpdateCompany(row.id(), row.market(), row.companyKey(), row.corpCode(), row.cik(),
				row.name(), row.isTarget(), false));
	}

	Optional<UpdateCompany> find(CompanyMarket market, String key) {
		return Optional.ofNullable(rows.get(new UpdateCompanyRef(market, key)));
	}

	/** 테스트가 직접 넣는 행 */
	UpdateCompany put(CompanyMarket market, String key, String corpCode, String cik, boolean target,
		boolean backfill) {
		UpdateCompanyRef ref = new UpdateCompanyRef(market, key);
		UpdateCompany row = new UpdateCompany(nextId++, market, key, corpCode, cik, "가짜 기업 " + key, target,
			backfill);
		rows.put(ref, row);
		return row;
	}

	private void replace(List<Long> ids, java.util.function.UnaryOperator<UpdateCompany> change) {
		for (Map.Entry<UpdateCompanyRef, UpdateCompany> entry : new ArrayList<>(rows.entrySet())) {
			if (ids.contains(entry.getValue().id())) {
				rows.put(entry.getKey(), change.apply(entry.getValue()));
			}
		}
	}
}
