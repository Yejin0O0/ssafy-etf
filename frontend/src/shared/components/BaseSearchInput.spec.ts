import { describe, expect, it } from 'vitest'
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
