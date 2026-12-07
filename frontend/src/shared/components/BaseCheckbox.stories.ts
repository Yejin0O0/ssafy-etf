import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseCheckbox from './BaseCheckbox.vue'

const meta = {
  title: '공통/BaseCheckbox',
  component: BaseCheckbox,
  parameters: {
    docs: {
      description: {
        component:
          '라벨까지 눌리는 체크박스(v-model). 가입 약관 동의(필수 표시)와 평가 전 "이 ETF를 보유해 봤어요" 체크에 쓴다. 보충 설명은 description.',
      },
    },
  },
} satisfies Meta<typeof BaseCheckbox>

export default meta
type Story = StoryObj<typeof meta>

export const Examples: Story = {
  name: '예',
  args: { modelValue: false },
  render: () => ({
    components: { BaseCheckbox },
    setup: () => ({ a: ref(false), b: ref(true), d: ref(false), c: ref(false) }),
    template: `<div class="grid max-w-sm gap-4">
      <BaseCheckbox v-model="a" required>이용약관 동의</BaseCheckbox>
      <BaseCheckbox v-model="b" required>개인정보 수집·이용 동의</BaseCheckbox>
      <BaseCheckbox v-model="d" required>만 14세 이상이에요</BaseCheckbox>
      <BaseCheckbox v-model="c" description="본인 응답이며 따로 확인하지 않아요.">이 ETF를 보유해 봤어요</BaseCheckbox>
    </div>`,
  }),
}
