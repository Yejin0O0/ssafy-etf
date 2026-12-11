package com.ssafy.etf.global.config;

import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 비밀번호는 BCrypt 해시로만 저장한다 (인증 설계 01).
 * BCrypt는 UTF-8 72바이트까지만 비교하므로, 72바이트를 넘는 비밀번호는 앞부분이 같아도 맞지 않는 것으로 본다.
 * 가입·재설정 규칙(MVP-A01)이 72바이트를 넘는 비밀번호를 받지 않으므로 기존 해시와 그대로 호환된다.
 */
@Configuration(proxyBeanMethods = false)
public class PasswordEncoderConfig {

	/** BCrypt가 비교하는 최대 길이(UTF-8 바이트). 가입·재설정 규칙({@code PasswordRule})도 이 값을 상한으로 쓴다. */
	public static final int BCRYPT_MAX_BYTES = 72;

	/** BCryptPasswordEncoder 기본 비용과 같다. 기존 해시({@code $2a$10$})와 같은 비용이다. */
	private static final int DEFAULT_STRENGTH = 10;

	@Bean
	PasswordEncoder passwordEncoder() {
		return bcrypt(DEFAULT_STRENGTH);
	}

	/**
	 * 운영과 같은 72바이트 처리를 쓰되 BCrypt 비용만 고른다. 테스트가 비용을 낮출 때 쓴다.
	 */
	public static PasswordEncoder bcrypt(int strength) {
		return new Utf8LimitedPasswordEncoder(new BCryptPasswordEncoder(strength));
	}

	/** 72바이트에서 잘라 비교하는 BCrypt 동작을 막는다. 해시 형식은 BCrypt와 같다. */
	private static final class Utf8LimitedPasswordEncoder implements PasswordEncoder {

		private final PasswordEncoder delegate;

		private Utf8LimitedPasswordEncoder(PasswordEncoder delegate) {
			this.delegate = delegate;
		}

		@Override
		public String encode(CharSequence rawPassword) {
			return delegate.encode(rawPassword);
		}

		@Override
		public boolean matches(CharSequence rawPassword, String encodedPassword) {
			if (rawPassword == null || encodedPassword == null || exceedsLimit(rawPassword)) {
				return false;
			}
			return delegate.matches(rawPassword, encodedPassword);
		}

		@Override
		public boolean upgradeEncoding(String encodedPassword) {
			return delegate.upgradeEncoding(encodedPassword);
		}

		private static boolean exceedsLimit(CharSequence rawPassword) {
			return rawPassword.toString().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES;
		}
	}
}
