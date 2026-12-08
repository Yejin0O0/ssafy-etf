import { describe, expect, it } from 'vitest'
import { missingReasonText } from './missing'

// 결측 사유별 표시 (FE 규약 '빈 값·누락값 표시', 용어집 '결측 사유')
describe('missingReasonText', () => {
  it('사유가 없으면 미확인 표시 -다', () => {
    expect(missingReasonText(undefined)).toBe('-')
  })

  it('미공개는 미공개다', () => {
    expect(missingReasonText('UNDISCLOSED')).toBe('미공개')
  })

  it('해당 없음은 해당 없음이다', () => {
    expect(missingReasonText('NOT_APPLICABLE')).toBe('해당 없음')
  })

  it('확인 중은 앞에 항목 이름을 붙여 쓴다', () => {
    expect(missingReasonText('CHECKING', { subject: '변동' })).toBe('변동 확인 중')
  })

  it('확인 중에 항목 이름이 없으면 확인 중만 쓴다', () => {
    expect(missingReasonText('CHECKING')).toBe('확인 중')
  })
})
