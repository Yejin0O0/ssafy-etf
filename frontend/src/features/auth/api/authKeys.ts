export const authKeys = {
  all: ['auth'] as const,
  nicknameAvailability: (nickname: string) =>
    [...authKeys.all, 'nickname-availability', nickname] as const,
  pendingKakaoSignup: (attemptId: string) =>
    [...authKeys.all, 'pending-kakao-signup', attemptId] as const,
}
