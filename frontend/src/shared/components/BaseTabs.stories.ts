import { ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseTabs from './BaseTabs.vue'

const meta = {
  title: '공통/BaseTabs',
  parameters: {
    docs: {
      description: {
        component:
          '같은 자리의 내용을 바꾸는 알약 탭. 고른 탭은 잉크 바탕. ← → Home End 키로 옮기고, Tab 키는 고른 탭에만 들어온다. idPrefix를 넘기면 패널과 id·aria-controls로 잇는다(패널에는 role="tabpanel"과 같은 규칙의 id를 붙인다). 스크롤로 구역을 찾아가는 메뉴는 링크로 만든다.',
      },
    },
  },
} satisfies Meta

export default meta
type Story = StoryObj

export const Default: Story = {
  name: '기본',
  render: () => ({
    components: { BaseTabs },
    setup() {
      const items = [
        { value: 'price', label: '가격·위험' },
        { value: 'holdings', label: '구성 종목' },
        { value: 'fee', label: '보수와 비용' },
        { value: 'dividend', label: '분배금' },
        { value: 'info', label: '기본 정보' },
      ]
      const tab = ref('price')
      return { items, tab }
    },
    template: `
      <BaseTabs v-model="tab" :items="items" label="상세 정보" id-prefix="detail" />
      <div
        :id="\`detail-panel-\${tab}\`"
        role="tabpanel"
        :aria-labelledby="\`detail-tab-\${tab}\`"
        class="mt-3 text-13 text-ink-mute"
      >지금 보이는 패널: {{ tab }}</div>`,
  }),
}
