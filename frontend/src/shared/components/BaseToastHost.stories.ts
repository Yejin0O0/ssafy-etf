import type { Meta, StoryObj } from '@storybook/vue3-vite'

import { useToast } from '@/shared/composables/useToast'

import BaseButton from './BaseButton.vue'
import BaseToastHost from './BaseToastHost.vue'

const meta = {
  title: '공통/토스트 (useToast)',
  component: BaseToastHost,
  parameters: {
    docs: {
      description: {
        component:
          'App.vue에 BaseToastHost가 한 번 있고, 어디서든 useToast().show(문구, { action })로 띄운다. 행동이 있으면 6초, 없으면 4초 뒤 닫힌다. 예: 관심 ETF 삭제 후 "관심 ETF에서 뺐어요 · 되돌리기"(MVP 관심 ETF).',
      },
    },
  },
} satisfies Meta<typeof BaseToastHost>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = {
  name: '띄워보기',
  render: () => ({
    components: { BaseToastHost, BaseButton },
    setup() {
      const toast = useToast()
      const plain = () => toast.show('저장했어요')
      const undo = () =>
        toast.show('관심 ETF에서 뺐어요', {
          action: { label: '되돌리기', onClick: () => toast.show('다시 넣었어요') },
        })
      return { plain, undo }
    },
    template: `<div class="flex gap-3 pb-40">
      <BaseButton variant="secondary" @click="plain">기본 토스트</BaseButton>
      <BaseButton variant="secondary" @click="undo">되돌리기 토스트</BaseButton>
      <BaseToastHost />
    </div>`,
  }),
}
