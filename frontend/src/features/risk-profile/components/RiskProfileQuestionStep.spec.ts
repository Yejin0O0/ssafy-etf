import { describe, expect, it } from 'vitest'
import { nextTick } from 'vue'
import { mount } from '@vue/test-utils'
import RiskProfileQuestionStep from './RiskProfileQuestionStep.vue'
import { questionIllustration } from './questionIllustrations'

const question = (questionId: string) => ({
  questionId,
  text: `테스트 문항 ${questionId}`,
  options: [{ optionId: `${questionId}-1`, text: '테스트 답' }],
})
const props = { number: 1, total: 11, canGoBack: false, isLast: false, canSubmit: false }

describe('RiskProfileQuestionStep 문항 그림', () => {
  it('문항 ID에 맞는 그림을 보여 준다', () => {
    const w = mount(RiskProfileQuestionStep, { props: { ...props, question: question('q04') } })
    expect(w.get('[data-testid="question-illustration"]').html()).toContain(
      questionIllustration('q04')!.slice(0, 60),
    )
  })

  it('그림이 없는 문항 ID면 그림 자리 없이 문항만 보여 준다', () => {
    const w = mount(RiskProfileQuestionStep, { props: { ...props, question: question('q99') } })
    expect(w.find('[data-testid="question-illustration"]').exists()).toBe(false)
    expect(w.get('[data-testid="question-text"]').text()).toBe('테스트 문항 q99')
  })
})

describe('RiskProfileQuestionStep 문항 전환', () => {
  it('문항이 바뀌면 새 질문 제목으로 포커스를 옮긴다', async () => {
    const w = mount(RiskProfileQuestionStep, {
      props: { ...props, question: question('q01') },
      attachTo: document.body,
    })
    await w.setProps({ question: question('q02'), number: 2 })
    await nextTick()

    expect(document.activeElement).toBe(w.get('[data-testid="question-text"]').element)
    w.unmount()
  })
})
