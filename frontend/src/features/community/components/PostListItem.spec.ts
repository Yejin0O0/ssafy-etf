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
  authorMemberId: 7,
  authorNickname: '닉네임',
  characterType: null,
}

const opts = (post: Partial<PostSummaryItem>) => ({
  props: { post: { ...basePost, ...post } },
  global: { stubs: { RouterLink: RouterLinkStub } },
})

describe('PostListItem 작성자 아이콘', () => {
  it('탈퇴한 회원(authorNickname null)은 img를 그리지 않는다', () => {
    const w = mount(PostListItem, opts({ authorMemberId: null, authorNickname: null }))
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

describe('PostListItem 회원 페이지 진입점', () => {
  const links = (w: ReturnType<typeof mount>) =>
    w.findAllComponents(RouterLinkStub).map((link) => link.props('to'))

  it('작성자 닉네임·캐릭터는 회원 페이지로, 글은 글 상세로 가는 따로 된 링크다', () => {
    const w = mount(PostListItem, opts({}))
    expect(links(w)).toEqual(['/community/1', '/members/7'])
    const author = w.findAllComponents(RouterLinkStub)[1]!
    expect(author.text()).toContain('닉네임')
    expect(author.find('img').exists()).toBe(true)
  })

  it('작성자 링크는 글 링크 안에 들어가지 않는다', () => {
    const w = mount(PostListItem, opts({}))
    expect(w.find('a a').exists()).toBe(false)
  })

  it("탈퇴한 회원의 '탈퇴한 회원'과 빈 회색 원은 링크가 아니다", () => {
    const w = mount(PostListItem, opts({ authorMemberId: null, authorNickname: null }))
    expect(links(w)).toEqual(['/community/1'])
    expect(w.text()).toContain('탈퇴한 회원')
  })

  it('탈퇴한 회원 표시는 행을 덮는 글 링크 위로 올라오지 않아 눌러도 글 상세로 간다', () => {
    const w = mount(PostListItem, opts({ authorMemberId: null, authorNickname: null }))
    // 위로 올라오는(relative) 것은 행(li) 자체뿐이다
    expect(w.findAll('.relative').map((el) => el.element.tagName)).toEqual(['LI'])
  })
})

describe('PostListItem 팔로우 버튼 (MVP-C18)', () => {
  it('목록 행에는 작성자 팔로우 버튼을 두지 않는다', () => {
    const w = mount(PostListItem, opts({}))
    expect(w.findAll('button').some((b) => ['팔로우', '팔로잉'].includes(b.text()))).toBe(false)
    expect(w.text()).not.toMatch(/팔로우|팔로잉/)
  })
})
