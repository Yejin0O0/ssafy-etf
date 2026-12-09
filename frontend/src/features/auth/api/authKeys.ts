export const authKeys = {
  all: ['auth'] as const,
  nicknameAvailability: (nickname: string) =>
    [...authKeys.all, 'nickname-availability', nickname] as const,
  pendingKakaoSignup: () => [...authKeys.all, 'pending-kakao-signup'] as const,
}
