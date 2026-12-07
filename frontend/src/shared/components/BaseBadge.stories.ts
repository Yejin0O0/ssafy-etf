import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseBadge from './BaseBadge.vue'

const meta = {
  title: '공통/BaseBadge',
  component: BaseBadge,
  args: { tone: 'caution' },
  argTypes: { tone: { control: 'inline-radio', options: ['caution', 'neutral', 'brand'] } },
  render: (args) => ({
    components: { BaseBadge },
    setup: () => ({ args }),
    template: '<BaseBadge v-bind="args">레버리지</BaseBadge>',
  }),
  parameters: {
    docs: {
      description: {
        component:
          '짧은 상태 표시. caution은 레버리지·인버스 배지 전용이다(순서를 바꾸지 않고 알려 주는 장치). 위험 수준과 다른 개념이라 "고위험" 같은 말은 쓰지 않는다.',
      },
    },
  },
} satisfies Meta<typeof BaseBadge>

export default meta
type Story = StoryObj<typeof meta>

export const Caution: Story = { name: '레버리지·인버스' }
export const Tones: Story = {
  name: '톤',
  render: () => ({
    components: { BaseBadge },
    template: `<div class="flex gap-2">
      <BaseBadge>레버리지</BaseBadge><BaseBadge>인버스</BaseBadge>
      <BaseBadge tone="neutral">상장폐지</BaseBadge><BaseBadge tone="brand">내 스타일</BaseBadge>
    </div>`,
  }),
}
