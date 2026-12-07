import { describe, expect, it } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'
import PostListItem from './PostListItem.vue'
import type { PostSummaryItem } from '../api/communityApi'
import peekLine from '@/assets/characters/peek-line.webp'

const basePost: PostSummaryItem = {
  id: 1,
  title: '테스트 글',
  commentCount: 2,
  createdAt: '2026-01-01T00:00:00Z',
  authorNickname: '닉네임',
  characterType: null,
}

const opts = (post: Partial<PostSummaryItem>) => ({
  props: { post: { ...basePost, ...post } },
  global: { stubs: { RouterLink: RouterLinkStub } },
})

describe('PostListItem 작성자 아이콘', () => {
  it('탈퇴한 회원(authorNickname null)은 img를 그리지 않는다', () => {
    const w = mount(PostListItem, opts({ authorNickname: null }))
    expect(w.find('img').exists()).toBe(false)
  })

  it('결과 없음(characterType null)은 peek 이미지를 보여준다', () => {
    const w = mount(PostListItem, opts({ characterType: null }))
    expect(w.get('img').attributes('src')).toBe(peekLine)
  })

  it('결과 없음(characterType null)은 "아직 투자 스타일을 몰라요" 툴팁을 보여준다', () => {
    const w = mount(PostListItem, opts({ characterType: null }))
    expect(w.get('img').attributes('title')).toBe('아직 투자 스타일을 몰라요')
  })

  it('유형 코드가 있으면 peek가 아닌 이미지를 보여준다', () => {
    const w = mount(PostListItem, opts({ characterType: 'S-M-I' }))
    expect(w.get('img').attributes('src')).not.toBe(peekLine)
  })

  it('유형 코드가 있으면 유형 이름 툴팁을 보여준다', () => {
    const w = mount(PostListItem, opts({ characterType: 'S-M-I' }))
    expect(w.get('img').attributes('title')).toBe('차곡차곡 수집가')
  })
})
