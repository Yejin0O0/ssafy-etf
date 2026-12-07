import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseSkeleton from './BaseSkeleton.vue'

describe('BaseSkeleton (로딩 상태)', () => {
  it('화면 읽기 프로그램에는 숨긴다', () => {
    expect(mount(BaseSkeleton).attributes('aria-hidden')).toBe('true')
  })

  it('기본은 글자 한 줄 모양이다', () => {
    const w = mount(BaseSkeleton)
    expect(w.findAll('[data-bone]')).toHaveLength(1)
  })

  it('lines만큼 줄을 그리고 마지막 줄은 짧게 그린다', () => {
    const bones = mount(BaseSkeleton, { props: { lines: 3 } }).findAll('[data-bone]')
    expect(bones).toHaveLength(3)
    expect(bones[2]!.classes()).toContain('w-3/5')
    expect(bones[0]!.classes()).toContain('w-full')
  })

  it('block·circle 모양을 고를 수 있다', () => {
    expect(
      mount(BaseSkeleton, { props: { shape: 'block' } })
        .get('[data-bone]')
        .classes(),
    ).toContain('rounded-xl')
    expect(
      mount(BaseSkeleton, { props: { shape: 'circle' } })
        .get('[data-bone]')
        .classes(),
    ).toContain('rounded-full')
  })

  it('반짝임은 움직임 줄이기 설정에서 끈다', () => {
    const c = mount(BaseSkeleton).get('[data-bone]').classes()
    expect(c).toEqual(
      expect.arrayContaining(['animate-pulse', 'motion-reduce:animate-none', 'bg-sunken']),
    )
  })

  it('block 높이는 부모가 class로 정한다 (기본 높이와 겹치지 않는다)', () => {
    const c = mount(BaseSkeleton, { props: { shape: 'block' }, attrs: { class: 'h-20' } }).classes()
    expect(c).toContain('h-20')
    expect(c.filter((x) => x.startsWith('h-'))).toEqual(['h-20'])
  })
})
