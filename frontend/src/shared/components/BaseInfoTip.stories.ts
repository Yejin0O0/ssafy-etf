import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseInfoTip from './BaseInfoTip.vue'

const meta = {
  title: '공통/BaseInfoTip',
  component: BaseInfoTip,
  args: {
    label: '총보수',
    text: '1년 동안 운용사·판매사 등에 내는 비용이에요. 수익에서 매일 조금씩 빠져요.',
  },
  render: (args) => ({
    components: { BaseInfoTip },
    setup: () => ({ args }),
    template:
      '<p class="pt-24 text-15">총보수 <BaseInfoTip v-bind="args" /> <b class="ml-2">0.45%</b></p>',
  }),
  parameters: {
    docs: {
      description: {
        component:
          '어려운 용어·비용 항목·위험 수준 옆의 ⓘ 설명(MVP-D02·D04·D05). 마우스를 올리거나 포커스하면 보이고, 모바일은 눌러서 고정한다. Esc로 닫는다. 꼭 읽어야 하는 내용은 툴팁에만 두지 않는다.',
      },
    },
  },
} satisfies Meta<typeof BaseInfoTip>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = { name: '기본' }
