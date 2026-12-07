import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseErrorState from './BaseErrorState.vue'

const meta = {
  title: '공통/BaseErrorState',
  component: BaseErrorState,
  render: (args) => ({
    components: { BaseErrorState },
    setup: () => ({ args }),
    template: '<div class="max-w-md"><BaseErrorState v-bind="args" /></div>',
  }),
  parameters: {
    docs: {
      description: {
        component:
          '조회가 실패했을 때 쓴다(FE 컨벤션 7절). 다시 시도를 누르면 retry 이벤트가 나가고, 화면에서 refetch를 연결한다. 서버 메시지를 그대로 넣지 않는다.',
      },
    },
  },
  globals: { backgrounds: { value: 'page' } },
} satisfies Meta<typeof BaseErrorState>

export default meta
type Story = StoryObj<typeof meta>

export const ServerError: Story = {
  name: '서버 오류',
}
export const Offline: Story = {
  name: '네트워크 끊김',
  args: { title: '인터넷 연결이 끊겼어요', message: '연결을 확인한 뒤 다시 시도해주세요.' },
}
