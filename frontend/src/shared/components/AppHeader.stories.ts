import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import AppAccountMenu from './AppAccountMenu.vue'
import AppHeader from './AppHeader.vue'
import BaseButton from './BaseButton.vue'
import BaseSearchInput from './BaseSearchInput.vue'

const meta = {
  title: '공통/AppHeader',
  component: AppHeader,
  parameters: {
    layout: 'fullscreen',
    docs: {
      description: {
        component:
          '전역 헤더 껍데기 (MVP-H03·CMP-01). 로고(랜딩 `/`으로)와 고정 메뉴 4개(투자 스타일 테스트·ETF 둘러보기·ETF 비교·커뮤니티)를 그리고, 맨 앞 투자 스타일 테스트는 accent 점과 굵은 글자로 강조하며, 현재 경로에 맞는 메뉴에 aria-current="page"를 붙인다(`/etf/*`는 ETF 둘러보기, `/compare*`는 ETF 비교). 검색칸은 search 슬롯, 로그인 버튼·닉네임 메뉴는 account 슬롯이며 화면에서는 AppLayout이 채운다. 900px 이하에서는 검색칸과 메뉴가 아래 줄로 내려간다. 데스크톱에서 한 줄이 모자라면 검색칸이 줄어들고 메뉴 4개는 줄어들지 않는다.',
      },
    },
  },
} satisfies Meta<typeof AppHeader>

export default meta
type Story = StoryObj<typeof meta>

export const Guest: Story = {
  name: '비회원',
  render: () => ({
    components: { AppHeader, BaseButton, BaseSearchInput },
    setup: () => ({ q: ref('') }),
    template: `<AppHeader>
      <template #search><BaseSearchInput v-model="q" :suggestions="[]" /></template>
      <template #account><BaseButton variant="secondary" size="sm">로그인</BaseButton></template>
    </AppHeader>`,
  }),
}

export const Member: Story = {
  name: '회원 (로그인함)',
  render: () => ({
    components: { AppHeader, AppAccountMenu, BaseSearchInput },
    setup: () => ({ q: ref(''), items: [{ label: '내 정보', to: '/me' }] }),
    template: `<div class="pb-40"><AppHeader>
      <template #search><BaseSearchInput v-model="q" :suggestions="[]" /></template>
      <template #account><AppAccountMenu nickname="느긋한탐험가" :items="items" @logout="() => {}" /></template>
    </AppHeader></div>`,
  }),
}
