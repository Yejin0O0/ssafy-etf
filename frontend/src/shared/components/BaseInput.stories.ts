import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseInput from './BaseInput.vue'

const meta = {
  title: '공통/BaseInput',
  component: BaseInput,
  args: { label: '이메일', modelValue: '', hint: '', error: '' },
  render: (args) => ({
    components: { BaseInput },
    setup() {
      const value = ref(args.modelValue)
      return { args, value }
    },
    template:
      '<div class="max-w-sm"><BaseInput v-bind="args" v-model="value" type="email" placeholder="you@example.com" /></div>',
  }),
  parameters: {
    docs: {
      description: {
        component:
          '라벨이 위에 있는 입력칸. 눌린 바탕(sunken)에서 포커스 시 흰 바탕+focus 테두리. 오류 문구는 입력칸 바로 아래(FE 컨벤션 7절). placeholder로 라벨을 대신하지 않는다.',
      },
    },
  },
} satisfies Meta<typeof BaseInput>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = { name: '기본' }
export const WithHint: Story = { name: '안내 문구', args: { hint: '로그인할 때 써요.' } }
export const WithError: Story = {
  name: '오류',
  args: { modelValue: 'test@', error: '이메일 형식을 확인해주세요' },
}
