import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseChip from './BaseChip.vue'

const meta = {
  title: '공통/BaseChip',
  component: BaseChip,
  parameters: {
    docs: {
      description: {
        component:
          'isSelected를 안 넘기면 정보 태그(자산 유형·테마), 넘기면 선택 칩. 정렬처럼 하나만 고르면 single(잉크), 필터처럼 여러 개 켜면 multi(브랜드 옅은 바탕).',
      },
    },
  },
} satisfies Meta<typeof BaseChip>

export default meta
type Story = StoryObj<typeof meta>

export const Tags: Story = {
  name: '정보 태그',
  render: () => ({
    components: { BaseChip },
    template:
      '<div class="flex gap-2"><BaseChip>주식형</BaseChip><BaseChip>해외</BaseChip><BaseChip>반도체</BaseChip></div>',
  }),
}

export const Sort: Story = {
  name: '정렬 (single)',
  render: () => ({
    components: { BaseChip },
    setup() {
      const options = ['순자산 큰 순', '거래 많은 순', '등락률 높은 순', '총보수 낮은 순']
      const picked = ref(options[0])
      return { options, picked }
    },
    template: `<div class="flex flex-wrap gap-2" role="group" aria-label="정렬">
      <BaseChip v-for="o in options" :key="o" :is-selected="picked === o" @toggle="picked = o">{{ o }}</BaseChip>
    </div>`,
  }),
}

export const Filter: Story = {
  name: '필터 (multi)',
  render: () => ({
    components: { BaseChip },
    setup() {
      const on = ref(new Set(['국내']))
      const flip = (k: string) => (on.value.has(k) ? on.value.delete(k) : on.value.add(k))
      return { on, flip }
    },
    template: `<div class="flex gap-2">
      <BaseChip v-for="k in ['국내', '해외', '채권']" :key="k" mode="multi" :is-selected="on.has(k)" @toggle="flip(k)">{{ k }}</BaseChip>
    </div>`,
  }),
}
