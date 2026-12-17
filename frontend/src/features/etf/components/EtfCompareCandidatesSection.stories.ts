import type { Meta, StoryObj } from '@storybook/vue3-vite'

import { compareCandidatesFixture } from '../compareCandidatesFixture'
import EtfCompareCandidatesSection from './EtfCompareCandidatesSection.vue'

/**
 * 상세 화면의 비교 후보 ETF 영역 (CMP-03). 같은 지수 ETF와 주요 종목 겹침 ETF를 각 최대 3행으로 보여 준다.
 * 겹침 행의 종목명은 0~2개라 문구 끝이 달라진다(2개·1개·없음).
 */
const meta = {
  title: 'ETF/상세 비교 후보 ETF',
  component: EtfCompareCandidatesSection,
  args: { baseTicker: '000000', candidates: compareCandidatesFixture },
  parameters: { backgrounds: { default: 'page' } },
  render: (args) => ({
    components: { EtfCompareCandidatesSection },
    setup: () => ({ args }),
    template: `<div class="max-w-3xl">
      <EtfCompareCandidatesSection v-bind="args" />
      <p v-if="args.candidates.sameIndex.length === 0 && args.candidates.holdingOverlap.length === 0"
        class="text-13 text-ink-mute">(두 목록이 비어 영역이 숨겨졌어요)</p>
    </div>`,
  }),
} satisfies Meta<typeof EtfCompareCandidatesSection>
export default meta
type Story = StoryObj<typeof meta>

/** 두 목록 모두 */
export const Both: Story = { name: '두 목록 모두' }

/** 같은 지수 ETF가 없어 겹침 목록만 */
export const OverlapOnly: Story = {
  name: '한 목록만',
  args: { candidates: { ...compareCandidatesFixture, sameIndex: [] } },
}

/** 두 목록이 모두 비면 영역 전체를 숨긴다 */
export const Hidden: Story = {
  name: '숨김',
  args: { candidates: { sameIndex: [], holdingOverlap: [] } },
}
