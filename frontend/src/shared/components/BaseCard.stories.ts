import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseBadge from './BaseBadge.vue'
import BaseCard from './BaseCard.vue'
import BaseChangeRate from './BaseChangeRate.vue'
import BaseRiskGauge from './BaseRiskGauge.vue'

const meta = {
  title: '공통/BaseCard',
  component: BaseCard,
  parameters: {
    docs: {
      description: {
        component:
          'white는 정보 묶음, etf는 ETF를 대표해서 보여줄 때만(추천 카드 머리, 상세 대표 카드, 결과 추천 후보). 눌러서 이동하면 isInteractive. 네이비 카드를 정보 표 대신 쓰지 않는다.',
      },
    },
  },
  globals: { backgrounds: { value: 'page' } },
} satisfies Meta<typeof BaseCard>

export default meta
type Story = StoryObj<typeof meta>

export const White: Story = {
  name: '흰 카드',
  render: () => ({
    components: { BaseCard, BaseChangeRate, BaseRiskGauge, BaseBadge },
    template: `<BaseCard is-interactive class="max-w-xs">
      <div class="flex items-center gap-2"><b class="text-18 font-extrabold tracking-tight">테스트ETF 미국대표</b><BaseBadge>레버리지</BaseBadge></div>
      <p class="mt-1 font-mono text-12 text-ink-mute">000000</p>
      <div class="mt-4 grid gap-2 text-14">
        <div class="flex justify-between"><span class="text-ink-sub">등락률</span><BaseChangeRate :rate="0.0123" /></div>
        <div class="flex justify-between"><span class="text-ink-sub">위험 수준</span><BaseRiskGauge :risk-level="3" /></div>
      </div>
    </BaseCard>`,
  }),
}

export const Etf: Story = {
  name: '네이비 ETF 카드',
  render: () => ({
    components: { BaseCard },
    template: `<BaseCard variant="etf" class="max-w-xs">
      <p class="font-mono text-12 text-card-sub">000000</p>
      <b class="mt-12 block text-18 font-extrabold">테스트ETF 미국대표</b>
      <p class="text-13 text-card-sub">미국 대형주 500개 종목</p>
    </BaseCard>`,
  }),
}
