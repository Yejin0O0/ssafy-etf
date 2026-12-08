import { mount, RouterLinkStub } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import FollowMemberList from './FollowMemberList.vue'

const page = { number: 0, size: 20, hasNext: false, totalCount: 2 }
const data = {
  items: [
    { memberId: 7, nickname: '테스트회원', profileType: null },
    { memberId: 5, nickname: '테스트회원2', profileType: 'S-M-I' },
  ],
  page,
}
const render = (props: Partial<InstanceType<typeof FollowMemberList>['$props']>) =>
  mount(FollowMemberList, {
    props: { data, isPending: false, isError: false, kind: 'followers', ...props },
    global: { stubs: { RouterLink: RouterLinkStub } },
  })

describe('팔로워·팔로잉 목록', () => {
  it('행은 닉네임과 작성자 캐릭터를 보여주고 누르면 그 회원 페이지로 간다', () => {
    const wrapper = render({})
    const links = wrapper.findAllComponents(RouterLinkStub)
    expect(links.map((link) => link.props('to'))).toEqual(['/members/7', '/members/5'])
    expect(links[0]!.text()).toContain('테스트회원')
    expect(links[0]!.find('img').attributes('src')).toContain('peek-line')
    expect(links[1]!.find('img').attributes('alt')).toBe('작성자 캐릭터')
  })

  it('행에 팔로우 버튼이 없다', () => {
    expect(render({}).find('button').exists()).toBe(false)
  })

  it('팔로워가 없으면 아직 팔로워가 없어요를 보여준다', () => {
    const empty = { items: [], page: { ...page, totalCount: 0 } }
    expect(render({ data: empty }).text()).toContain('아직 팔로워가 없어요')
  })

  it('팔로잉이 없으면 아직 팔로우한 회원이 없어요를 보여준다', () => {
    const empty = { items: [], page: { ...page, totalCount: 0 } }
    expect(render({ data: empty, kind: 'following' }).text()).toContain(
      '아직 팔로우한 회원이 없어요',
    )
  })
})
