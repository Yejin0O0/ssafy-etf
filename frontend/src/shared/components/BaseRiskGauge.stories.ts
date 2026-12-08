import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseRiskGauge from './BaseRiskGauge.vue'

const meta = {
  title: '공통/BaseRiskGauge',
  component: BaseRiskGauge,
  args: { riskLevel: 4 },
  argTypes: {
    riskLevel: { control: { type: 'range', min: 1, max: 6, step: 1 } },
    variant: { control: 'inline-radio', options: ['short', 'full'] },
  },
  // ⓘ 툴팁이 위로 뜨므로 공간을 둔다
  decorators: [() => ({ template: '<div class="pt-24"><story /></div>' })],
  parameters: {
    docs: {
      description: {
        component:
          '위험 수준을 6칸 게이지와 라벨로 보여준다(MVP-D05). 1단계가 가장 위험하다(칠한 칸 = 7 − 단계). 주황 한 가지 색의 진하기, 빈 칸은 회색, 숫자는 보여주지 않는다. variant short(기본, 카드용)는 "변동 ■■■□□□ 보통" + ⓘ, full(상세용)은 "가격 변동 보통 · 서비스 산출 기준" + 설명 한 줄, 시세 이력이 짧으면 isFallback으로 "대체 기준". 기준: GLOSSARY "위험 수준", docs/design/risk-level.md',
      },
    },
  },
} satisfies Meta<typeof BaseRiskGauge>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = { name: '4단계 (보통)' }

export const AllLevels: Story = {
  name: '1~6단계',
  render: () => ({
    components: { BaseRiskGauge },
    template: `<div class="grid gap-3">
      <BaseRiskGauge v-for="n in 6" :key="n" :risk-level="n" />
      <BaseRiskGauge :risk-level="null" />
    </div>`,
  }),
}

export const Full: Story = {
  name: '전체 형 (상세용)',
  args: { riskLevel: 3, variant: 'full' },
}

export const FullFallback: Story = {
  name: '전체 형 · 대체 기준',
  args: { riskLevel: 2, variant: 'full', isFallback: true },
}

export const Checking: Story = {
  name: '확인 중 (결측 사유 CHECKING)',
  args: { riskLevel: null, missingReason: 'CHECKING' },
}
