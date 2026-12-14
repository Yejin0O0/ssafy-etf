import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseRiskGauge from './BaseRiskGauge.vue'

// 용어집 '위험 수준': 1단계가 가장 위험, 6칸 게이지, 라벨 1~6 = 매우 큼/큼/다소 큼/보통/작음/매우 작음
describe('BaseRiskGauge (위험 수준)', () => {
  const filled = (w: ReturnType<typeof mount>) => w.findAll('[data-cell="on"]').length

  it('4단계는 3칸을 칠하고 "보통"으로 표시한다 (변동 ■■■□□□ 보통)', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 4 } })
    expect(w.findAll('[data-cell]')).toHaveLength(6)
    expect(filled(w)).toBe(3)
    expect(w.text()).toContain('보통')
  })

  it.each([
    [1, 6, '매우 큼'],
    [2, 5, '큼'],
    [3, 4, '다소 큼'],
    [5, 2, '작음'],
    [6, 1, '매우 작음'],
  ])('%i단계는 %i칸, 라벨 "%s"', (level, cells, label) => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: level } })
    expect(filled(w)).toBe(cells)
    expect(w.get('[data-label]').text()).toBe(label)
  })

  it.each([1, 2, 3, 4, 5, 6])(
    '%i단계의 칠한 칸은 단계별 주황 진하기(bg-risk-%i), 빈 칸은 회색(bg-risk-empty)이다',
    (level) => {
      const w = mount(BaseRiskGauge, { props: { riskLevel: level } })
      for (const c of w.findAll('[data-cell="on"]'))
        expect(c.classes()).toContain(`bg-risk-${level}`)
      for (const c of w.findAll('[data-cell="off"]')) expect(c.classes()).toContain('bg-risk-empty')
    },
  )

  it.each([
    [1, 6, '매우 큼'],
    [2, 5, '큼'],
    [3, 4, '다소 큼'],
    [4, 3, '보통'],
    [5, 2, '작음'],
    [6, 1, '매우 작음'],
  ])(
    '전체 형도 %i단계는 %i칸을 칠하고 "가격 변동 %s"로 읽으며 단계 숫자는 없다',
    (level, cells, label) => {
      const w = mount(BaseRiskGauge, { props: { riskLevel: level, variant: 'full' } })
      expect(filled(w)).toBe(cells)
      expect(w.findAll('[data-cell]')).toHaveLength(6)
      expect(w.text()).toContain(`가격 변동 ${label}`)
      expect(w.text()).not.toMatch(/\d\s*단계/)
    },
  )

  // 화면 읽기 프로그램이 읽는 글자: aria-hidden을 뺀 텍스트와 aria-label
  const spoken = (el: Element): string => {
    if (el.getAttribute('aria-hidden') === 'true') return ''
    const label = el.getAttribute('aria-label')
    if (label && el.tagName !== 'BUTTON') return label
    return [...el.childNodes]
      .map((n) => (n.nodeType === 3 ? n.textContent : n instanceof Element ? spoken(n) : ''))
      .join(' ')
      .replace(/\s+/g, ' ')
      .trim()
  }

  // MVP-D05: 단계 숫자는 보여주지 않는다. 듣는 내용도 화면과 같아야 한다.
  it('짧은 형은 화면과 똑같이 "변동 매우 큼"으로 읽히고 단계 숫자는 읽지 않는다', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 1 } })
    const text = spoken(w.element)
    expect(text).toContain('변동 매우 큼')
    expect(text).not.toMatch(/\d단계/)
  })

  it('전체 형은 "가격 변동 보통 · 서비스 산출 기준"과 "대체 기준"을 읽고 단계 숫자는 읽지 않는다', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 4, variant: 'full', isFallback: true } })
    const text = spoken(w.element)
    expect(text).toContain('가격 변동 보통')
    expect(text).toContain('서비스 산출 기준')
    expect(text).toContain('대체 기준')
    expect(text).not.toMatch(/\d단계/)
  })

  it('값이 없으면 칸을 칠하지 않고 -와 "데이터 미확인" 툴팁을 보여준다 (결측 사유: 미확인, MVP-D05)', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: null } })
    expect(w.find('[data-cell]').exists()).toBe(false)
    expect(w.get('[tabindex="0"]').text()).toBe('-')
    expect(w.get('[role="tooltip"]').text()).toBe('데이터 미확인')
  })

  // MVP-D05 표시 형태 2가지
  const EXPLAIN =
    '최근 3년 동안 가격이 오르내린 폭이에요. 클수록 짧은 기간에 많이 오르거나 내릴 수 있어요.'

  it('짧은 형(기본, 카드용)은 "변동 ■■■□□□ 보통" 옆에 ⓘ 툴팁으로 설명한다', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 4 } })
    expect(w.text()).toContain('변동')
    expect(w.get('button').attributes('aria-label')).toBe('위험 수준 설명')
    expect(w.get('[role="tooltip"]').text()).toBe(EXPLAIN)
  })

  it('전체 형(상세용)은 "가격 변동 보통 · 서비스 산출 기준"과 설명 한 줄을 보여준다', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 4, variant: 'full' } })
    expect(w.text()).toContain('가격 변동 보통')
    expect(w.text()).toContain('서비스 산출 기준')
    expect(w.text()).toContain(EXPLAIN)
    expect(w.find('button').exists()).toBe(false)
  })

  it('전체 형에 description을 넘기면 기존 설명 대신 그 문장을 보여준다 (산출 방식별 설명, MVP-D05)', () => {
    const description = '확보된 기간의 가격 변동을 바탕으로 계산했어요.'
    const w = mount(BaseRiskGauge, { props: { riskLevel: 4, variant: 'full', description } })
    expect(w.text()).toContain(description)
    expect(w.text()).not.toContain(EXPLAIN)
  })

  it('짧은 형은 description을 넘겨도 ⓘ 툴팁 설명을 바꾸지 않는다', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 4, description: '다른 문장이에요.' } })
    expect(w.get('[role="tooltip"]').text()).toBe(EXPLAIN)
    expect(w.text()).not.toContain('다른 문장이에요.')
  })

  it('전체 형에서 시세 이력이 짧으면 "대체 기준"을 표시한다', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 2, variant: 'full', isFallback: true } })
    expect(w.text()).toContain('대체 기준')
  })

  it('짧은 형에는 "대체 기준"을 표시하지 않는다', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 2, isFallback: true } })
    expect(w.text()).not.toContain('대체 기준')
  })

  it('결측 사유가 확인 중이면 -가 아니라 "변동 확인 중"으로 표시한다 (MVP-D05)', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: null, missingReason: 'CHECKING' } })
    expect(w.text()).toContain('변동 확인 중')
    expect(w.text()).not.toContain('데이터 미확인')
  })

  it('전체 형에서 확인 중이면 "가격 변동 정보 확인 중"으로 표시하고 설명은 없다 (MVP-D05)', () => {
    const w = mount(BaseRiskGauge, {
      props: {
        riskLevel: null,
        missingReason: 'CHECKING',
        variant: 'full',
        description: '설명이 있어도 산출하지 못했으면 보이지 않아요.',
      },
    })
    expect(w.text()).toBe('가격 변동 정보 확인 중')
    expect(w.find('[data-cell]').exists()).toBe(false)
  })

  it('전체 형에서 사유가 없으면 -와 "데이터 미확인" 툴팁이고 설명은 없다 (MVP-D05)', () => {
    const w = mount(BaseRiskGauge, {
      props: { riskLevel: null, variant: 'full', description: '보이지 않아요.' },
    })
    expect(w.get('[tabindex="0"]').text()).toBe('-')
    expect(w.get('[role="tooltip"]').text()).toBe('데이터 미확인')
    expect(w.text()).not.toContain('보이지 않아요.')
  })

  it('tipAlign을 ⓘ 설명 위치로 넘긴다', () => {
    const w = mount(BaseRiskGauge, { props: { riskLevel: 4, tipAlign: 'end' } })
    expect(w.get('[role="tooltip"]').classes()).toContain('right-0')
  })
})
