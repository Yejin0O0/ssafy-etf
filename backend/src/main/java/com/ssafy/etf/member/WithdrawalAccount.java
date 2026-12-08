package com.ssafy.etf.member;

public record WithdrawalAccount(String email, String passwordHash) {
	@Override
	public String toString() {
		return "WithdrawalAccount[redacted]";
	}
}
