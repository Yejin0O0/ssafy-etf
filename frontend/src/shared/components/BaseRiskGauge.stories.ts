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
          '위험 수준을 6칸 게이지와 라벨로 보여준다(MVP-D05). 1단계가 가장 위험하다(칠한 칸 = 7 − 단계). 주황 한 가지 색의 진하기, 빈 칸은 회색, 숫자는 보여주지 않는다. variant short(기본, 카드용)는 "변동 ■■■□□□ 보통" + ⓘ, full(상세용)은 "가격 변동 보통 · 서비스 산출 기준" + 설명 한 줄(description으로 산출 방식별 문장을 넘기고, 없으면 기본 설명), 시세 이력이 짧으면 isFallback으로 "대체 기준". 위험 수준이 없으면 칸 대신 결측 표시(missingReason이 CHECKING이면 확인 중 문구, 없으면 -와 "데이터 미확인"). 기준: GLOSSARY "위험 수준", docs/design/risk-level.md',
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

export const FullAllLevels: Story = {
  name: '전체 형 · 1~6단계',
  render: () => ({
    components: { BaseRiskGauge },
    template: `<div class="grid gap-6">
      <BaseRiskGauge v-for="n in 6" :key="n" :risk-level="n" variant="full" />
    </div>`,
  }),
}

export const FullStandard: Story = {
  name: '전체 형 · 산출 방식 STANDARD (주간 수익률 156개)',
  args: {
    riskLevel: 3,
    variant: 'full',
    description: '최근 3년 동안 가격이 오르내린 폭을 바탕으로 계산했어요.',
  },
}

export const FullFallback: Story = {
  name: '전체 형 · 대체 기준',
  args: { riskLevel: 2, variant: 'full', isFallback: true },
}

export const FullShortHistory: Story = {
  name: '전체 형 · 산출 방식 SHORT_HISTORY (52~155개) + 대체 기준',
  args: {
    riskLevel: 2,
    variant: 'full',
    isFallback: true,
    description: '확보된 기간의 가격 변동을 바탕으로 계산했어요.',
  },
}

export const FullAssetClass: Story = {
  name: '전체 형 · 산출 방식 ASSET_CLASS (52개 미만) + 대체 기준',
  args: {
    riskLevel: 1,
    variant: 'full',
    isFallback: true,
    description: '가격 이력이 짧아 ETF의 자산 유형 등을 바탕으로 표시했어요.',
  },
}

export const Checking: Story = {
  name: '확인 중 (결측 사유 CHECKING)',
  args: { riskLevel: null, missingReason: 'CHECKING' },
}

export const FullChecking: Story = {
  name: '전체 형 · 확인 중 (결측 사유 CHECKING)',
  args: { riskLevel: null, variant: 'full', missingReason: 'CHECKING' },
}

export const Missing: Story = {
  name: '미확인 (사유 없음)',
  args: { riskLevel: null },
}

export const FullMissing: Story = {
  name: '전체 형 · 미확인 (사유 없음)',
  args: { riskLevel: null, variant: 'full' },
}
