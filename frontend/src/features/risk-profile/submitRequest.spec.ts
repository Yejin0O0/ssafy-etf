import { describe, expect, it } from 'vitest'
import { buildSubmitRequest, readSubmitEntry } from './submitRequest'

const list = {
  questionVersion: 2,
  items: ['q02', 'q01'].map((id) => ({
    questionId: id,
    text: `테스트 문항 ${id}`,
    options: [{ optionId: `${id}-1`, text: '테스트 답' }],
  })),
}

describe('buildSubmitRequest (MVP-T04 보충)', () => {
  it('시도 ID·문항 버전·문항 순서대로 답·진입 경로 home을 담는다', () => {
    expect(buildSubmitRequest('attempt-1', list, { q01: 'q01-1', q02: 'q02-1' })).toEqual({
      attemptId: 'attempt-1',
      questionVersion: 2,
      answers: [
        { questionId: 'q02', optionId: 'q02-1' },
        { questionId: 'q01', optionId: 'q01-1' },
      ],
      entryPath: 'home',
    })
  })

  it('공유 화면에서 온 시작은 진입 경로 share와 유입 채널을 담는다', () => {
    const body = buildSubmitRequest(
      'attempt-1',
      list,
      { q01: 'q01-1', q02: 'q02-1' },
      {
        entryPath: 'share',
        channel: 'copy',
      },
    )
    expect(body).toMatchObject({ entryPath: 'share', channel: 'copy' })
  })

  it('유입 채널이 없음이면 channel을 담지 않는다', () => {
    const body = buildSubmitRequest(
      'attempt-1',
      list,
      { q01: 'q01-1', q02: 'q02-1' },
      {
        entryPath: 'share',
        channel: null,
      },
    )
    expect(body?.entryPath).toBe('share')
    expect(body).not.toHaveProperty('channel')
  })

  it('답하지 않은 문항이 있으면 본문을 만들지 않는다', () => {
    expect(buildSubmitRequest('attempt-1', list, { q02: 'q02-1' })).toBeNull()
  })
})

// 공유 화면 [나도 하러 가기]는 /test?entry=share&ref=…로 온다 (routes.md /test)
describe('readSubmitEntry', () => {
  it('entry=share면 진입 경로 share와 ref의 유입 채널이다', () => {
    expect(readSubmitEntry({ entry: 'share', ref: 'share' })).toEqual({
      entryPath: 'share',
      channel: 'share',
    })
  })

  it('entry=share인데 ref가 없거나 모르는 값이면 유입 채널은 없음이다', () => {
    expect(readSubmitEntry({ entry: 'share' })).toEqual({ entryPath: 'share', channel: null })
    expect(readSubmitEntry({ entry: 'share', ref: 'kakao' })).toEqual({
      entryPath: 'share',
      channel: null,
    })
  })

  it('entry가 없거나 모르는 값이면 홈에서 온 시작이고 ref는 보지 않는다', () => {
    expect(readSubmitEntry({})).toEqual({ entryPath: 'home', channel: null })
    expect(readSubmitEntry({ entry: 'ad', ref: 'copy' })).toEqual({
      entryPath: 'home',
      channel: null,
    })
  })
})
