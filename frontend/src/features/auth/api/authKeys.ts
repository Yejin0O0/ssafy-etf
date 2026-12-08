export const authKeys = {
  all: ['auth'] as const,
  nicknameAvailability: (nickname: string) =>
    [...authKeys.all, 'nickname-availability', nickname] as const,
}
