import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseTooltip from './BaseTooltip.vue'

const meta = {
  title: '공통/BaseTooltip',
  component: BaseTooltip,
  parameters: {
    docs: {
      description: {
        component:
          '짧은 보충 설명. 점선 밑줄 글자에 마우스를 올리거나 Tab으로 포커스하면 위에 뜨고, Esc로 닫는다. 꼭 읽어야 하는 내용은 툴팁에만 두지 않는다. 버튼으로 여는 ⓘ 설명은 BaseInfoTip을 쓴다.',
      },
    },
  },
  args: { text: '분배금을 다시 투자했다고 보고 계산한 수익이에요.' },
  render: (args) => ({
    components: { BaseTooltip },
    setup: () => ({ args }),
    template:
      '<p class="pt-16 text-15 text-ink">1년 <BaseTooltip v-bind="args">분배금 재투자 기준</BaseTooltip> 수익</p>',
  }),
} satisfies Meta<typeof BaseTooltip>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = { name: '기본' }

export const Short: Story = { name: '짧은 설명', args: { text: '종가 기준' } }
