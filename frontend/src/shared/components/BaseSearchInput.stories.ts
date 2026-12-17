import { computed, ref } from 'vue'
import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseSearchInput, { type SearchSuggestion } from './BaseSearchInput.vue'

const ALL: SearchSuggestion[] = [
  { id: '1', name: '테스트ETF 미국대표', code: '000001' },
  { id: '2', name: '테스트ETF 미국 레버리지', code: '000002', badge: '레버리지' },
  { id: '3', name: '테스트ETF 미국채10년', code: '000003' },
  { id: '4', name: '테스트ETF 국내대표', code: '000004' },
  { id: '5', name: '테스트ETF 국내 인버스', code: '000005', badge: '인버스' },
  { id: '6', name: '테스트ETF 반도체', code: '000006' },
]

const meta = {
  title: '공통/BaseSearchInput',
  component: BaseSearchInput,
  parameters: {
    docs: {
      description: {
        component:
          'ETF 검색칸(MVP-S01). 입력 중 드롭다운에 후보를 최대 5개 보여주고, 고르면 select(상세 화면), Enter·전체 보기는 submit(검색 중 목록, 빈칸이면 보내지 않음). 전체 보기는 hasMore일 때만 보인다. 조회할 검색어는 term으로 보내고 한글 조합 중에는 보내지 않는다. 후보는 서버가 관련도순으로 준 것을 넘긴다. 레버리지·인버스는 배지로 알린다. ↑↓ Enter Esc로 조작한다.',
      },
    },
  },
} satisfies Meta<typeof BaseSearchInput>

export default meta
type Story = StoryObj<typeof meta>

export const Default: Story = {
  name: '입력해보기',
  args: { modelValue: '', suggestions: [] },
  render: () => ({
    components: { BaseSearchInput },
    setup() {
      const q = ref('미국')
      const last = ref('')
      const found = computed(() =>
        ALL.filter((e) => (e.name + e.code).toLowerCase().includes(q.value.trim().toLowerCase())),
      )
      return { q, found, last }
    },
    template: `<div class="max-w-lg pb-72">
      <BaseSearchInput v-model="q" :suggestions="found" :has-more="found.length > 5"
        @select="(e) => (last = '상세로: ' + e.name)" @submit="(s) => (last = '검색 중 목록: ' + s)" />
      <p class="mt-3 text-13 text-ink-mute">{{ last || '후보를 고르거나 Enter를 눌러보세요' }}</p>
    </div>`,
  }),
}

const EXAMPLES = ['테스트 예시 하나', '테스트 예시 둘', '테스트 예시 셋']

/** 검색창 예시(MVP-L10). placeholder로 4초마다 돌리고, 빈 칸에 포커스하면 예시 목록을 보여 준다 */
export const WithExamples: Story = {
  name: '검색창 예시',
  args: { modelValue: '', suggestions: [] },
  render: () => ({
    components: { BaseSearchInput },
    setup() {
      const q = ref('')
      const last = ref('')
      const found = computed(() =>
        ALL.filter((e) => (e.name + e.code).toLowerCase().includes(q.value.trim().toLowerCase())),
      )
      return { q, found, last, EXAMPLES }
    },
    template: `<div class="max-w-lg pb-72">
      <BaseSearchInput v-model="q" :suggestions="found" :has-more="found.length > 5" :examples="EXAMPLES"
        empty-title="Enter를 누르면 뜻으로 찾아봐요" empty-hint=""
        @select="(e) => (last = '상세로: ' + e.name)" @submit="(s) => (last = '검색 중 목록: ' + s)" />
      <p class="mt-3 text-13 text-ink-mute">{{ last || '빈 칸에 포커스하거나 없는 이름을 입력해보세요' }}</p>
    </div>`,
  }),
}

/** 막힘. 비교할 ETF가 2개 찼을 때처럼 입력·드롭다운을 쓸 수 없다 (CMP-01) */
export const Disabled: Story = {
  name: '막힘',
  args: {
    modelValue: '',
    suggestions: [],
    disabled: true,
    placeholder: '하나를 빼면 다시 담을 수 있어요',
  },
}
