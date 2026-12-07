import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseCard from './BaseCard.vue'
import BaseSkeleton from './BaseSkeleton.vue'

const meta = {
  title: '공통/BaseSkeleton',
  component: BaseSkeleton,
  args: { shape: 'text', lines: 3 },
  argTypes: { shape: { control: 'inline-radio', options: ['text', 'block', 'circle'] } },
  parameters: {
    docs: {
      description: {
        component:
          '조회 화면의 로딩 상태(isPending)에 쓴다(FE 컨벤션 7절). 실제 화면과 비슷한 자리에 놓고, 감싸는 영역에 aria-busy="true"를 준다. 움직임 줄이기 설정이면 반짝이지 않는다.',
      },
    },
  },
} satisfies Meta<typeof BaseSkeleton>

export default meta
type Story = StoryObj<typeof meta>

export const Text: Story = { name: '글자 줄' }

export const CardList: Story = {
  name: '카드 목록 로딩 예',
  render: () => ({
    components: { BaseSkeleton, BaseCard },
    template: `<div aria-busy="true" class="grid max-w-3xl grid-cols-3 gap-3">
      <BaseCard v-for="n in 3" :key="n" class="grid gap-3">
        <BaseSkeleton shape="block" class="h-20" />
        <BaseSkeleton :lines="2" />
      </BaseCard>
    </div>`,
  }),
  globals: { backgrounds: { value: 'page' } },
}
