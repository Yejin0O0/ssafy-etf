package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 출처의 기업 목록을 받아 기업 연결표에 upsert한다 (data-pipeline.md 'ETF 소식 수집'의 {@code UPDATE_COMPANY_SYNC}).
 * 공시 수집이 연결 행이 없는 후보를 찾았을 때도 이것으로 목록을 다시 받는다.
 */
@Service
public class UpdateCompanyDirectoryService {

	/** 한 번에 넣는 행 수 */
	private static final int CHUNK = 500;

	private final UpdateCompanyDirectory directory;
	private final UpdateCompanyMapper companyMapper;
	private final Clock clock;

	public UpdateCompanyDirectoryService(UpdateCompanyDirectory directory, UpdateCompanyMapper companyMapper,
		Clock clock) {
		this.directory = directory;
		this.companyMapper = companyMapper;
		this.clock = clock;
	}

	/** 목록을 받아 upsert하고 받은 기업 수를 돌려준다 */
	@Transactional
	public int sync(CompanyMarket market) {
		List<UpdateCompanyEntry> entries = directory.fetch(market);
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		for (int from = 0; from < entries.size(); from += CHUNK) {
			companyMapper.upsertAll(entries.subList(from, Math.min(from + CHUNK, entries.size())), now);
		}
		return entries.size();
	}
}
