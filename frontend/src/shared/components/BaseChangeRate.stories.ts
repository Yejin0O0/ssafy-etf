import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseChangeRate from './BaseChangeRate.vue'

const meta = {
  title: '공통/BaseChangeRate',
  component: BaseChangeRate,
  args: { rate: 0.0123, baseDate: '2026-12-04' },
  parameters: {
    docs: {
      description: {
        component:
          '등락률(종가 스냅샷 기준)을 표시한다. 상승은 빨강·▲·+, 하락은 파랑·▼·−. 색만으로 알리지 않는다. 값이 없으면 -와 "데이터 미확인" 툴팁(결측 사유: 미확인).',
      },
    },
  },
} satisfies Meta<typeof BaseChangeRate>

export default meta
type Story = StoryObj<typeof meta>

export const Up: Story = { name: '상승' }
export const Down: Story = { name: '하락', args: { rate: -0.0045 } }
export const Flat: Story = { name: '보합', args: { rate: 0 } }
export const Missing: Story = { name: '값 없음', args: { rate: null, baseDate: null } }
