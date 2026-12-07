package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param accessToken Access 토큰(30분). FE는 메모리에만 둔다
 */
public record AccessTokenResponse(@Schema(description = "Access 토큰(JWT, 30분 유효)") String accessToken) {
}
