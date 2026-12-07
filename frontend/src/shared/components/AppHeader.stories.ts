import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import AppAccountMenu from './AppAccountMenu.vue'
import AppHeader from './AppHeader.vue'
import BaseButton from './BaseButton.vue'
import BaseSearchInput from './BaseSearchInput.vue'

const nav = [
  { to: '/etfs', label: 'ETF 둘러보기' },
  { to: '/test', label: '투자 스타일 테스트' },
]

const meta = {
  title: '공통/AppHeader',
  component: AppHeader,
  parameters: {
    layout: 'fullscreen',
    docs: {
      description: {
        component:
          '모든 페이지의 헤더 껍데기. 로고(메인으로)와 메뉴(nav)를 그리고, 검색칸은 search 슬롯, 로그인 버튼·닉네임 메뉴는 account 슬롯에 각 도메인이 넣는다. 로그인 후 시작 화면 복귀(MVP-A03)는 auth 쪽이 account 슬롯 안에서 처리한다. 900px 이하에서는 검색칸과 메뉴가 아래 줄로 내려간다.',
      },
    },
  },
} satisfies Meta<typeof AppHeader>

export default meta
type Story = StoryObj<typeof meta>

export const Guest: Story = {
  name: '비회원',
  args: { nav },
  render: (args) => ({
    components: { AppHeader, BaseButton, BaseSearchInput },
    setup: () => ({ args, q: ref('') }),
    template: `<AppHeader v-bind="args">
      <template #search><BaseSearchInput v-model="q" :suggestions="[]" /></template>
      <template #account><BaseButton variant="secondary" size="sm">로그인</BaseButton></template>
    </AppHeader>`,
  }),
}

export const Member: Story = {
  name: '회원 (로그인함)',
  args: { nav },
  render: (args) => ({
    components: { AppHeader, AppAccountMenu, BaseSearchInput },
    setup: () => ({ args, q: ref(''), items: [{ label: '내 정보', to: '/me' }] }),
    template: `<div class="pb-40"><AppHeader v-bind="args">
      <template #search><BaseSearchInput v-model="q" :suggestions="[]" /></template>
      <template #account><AppAccountMenu nickname="느긋한탐험가" :items="items" @logout="() => {}" /></template>
    </AppHeader></div>`,
  }),
}
