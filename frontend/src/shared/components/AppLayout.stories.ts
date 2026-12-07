import type { Meta, StoryObj } from '@storybook/vue3-vite'

import NotFoundPage from '@/pages/NotFoundPage.vue'

import AppLayout from './AppLayout.vue'
import BaseButton from './BaseButton.vue'
import BaseSectionTitle from './BaseSectionTitle.vue'
import BaseSkeleton from './BaseSkeleton.vue'

const nav = [
  { to: '/etfs', label: 'ETF 둘러보기' },
  { to: '/test', label: '투자 스타일 테스트' },
]

const meta = {
  title: '공통/AppLayout',
  component: AppLayout,
  parameters: {
    layout: 'fullscreen',
    docs: {
      description: {
        component:
          '페이지 틀. 맨 앞 "본문으로 건너뛰기"(Tab 한 번에 보임), AppHeader, 폭이 정해진 main. 정보 화면(둘러보기·상세·커뮤니티)은 tone="page", 테스트·결과·로그인은 기본(흰 바탕).',
      },
    },
  },
} satisfies Meta<typeof AppLayout>

export default meta
type Story = StoryObj<typeof meta>

export const InfoPage: Story = {
  name: '정보 화면 (tone=page)',
  args: { nav, tone: 'page' },
  render: (args) => ({
    components: { AppLayout, BaseButton, BaseSectionTitle, BaseSkeleton },
    setup: () => ({ args }),
    template: `<AppLayout v-bind="args">
      <template #account><BaseButton variant="secondary" size="sm">로그인</BaseButton></template>
      <BaseSectionTitle title="ETF 둘러보기" description="순자산이 큰 순서예요." />
      <div class="mt-4 grid gap-3" aria-busy="true"><BaseSkeleton :lines="3" /><BaseSkeleton shape="block" class="h-40" /></div>
    </AppLayout>`,
  }),
}

export const NotFound: Story = {
  name: '없는 페이지',
  args: { nav },
  render: (args) => ({
    components: { AppLayout, BaseButton, NotFoundPage },
    setup: () => ({ args }),
    template: `<AppLayout v-bind="args">
      <template #account><BaseButton variant="secondary" size="sm">로그인</BaseButton></template>
      <NotFoundPage />
    </AppLayout>`,
  }),
}
