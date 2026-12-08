import type { Meta, StoryObj } from '@storybook/vue3-vite'
import MemberPageHeader from './MemberPageHeader.vue'

const meta = {
  title: '회원/회원 페이지 상단',
  component: MemberPageHeader,
  args: {
    member: {
      memberId: 2,
      nickname: '테스트회원',
      profileType: null,
      followerCount: 3,
      followingCount: 4,
      following: null,
    },
    isLoggedIn: false,
    pending: false,
    failed: false,
  },
} satisfies Meta<typeof MemberPageHeader>
export default meta
type Story = StoryObj<typeof meta>
export const Guest: Story = { name: '비회원' }
export const Member: Story = {
  name: '다른 회원',
  args: {
    isLoggedIn: true,
    member: { ...meta.args.member, following: false, profileType: 'S-M-I' },
  },
}
export const Owner: Story = { name: '본인', args: { isLoggedIn: true } }
export const Following: Story = {
  name: '팔로잉 중',
  args: { isLoggedIn: true, member: { ...meta.args.member, following: true } },
}
export const Pending: Story = { name: '요청 중', args: { ...Member.args, pending: true } }
export const Failed: Story = { name: '실패', args: { ...Member.args, failed: true } }
