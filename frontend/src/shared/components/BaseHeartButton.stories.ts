import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseHeartButton from './BaseHeartButton.vue'

const meta = {
  title: '공통/BaseHeartButton',
  component: BaseHeartButton,
  args: { isPressed: false, disabled: false },
  parameters: {
    docs: {
      description: {
        component:
          '찜(관심 ETF에 넣고 빼기) 하트. ETF 상세 화면과 관심 ETF 페이지에서만 쓴다(용어집 "찜"). 누르는 즉시 isPressed를 바꾸고, 실패하면 되돌리며 "잠시 후 다시 시도해 주세요"를 띄우는 건 도메인이 맡는다(MVP-W01).',
      },
    },
  },
} satisfies Meta<typeof BaseHeartButton>

export default meta
type Story = StoryObj<typeof meta>

export const Off: Story = { name: '찜 안 함' }
export const On: Story = { name: '찜함', args: { isPressed: true } }
export const Interactive: Story = {
  name: '눌러보기',
  render: () => ({
    components: { BaseHeartButton },
    setup: () => ({ on: ref(false) }),
    template: '<BaseHeartButton :is-pressed="on" @toggle="(v) => (on = v)" />',
  }),
}
