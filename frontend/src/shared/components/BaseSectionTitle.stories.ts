import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseSectionTitle from './BaseSectionTitle.vue'

const meta = {
  title: '공통/BaseSectionTitle',
  component: BaseSectionTitle,
  args: { title: '보수와 비용', description: '1년 동안 내는 돈을 한눈에 비교해요.' },
  render: (args) => ({
    components: { BaseSectionTitle },
    setup: () => ({ args }),
    template:
      '<BaseSectionTitle v-bind="args"><template #aside>출처: 한국거래소 통계정보 · 2026.12.04 기준</template></BaseSectionTitle>',
  }),
  parameters: {
    docs: {
      description: {
        component:
          '정보 화면의 구역 제목. 왼쪽 위 focus 색 ㄱ자 표시 + 제목, 아래 보조 설명, 오른쪽 aside에 출처·기준일.',
      },
    },
  },
  globals: { backgrounds: { value: 'page' } },
} satisfies Meta<typeof BaseSectionTitle>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = { name: '기본' }
export const TitleOnly: Story = { name: '제목만', args: { description: undefined } }
