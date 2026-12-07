import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseButton from './BaseButton.vue'
import BaseEmptyState from './BaseEmptyState.vue'

const meta = {
  title: '공통/BaseEmptyState',
  component: BaseEmptyState,
  args: {
    title: '조건에 맞는 ETF가 없어요',
    description: '필터를 줄이면 더 많은 ETF를 볼 수 있어요.',
  },
  render: (args) => ({
    components: { BaseEmptyState, BaseButton },
    setup: () => ({ args }),
    template: `
      <div class="max-w-md">
        <BaseEmptyState v-bind="args">
          <template #action><BaseButton variant="secondary" size="sm">필터 초기화</BaseButton></template>
        </BaseEmptyState>
      </div>`,
  }),
  parameters: {
    docs: {
      description: {
        component:
          '조회는 성공했지만 데이터가 없을 때 쓴다(FE 컨벤션 7절). 캐릭터 하나 + 한 줄 제목 + 다음 행동 안내 + 보조 버튼 하나.',
      },
    },
  },
  globals: { backgrounds: { value: 'page' } },
} satisfies Meta<typeof BaseEmptyState>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = {
  name: '기본',
}
export const WithoutDescription: Story = {
  name: '안내 없이',
  args: { description: undefined },
}
