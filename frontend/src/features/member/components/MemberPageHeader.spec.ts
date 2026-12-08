import { mount as baseMount, RouterLinkStub } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import MemberPageHeader from './MemberPageHeader.vue'

// 팔로워·팔로잉 수는 목록 링크다(MVP-C19). 라우터 없이 링크 대상만 본다.
type HeaderProps = InstanceType<typeof MemberPageHeader>['$props']
const mount = (component: typeof MemberPageHeader, options: { props: HeaderProps }) =>
  baseMount(component, { ...options, global: { stubs: { RouterLink: RouterLinkStub } } })

const member = {
  memberId: 2,
  nickname: '테스트회원',
  profileType: null,
  followerCount: 3,
  followingCount: 4,
  following: null,
}

describe('회원 페이지 상단', () => {
  it('결과가 없으면 peek 캐릭터와 툴팁을 표시한다', () => {
    const wrapper = mount(MemberPageHeader, {
      props: { member, isLoggedIn: false, pending: false, failed: false },
    })
    expect(wrapper.text()).toContain('테스트회원')
    expect(wrapper.text()).toContain('아직 투자 스타일을 몰라요')
    expect(wrapper.find('img').attributes('src')).toContain('peek-line')
    expect(wrapper.text()).toContain('팔로워 3')
    expect(wrapper.text()).toContain('팔로잉 4')
  })

  it('본인 페이지에서는 팔로우 버튼을 숨긴다', () => {
    const wrapper = mount(MemberPageHeader, {
      props: { member, isLoggedIn: true, pending: false, failed: false },
    })
    expect(wrapper.find('button').exists()).toBe(false)
  })

  it('요청 중에는 기존 버튼과 수를 유지하고 중복 클릭을 막는다', async () => {
    const wrapper = mount(MemberPageHeader, {
      props: {
        member: { ...member, following: false },
        isLoggedIn: true,
        pending: true,
        failed: false,
      },
    })
    expect(wrapper.find('button').attributes('disabled')).toBeDefined()
    expect(wrapper.find('button').text()).toBe('팔로우')
    expect(wrapper.text()).toContain('팔로워 3')
    await wrapper.find('button').trigger('click')
    expect(wrapper.emitted('follow')).toBeUndefined()
  })

  it('실패하면 상태를 유지하고 재시도 문구를 표시한다', () => {
    const wrapper = mount(MemberPageHeader, {
      props: {
        member: { ...member, following: true },
        isLoggedIn: true,
        pending: false,
        failed: true,
      },
    })
    expect(wrapper.find('button').text()).toBe('팔로잉')
    expect(wrapper.text()).toContain('팔로워 3')
    expect(wrapper.get('[role="alert"]').text()).toBe('잠시 후 다시 시도해 주세요')
  })

  it('팔로워 수는 팔로워 목록, 팔로잉 수는 팔로잉 목록으로 가는 링크다', () => {
    const wrapper = mount(MemberPageHeader, {
      props: { member, isLoggedIn: false, pending: false, failed: false },
    })
    const links = wrapper.findAllComponents(RouterLinkStub)
    expect(links.map((link) => [link.text(), link.props('to')])).toEqual([
      ['팔로워 3', '/members/2/followers'],
      ['팔로잉 4', '/members/2/following'],
    ])
  })

  it('비회원도 팔로우를 누를 수 있고 상위 화면에 로그인을 요청한다', async () => {
    const wrapper = mount(MemberPageHeader, {
      props: { member, isLoggedIn: false, pending: false, failed: false },
    })
    await wrapper.find('button').trigger('click')
    expect(wrapper.emitted('follow')).toHaveLength(1)
  })
})
