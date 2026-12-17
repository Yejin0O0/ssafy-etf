import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseSearchInput, { type SearchSuggestion } from './BaseSearchInput.vue'

const items: SearchSuggestion[] = [
  { id: '000001', name: '테스트ETF 미국대표', code: '000001' },
  { id: '000002', name: '테스트ETF 미국 레버리지', code: '000002', badge: '레버리지' },
  { id: '000003', name: '테스트ETF 미국채', code: '000003' },
  { id: '000004', name: '테스트ETF 미국배당', code: '000004' },
  { id: '000005', name: '테스트ETF 미국기술', code: '000005' },
  { id: '000006', name: '테스트ETF 미국소형', code: '000006' },
]

type Props = {
  modelValue: string
  suggestions: SearchSuggestion[]
  hasMore: boolean
  isLoading: boolean
  isError: boolean
  examples: readonly string[]
  examplesTitle: string
  emptyTitle: string
  emptyHint: string
  disabled: boolean
}
const setup = (props: Partial<Props> = {}) =>
  mount(BaseSearchInput, {
    props: { modelValue: '미국', suggestions: items, hasMore: true, ...props },
    attachTo: document.body,
  })

describe('BaseSearchInput (검색칸, MVP-S01)', () => {
  it('combobox 역할과 라벨을 가진다', () => {
    const input = setup().get('input')
    expect(input.attributes('role')).toBe('combobox')
    expect(input.attributes('aria-label')).toBe('ETF 검색')
  })

  it('입력하면 update:modelValue를 보낸다', async () => {
    const w = setup({ modelValue: '' })
    await w.get('input').setValue('kodex')
    expect(w.emitted('update:modelValue')?.[0]).toEqual(['kodex'])
  })

  it('포커스하면 드롭다운을 열고 후보를 최대 5개만 보여준다', async () => {
    const w = setup()
    await w.get('input').trigger('focus')
    expect(w.get('input').attributes('aria-expanded')).toBe('true')
    expect(w.findAll('[role="option"]')).toHaveLength(5)
  })

  // 데스크톱 헤더에서 검색칸이 좁아져도(#334) 후보 이름이 읽히도록 드롭다운은 최소 폭을 가진다.
  // 모바일은 검색칸이 한 줄을 다 쓰므로 최소 폭을 두지 않는다(아주 좁은 화면에서 밖으로 넘치지 않게)
  it('드롭다운은 검색칸 폭을 따르고, 데스크톱에서만 최소 폭(min-w-72)을 가진다', async () => {
    const w = setup()
    await w.get('input').trigger('focus')
    const dropdown = w.get('[role="listbox"]').element.closest('.absolute')!
    const classes = dropdown.className.split(' ')
    expect(classes).toEqual(expect.arrayContaining(['inset-x-0', 'desktop:min-w-72']))
    expect(classes).not.toContain('min-w-72')
  })

  it('검색어와 일치하는 글자를 강조한다', async () => {
    const w = setup()
    await w.get('input').trigger('focus')
    expect(w.get('[role="option"] mark').text()).toBe('미국')
  })

  it('공백·대소문자·전각이 달라도 일치하는 글자를 강조한다', async () => {
    const w = setup({ modelValue: 'ＥＴＦ미국' })
    await w.get('input').trigger('focus')
    expect(w.get('[role="option"] mark').text()).toBe('ETF 미국')
  })

  it('검색어는 50자까지만 입력받는다', () => {
    expect(setup().get('input').attributes('maxlength')).toBe('50')
  })

  it('레버리지·인버스 배지를 함께 보여준다', async () => {
    const w = setup()
    await w.get('input').trigger('focus')
    expect(w.findAll('[role="option"]')[1]!.text()).toContain('레버리지')
  })

  it('↓로 후보를 고르고 Enter를 누르면 select를 보낸다', async () => {
    const w = setup()
    const input = w.get('input')
    await input.trigger('focus')
    await input.trigger('keydown', { key: 'ArrowDown' })
    await input.trigger('keydown', { key: 'ArrowDown' })
    expect(input.attributes('aria-activedescendant')).toBe(
      w.findAll('[role="option"]')[1]!.attributes('id'),
    )
    await input.trigger('keydown', { key: 'Enter' })
    expect(w.emitted('select')?.[0]).toEqual([items[1]])
  })

  it('고른 후보 없이 Enter를 누르면 검색어로 submit을 보낸다 (검색 중 목록)', async () => {
    const w = setup()
    await w.get('input').trigger('focus')
    await w.get('input').trigger('keydown', { key: 'Enter' })
    expect(w.emitted('submit')?.[0]).toEqual(['미국'])
    expect(w.emitted('select')).toBeUndefined()
  })

  it('"검색 결과 전체 보기"를 누르면 Enter처럼 submit을 보낸다', async () => {
    const w = setup()
    await w.get('input').trigger('focus')
    expect(w.get('[data-see-all]').text()).toBe("'미국' 검색 결과 전체 보기")
    await w.get('[data-see-all]').trigger('click')
    expect(w.emitted('submit')?.[0]).toEqual(['미국'])
  })

  it('결과가 5개를 넘지 않으면 "검색 결과 전체 보기"를 보여주지 않는다', async () => {
    const w = setup({ suggestions: items.slice(0, 5), hasMore: false })
    await w.get('input').trigger('focus')
    expect(w.find('[data-see-all]').exists()).toBe(false)
  })

  it('Esc를 누르면 드롭다운을 닫는다', async () => {
    const w = setup()
    await w.get('input').trigger('focus')
    await w.get('input').trigger('keydown', { key: 'Escape' })
    expect(w.get('input').attributes('aria-expanded')).toBe('false')
    expect(w.find('[role="listbox"]').exists()).toBe(false)
  })

  it('Esc로 닫은 뒤 포커스가 남은 입력칸을 누르면 드롭다운을 다시 연다', async () => {
    const w = setup()
    await w.get('input').trigger('focus')
    await w.get('input').trigger('keydown', { key: 'Escape' })
    await w.get('input').trigger('click')
    expect(w.get('input').attributes('aria-expanded')).toBe('true')
    expect(w.findAll('[role="option"]')).toHaveLength(5)
  })

  it('검색어가 비어 있거나 공백뿐이면 드롭다운을 열지 않는다', async () => {
    for (const modelValue of ['', '  ']) {
      const w = setup({ modelValue })
      await w.get('input').trigger('focus')
      expect(w.find('[role="listbox"]').exists()).toBe(false)
      w.unmount()
    }
  })

  it('후보가 없으면 결과 없음과 종목명·종목코드로 찾아보라는 안내를 보여준다', async () => {
    const w = setup({ suggestions: [], hasMore: false })
    await w.get('input').trigger('focus')
    expect(w.text()).toContain('검색 결과가 없어요')
    expect(w.text()).toContain('종목명이나 종목코드 6자리로 찾아보세요')
    expect(w.find('[data-see-all]').exists()).toBe(false)
  })

  it('찾는 중에는 결과 없음 안내를 보여주지 않는다', async () => {
    const w = setup({ suggestions: [], hasMore: false, isLoading: true })
    await w.get('input').trigger('focus')
    expect(w.text()).not.toContain('검색 결과가 없어요')
  })

  it('드롭다운 조회에 실패하면 드롭다운을 보여주지 않는다', async () => {
    const w = setup({ suggestions: [], hasMore: false, isError: true })
    await w.get('input').trigger('focus')
    expect(w.get('input').attributes('aria-expanded')).toBe('false')
    expect(w.text()).not.toContain('검색 결과가 없어요')
  })

  // 한글은 IME로 조합한다. 칸의 글자는 조합 중에도 따라오지만, 조회할 검색어(term)는 조합이 끝나야 보낸다.
  // 조합을 끝내는 Enter로 검색하면 안 된다.
  it('한글 조합 중에도 입력한 글자를 바로 보낸다', async () => {
    const w = setup({ modelValue: '' })
    const input = w.get('input')
    await input.trigger('compositionstart')
    ;(input.element as HTMLInputElement).value = '반도체'
    await input.trigger('input', { isComposing: true })
    expect(w.emitted('update:modelValue')?.at(-1)).toEqual(['반도체'])
  })

  it('조회할 검색어는 한글 조합 중에는 보내지 않고, 조합이 끝나면 보낸다', async () => {
    const w = setup({ modelValue: '' })
    const input = w.get('input')
    await input.trigger('compositionstart')
    ;(input.element as HTMLInputElement).value = '반ㄷ'
    await input.trigger('input', { isComposing: true })
    expect(w.emitted('term')).toBeUndefined()
    ;(input.element as HTMLInputElement).value = '반도'
    await input.trigger('compositionend')
    expect(w.emitted('term')).toEqual([['반도']])
  })

  it('조합 없이 입력하면 조회할 검색어를 바로 보낸다', async () => {
    const w = setup({ modelValue: '' })
    await w.get('input').setValue('kodex')
    expect(w.emitted('term')).toEqual([['kodex']])
  })

  it('한글 조합을 끝내는 Enter로는 검색하지 않는다', async () => {
    const w = setup({ modelValue: '반도체' })
    await w.get('input').trigger('keydown', { key: 'Enter', isComposing: true })
    await w.get('input').trigger('keydown', { key: 'Enter', keyCode: 229 })
    expect(w.emitted('submit')).toBeUndefined()
  })

  // 빈칸 Enter는 검색 중이어도 검색을 풀지 않는다. 검색 해제는 ✕로만 한다 (MVP-S01·S02)
  it('빈칸이나 공백뿐인 칸에서 Enter를 누르면 아무것도 보내지 않는다', async () => {
    for (const modelValue of ['', '  ']) {
      const w = setup({ modelValue })
      await w.get('input').trigger('keydown', { key: 'Enter' })
      expect(w.emitted('submit')).toBeUndefined()
      expect(w.emitted('select')).toBeUndefined()
      w.unmount()
    }
  })
})

// 검색창 예시 (MVP-L10 보충: 검색창 예시). 예시를 받으면 placeholder로 돌리고, 빈 입력 드롭다운에 목록으로 보여 준다
describe('BaseSearchInput 검색창 예시 (MVP-L10)', () => {
  const EXAMPLES = ['테스트 예시 하나', '테스트 예시 둘', '테스트 예시 셋']
  const reduceMotion = (matches: boolean) =>
    vi.stubGlobal('matchMedia', (query: string) => ({ matches, media: query }))
  const withExamples = (props: Partial<Props> = {}) =>
    setup({ modelValue: '', suggestions: [], hasMore: false, examples: EXAMPLES, ...props })
  const placeholder = (w: ReturnType<typeof setup>) => w.get('input').attributes('placeholder')

  beforeEach(() => {
    vi.useFakeTimers()
    reduceMotion(false)
  })
  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('placeholder에 예시를 "예: …"로 보여 주고 4초마다 다음 예시로 바꾼다', async () => {
    const w = withExamples()
    expect(placeholder(w)).toBe('예: 테스트 예시 하나')
    await vi.advanceTimersByTimeAsync(3999)
    expect(placeholder(w)).toBe('예: 테스트 예시 하나')
    await vi.advanceTimersByTimeAsync(1)
    expect(placeholder(w)).toBe('예: 테스트 예시 둘')
    await vi.advanceTimersByTimeAsync(8000)
    expect(placeholder(w)).toBe('예: 테스트 예시 하나')
  })

  it('포커스가 있으면 예시를 돌리지 않고, 포커스가 빠지면 다시 돌린다', async () => {
    const w = withExamples()
    await w.get('input').trigger('focus')
    await vi.advanceTimersByTimeAsync(12000)
    expect(placeholder(w)).toBe('예: 테스트 예시 하나')
    await w.get('input').trigger('blur')
    await vi.advanceTimersByTimeAsync(4000)
    expect(placeholder(w)).toBe('예: 테스트 예시 둘')
  })

  it('글자가 있으면 예시를 돌리지 않는다', async () => {
    const w = withExamples({ modelValue: '미국' })
    await vi.advanceTimersByTimeAsync(12000)
    expect(placeholder(w)).toBe('예: 테스트 예시 하나')
  })

  it('prefers-reduced-motion이면 첫 예시로 고정한다', async () => {
    reduceMotion(true)
    const w = withExamples()
    await vi.advanceTimersByTimeAsync(12000)
    expect(placeholder(w)).toBe('예: 테스트 예시 하나')
  })

  it('예시가 바뀌어도 aria-label은 그대로다', async () => {
    const w = withExamples({ label: '테스트 검색' } as Partial<Props>)
    await vi.advanceTimersByTimeAsync(4000)
    expect(placeholder(w)).toBe('예: 테스트 예시 둘')
    expect(w.get('input').attributes('aria-label')).toBe('테스트 검색')
  })

  it('예시가 없으면 placeholder를 그대로 쓰고 빈 입력 드롭다운을 열지 않는다', async () => {
    const w = setup({ modelValue: '' })
    expect(placeholder(w)).toBe('ETF 이름이나 종목코드')
    await w.get('input').trigger('focus')
    expect(w.find('[role="listbox"]').exists()).toBe(false)
  })

  it('빈 입력에 포커스하면 제목과 예시 목록을 보여 준다', async () => {
    const w = withExamples({ examplesTitle: '테스트 예시 제목' })
    await w.get('input').trigger('focus')
    expect(w.get('input').attributes('aria-expanded')).toBe('true')
    expect(w.text()).toContain('테스트 예시 제목')
    expect(w.findAll('[role="option"]').map((o) => o.text())).toEqual(EXAMPLES)
    expect(w.text()).not.toContain('검색 결과가 없어요')
  })

  it('예시를 누르면 그 문장으로 submit을 보낸다', async () => {
    const w = withExamples()
    await w.get('input').trigger('focus')
    await w.findAll('[role="option"]')[1]!.trigger('mousedown')
    expect(w.emitted('submit')).toEqual([['테스트 예시 둘']])
    expect(w.emitted('select')).toBeUndefined()
  })

  // 같은 검색어로 이미 검색 중이면 주소가 바뀌지 않으므로, 조회할 검색어도 칸의 글자와 맞춰 둔다
  it('예시를 누르면 칸과 조회할 검색어를 그 문장으로 바꾼다', async () => {
    const w = withExamples()
    await w.get('input').trigger('focus')
    await w.findAll('[role="option"]')[1]!.trigger('mousedown')
    expect(w.emitted('update:modelValue')?.at(-1)).toEqual(['테스트 예시 둘'])
    expect(w.emitted('term')?.at(-1)).toEqual(['테스트 예시 둘'])
  })

  it('움직임 줄이기 설정을 켜면 돌리던 예시를 멈추고 첫 예시로 되돌린다', async () => {
    const listeners: ((e: { matches: boolean }) => void)[] = []
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: false,
      media: query,
      addEventListener: (_: string, fn: (e: { matches: boolean }) => void) => listeners.push(fn),
      removeEventListener: () => {},
    }))
    const w = withExamples()
    await vi.advanceTimersByTimeAsync(4000)
    expect(placeholder(w)).toBe('예: 테스트 예시 둘')
    listeners.forEach((fn) => fn({ matches: true }))
    await vi.advanceTimersByTimeAsync(0)
    expect(placeholder(w)).toBe('예: 테스트 예시 하나')
    await vi.advanceTimersByTimeAsync(8000)
    expect(placeholder(w)).toBe('예: 테스트 예시 하나')
  })

  it('↓로 예시를 고르고 Enter를 누르면 그 문장으로 submit을 보낸다', async () => {
    const w = withExamples()
    const input = w.get('input')
    await input.trigger('focus')
    await input.trigger('keydown', { key: 'ArrowDown' })
    await input.trigger('keydown', { key: 'Enter' })
    expect(w.emitted('submit')).toEqual([['테스트 예시 하나']])
  })

  it('예시를 고르지 않고 빈 입력에서 Enter를 누르면 아무것도 보내지 않는다', async () => {
    const w = withExamples()
    await w.get('input').trigger('focus')
    await w.get('input').trigger('keydown', { key: 'Enter' })
    expect(w.emitted('submit')).toBeUndefined()
  })

  it('결과 없음 문구를 바꿀 수 있다', async () => {
    const w = setup({ suggestions: [], hasMore: false, emptyTitle: '테스트 안내', emptyHint: '' })
    await w.get('input').trigger('focus')
    expect(w.text()).toContain('테스트 안내')
    expect(w.text()).not.toContain('검색 결과가 없어요')
    expect(w.text()).not.toContain('종목명이나 종목코드 6자리로 찾아보세요')
  })

  it('막혀 있으면 입력할 수 없고 드롭다운을 열지 않는다 (CMP-01 비교가 찼을 때)', async () => {
    const w = setup({ disabled: true })
    const input = w.get('input')
    expect(input.attributes('disabled')).toBeDefined()
    await input.trigger('focus')
    expect(w.find('[role="listbox"]').exists()).toBe(false)
  })
})
