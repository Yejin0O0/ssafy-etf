package com.ssafy.etf.datacollect;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * 휴장일 CSV({@code holiday_date,name}). 담당자가 KRX 휴장일 페이지에서 받은 날짜를 이 형식으로 옮긴다([로컬 DB 구축](docs/conventions/local-db.md)).
 * 날짜는 {@code yyyy-MM-dd}이고 이름은 비워도 된다. 첫 줄의 머리글, 빈 줄, {@code #}로 시작하는 줄은 건너뛴다.
 */
public final class MarketHolidaySeed {

	/** 첫 줄에만 둘 수 있는 머리글. 공백은 무시한다 */
	private static final String HEADER = "holiday_date,name";
	private static final char BOM = '\uFEFF';
	/** {@code market_holiday.name} 길이 */
	private static final int MAX_NAME_LENGTH = 100;

	private MarketHolidaySeed() {
		// 인스턴스를 만들지 않는다
	}

	/** 지정한 휴장일 CSV를 읽는다. */
	public static List<MarketHoliday> read(Path seedFile) {
		try {
			return parse(Files.readAllLines(seedFile, StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new UncheckedIOException("휴장일 CSV를 읽지 못했습니다: " + seedFile.toAbsolutePath(), e);
		}
	}

	/** 한 줄이라도 틀리면 몇 번째 줄인지 알리고 실패한다. 일부만 넣지 않는다 */
	static List<MarketHoliday> parse(List<String> lines) {
		List<MarketHoliday> holidays = new ArrayList<>();
		for (int index = 0; index < lines.size(); index++) {
			String line = lines.get(index);
			if (index == 0 && !line.isEmpty() && line.charAt(0) == BOM) {
				line = line.substring(1);
			}
			line = line.strip();
			if (line.isEmpty() || line.startsWith("#") || index == 0 && isHeader(line)) {
				continue;
			}
			holidays.add(parseLine(line, index + 1));
		}
		return holidays;
	}

	private static boolean isHeader(String line) {
		return line.replaceAll("\\s", "").equals(HEADER);
	}

	private static MarketHoliday parseLine(String line, int lineNumber) {
		String[] columns = line.split(",", 2);
		try {
			LocalDate date = LocalDate.parse(columns[0].strip());
			String name = columns.length < 2 || columns[1].isBlank() ? null : columns[1].strip();
			if (name != null && name.length() > MAX_NAME_LENGTH) {
				throw new IllegalArgumentException(
					"휴장일 CSV " + lineNumber + "번째 줄의 이름이 " + MAX_NAME_LENGTH + "자를 넘습니다.");
			}
			return new MarketHoliday(date, name);
		} catch (DateTimeParseException e) {
			throw new IllegalArgumentException("휴장일 CSV " + lineNumber + "번째 줄의 날짜가 yyyy-MM-dd 형식이 아닙니다.", e);
		}
	}
}
