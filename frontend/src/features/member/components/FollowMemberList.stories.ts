import type { Meta, StoryObj } from '@storybook/vue3-vite'
import FollowMemberList from './FollowMemberList.vue'

const page = { number: 0, size: 20, hasNext: false, totalCount: 2 }

const meta = {
  title: '회원/팔로워·팔로잉 목록',
  component: FollowMemberList,
  args: {
    data: {
      items: [
        { memberId: 7, nickname: '테스트회원', profileType: null },
        { memberId: 5, nickname: '테스트회원2', profileType: 'S-M-I' },
      ],
      page,
    },
    isPending: false,
    isError: false,
    kind: 'followers',
  },
} satisfies Meta<typeof FollowMemberList>
export default meta
type Story = StoryObj<typeof meta>
export const Followers: Story = { name: '팔로워 목록' }
export const EmptyFollowers: Story = {
  name: '팔로워 없음',
  args: { data: { items: [], page: { ...page, totalCount: 0 } } },
}
export const EmptyFollowing: Story = {
  name: '팔로잉 없음',
  args: { kind: 'following', data: { items: [], page: { ...page, totalCount: 0 } } },
}
export const Loading: Story = { name: '불러오는 중', args: { isPending: true } }
export const Failed: Story = { name: '불러오기 실패', args: { isError: true } }
