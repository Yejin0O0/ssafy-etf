import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseButton from './BaseButton.vue'
import BaseDialog from './BaseDialog.vue'

const meta = {
  title: '공통/BaseDialog',
  component: BaseDialog,
  parameters: {
    docs: {
      description: {
        component:
          '확인 창(v-model:is-open). 열리면 창 안 첫 버튼으로 포커스가 가고 Tab이 창 밖으로 나가지 않는다. Esc·바깥 클릭으로 닫히고, 닫히면 연 버튼으로 포커스가 돌아간다. 버튼은 actions 슬롯에 보조 → 주 순서로 넣는다.',
      },
    },
  },
} satisfies Meta<typeof BaseDialog>

export default meta
type Story = StoryObj<typeof meta>

export const Withdraw: Story = {
  name: '회원 탈퇴 확인 예',
  args: { isOpen: false, title: '' },
  render: () => ({
    components: { BaseDialog, BaseButton },
    setup: () => ({ open: ref(false) }),
    template: `<div>
      <BaseButton variant="danger" @click="open = true">회원 탈퇴</BaseButton>
      <BaseDialog v-model:is-open="open" title="정말 탈퇴할까요?" description="계정, 투자 스타일 테스트 결과, 관심 ETF가 바로 지워지고 되돌릴 수 없어요.">
        <template #actions>
          <BaseButton variant="secondary" size="sm" @click="open = false">취소</BaseButton>
          <BaseButton variant="danger" size="sm" @click="open = false">탈퇴하기</BaseButton>
        </template>
      </BaseDialog>
    </div>`,
  }),
}
