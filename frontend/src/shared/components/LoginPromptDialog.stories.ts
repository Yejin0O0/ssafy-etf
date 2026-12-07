import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseHeartButton from './BaseHeartButton.vue'
import LoginPromptDialog from './LoginPromptDialog.vue'

const meta = {
  title: '공통/LoginPromptDialog',
  component: LoginPromptDialog,
  parameters: {
    docs: {
      description: {
        component:
          '로그인 유도 창(MVP-A03). 비회원이 찜·평가·결과 저장처럼 회원 기능을 누르면 띄운다. reason에 왜 필요한지 한 문장. 로그인을 누르면 login만 보내고, 로그인 화면 이동과 원래 화면 복귀는 auth가 맡는다. 취소하면 원래 화면 그대로. 하려던 동작을 이어서 할지는 기능마다 정한다(찜은 이어가지 않음).',
      },
    },
  },
} satisfies Meta<typeof LoginPromptDialog>

export default meta
type Story = StoryObj<typeof meta>

export const FromHeart: Story = {
  name: '비회원이 찜을 눌렀을 때',
  args: { isOpen: false, reason: '' },
  render: () => ({
    components: { LoginPromptDialog, BaseHeartButton },
    setup: () => ({ open: ref(false) }),
    template: `<div>
      <BaseHeartButton :is-pressed="false" @toggle="open = true" />
      <LoginPromptDialog v-model:is-open="open" reason="로그인하면 관심 ETF에 담을 수 있어요." @login="() => {}" />
    </div>`,
  }),
}
