import type { Meta, StoryObj } from '@storybook/vue3-vite'

import AppAccountMenu from './AppAccountMenu.vue'

const meta = {
  title: '공통/AppAccountMenu',
  component: AppAccountMenu,
  args: {
    nickname: '느긋한탐험가',
    items: [
      { label: '내 정보', to: '/me' },
      { label: '관심 ETF', to: '/interest-etfs' },
    ],
  },
  render: (args) => ({
    components: { AppAccountMenu },
    setup: () => ({ args }),
    template: '<div class="flex justify-end pb-40"><AppAccountMenu v-bind="args" /></div>',
  }),
  parameters: {
    docs: {
      description: {
        component:
          '로그인한 헤더의 닉네임 메뉴. AppHeader의 account 슬롯에 넣는다. items는 로그아웃 위에 놓을 링크(지금은 "내 정보"·"관심 ETF", MVP-A05·W04). 로그아웃을 누르면 logout만 보내고, API 호출은 auth 도메인이 한다. ↓로 열고 ↑↓로 옮기고 Esc나 바깥 클릭으로 닫는다.',
      },
    },
  },
} satisfies Meta<typeof AppAccountMenu>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = { name: '기본' }
