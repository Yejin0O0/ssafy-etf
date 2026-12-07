import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseButton from './BaseButton.vue'

const meta = {
  title: '공통/BaseButton',
  component: BaseButton,
  args: { variant: 'primary', size: 'md', disabled: false },
  argTypes: {
    variant: { control: 'inline-radio', options: ['primary', 'secondary', 'text', 'danger'] },
    size: { control: 'inline-radio', options: ['lg', 'md', 'sm'] },
  },
  render: (args) => ({
    components: { BaseButton },
    setup: () => ({ args }),
    template: '<BaseButton v-bind="args">테스트 시작하기</BaseButton>',
  }),
  parameters: {
    docs: {
      description: {
        component:
          '화면에서 가장 중요한 행동 하나는 primary(잉크 바탕)로, 나머지는 secondary·text로 둔다. 주 버튼은 한 화면에 하나만 두고, 버튼 바탕에 브랜드 블루를 쓰지 않는다. 기준: docs/design/design-system.md',
      },
    },
  },
} satisfies Meta<typeof BaseButton>

export default meta
type Story = StoryObj<typeof meta>

export const Primary: Story = {}
export const Secondary: Story = { args: { variant: 'secondary' } }
export const Text: Story = { args: { variant: 'text' } }
export const Danger: Story = { args: { variant: 'danger' } }
export const Disabled: Story = { args: { disabled: true } }

export const OnePageSet: Story = {
  name: '한 화면 조합',
  render: () => ({
    components: { BaseButton },
    template: `
      <div class="flex flex-wrap items-center gap-3">
        <BaseButton size="lg">테스트 시작하기</BaseButton>
        <BaseButton variant="secondary">홈으로</BaseButton>
        <BaseButton variant="text">← 이전 질문으로</BaseButton>
      </div>`,
  }),
}

export const Sizes: Story = {
  name: '크기',
  render: () => ({
    components: { BaseButton },
    template: `
      <div class="flex flex-wrap items-center gap-3">
        <BaseButton size="lg">큰 버튼</BaseButton>
        <BaseButton>보통 버튼</BaseButton>
        <BaseButton size="sm">작은 버튼</BaseButton>
      </div>`,
  }),
}
