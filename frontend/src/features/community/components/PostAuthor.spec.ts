import { describe, expect, it } from 'vitest'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import PostAuthor from './PostAuthor.vue'

const mountAuthor = (props: {
  memberId: number | null | undefined
  nickname: string | null | undefined
  characterType: string | null | undefined
}) => mount(PostAuthor, { props, global: { stubs: { RouterLink: RouterLinkStub } } })

describe('PostAuthor 작성자 표시', () => {
  it('닉네임과 캐릭터를 함께 그 회원의 회원 페이지 링크로 감싼다', () => {
    const w = mountAuthor({ memberId: 7, nickname: '닉네임', characterType: 'S-M-I' })
    const link = w.getComponent(RouterLinkStub)
    expect(link.props('to')).toBe('/members/7')
    expect(link.text()).toContain('닉네임')
    expect(link.find('img').exists()).toBe(true)
  })

  it('캐릭터에 유형 이름 툴팁이 그대로 있다', () => {
    const w = mountAuthor({ memberId: 7, nickname: '닉네임', characterType: 'S-M-I' })
    expect(w.get('img').attributes('title')).toBe('차곡차곡 수집가')
  })

  it('결과가 없는 회원도 회원 페이지 링크이고 툴팁은 "아직 투자 스타일을 몰라요"다', () => {
    const w = mountAuthor({ memberId: 7, nickname: '닉네임', characterType: null })
    expect(w.getComponent(RouterLinkStub).props('to')).toBe('/members/7')
    expect(w.get('img').attributes('title')).toBe('아직 투자 스타일을 몰라요')
  })

  it("탈퇴한 회원은 '탈퇴한 회원'과 빈 회색 원을 보여주고 링크가 아니다", () => {
    const w = mountAuthor({ memberId: null, nickname: null, characterType: null })
    expect(w.findComponent(RouterLinkStub).exists()).toBe(false)
    expect(w.find('a').exists()).toBe(false)
    expect(w.text()).toContain('탈퇴한 회원')
    expect(w.find('[data-testid="withdrawn-avatar"]').exists()).toBe(true)
    expect(w.find('img').exists()).toBe(false)
  })

  it('회원 ID가 빠진 응답이면 닉네임과 캐릭터를 링크 없이 보여준다', () => {
    const w = mountAuthor({ memberId: undefined, nickname: '닉네임', characterType: null })
    expect(w.find('a').exists()).toBe(false)
    expect(w.text()).toContain('닉네임')
    expect(w.text()).not.toContain('탈퇴한 회원')
    expect(w.find('img').exists()).toBe(true)
  })

  it('실제 라우터에서도 회원 페이지 주소로 가는 링크가 된다', async () => {
    const Blank = { template: '<div />' }
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', component: Blank },
        { path: '/members/:memberId', component: Blank },
      ],
    })
    const w = mount(PostAuthor, {
      props: { memberId: 7, nickname: '닉네임', characterType: null },
      global: { plugins: [router] },
    })
    await flushPromises()
    expect(w.get('a').attributes('href')).toBe('/members/7')
  })
})
