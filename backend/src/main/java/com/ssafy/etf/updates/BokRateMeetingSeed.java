package com.ssafy.etf.updates;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * 금통위 결정회의 일정 시드 파일 읽기. 한 줄이 '결정일,결정문 링크'이고 링크는 비워 둘 수 있다. {@code #}으로 시작하는 줄과 빈 줄은 건너뛴다. 형식이 틀린 줄이
 * 있으면 줄 번호를 알리고 멈춘다(서버가 뜨지 않는다).
 */
final class BokRateMeetingSeed {

	private BokRateMeetingSeed() {
		// 인스턴스를 만들지 않는다
	}

	static List<BokRateMeeting> read(InputStream input) {
		List<BokRateMeeting> meetings = new ArrayList<>();
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
			String line;
			int lineNo = 0;
			while ((line = reader.readLine()) != null) {
				lineNo++;
				String trimmed = line.strip();
				if (trimmed.isEmpty() || trimmed.startsWith("#")) {
					continue;
				}
				meetings.add(parse(trimmed, lineNo));
			}
		} catch (IOException e) {
			throw new UncheckedIOException("금통위 일정 시드를 읽지 못했다", e);
		}
		return meetings;
	}

	private static BokRateMeeting parse(String line, int lineNo) {
		String[] cells = line.split(",", -1);
		if (cells.length != 2) {
			throw new IllegalStateException("금통위 일정 시드 " + lineNo + "번째 줄은 '결정일,결정문 링크' 형식이어야 한다");
		}
		try {
			String url = cells[1].strip();
			return new BokRateMeeting(LocalDate.parse(cells[0].strip()), url.isEmpty() ? null : url);
		} catch (DateTimeParseException e) {
			throw new IllegalStateException("금통위 일정 시드 " + lineNo + "번째 줄의 결정일이 YYYY-MM-DD가 아니다", e);
		}
	}
}
