import { describe, expect, it } from 'vitest'
import { buildSubmitRequest } from './submitRequest'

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

  it('답하지 않은 문항이 있으면 본문을 만들지 않는다', () => {
    expect(buildSubmitRequest('attempt-1', list, { q02: 'q02-1' })).toBeNull()
  })
})
