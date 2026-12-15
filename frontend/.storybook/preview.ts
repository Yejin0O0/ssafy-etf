import { setup, type Preview } from '@storybook/vue3-vite'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'

import { appHeader } from '../src/appHeader'
import '../src/assets/main.css'

// RouterLink를 쓰는 컴포넌트(AppHeader 등)를 띄우기 위한 빈 라우터.
// AppLayout의 전역 헤더가 로그인 상태(Pinia)와 검색 후보 조회(TanStack Query)를 쓰므로 함께 붙인다. API가 없어 조회는 실패하고 드롭다운은 열리지 않는다
setup((app) => {
  app.use(createPinia())
  app.use(appHeader)
  app.use(VueQueryPlugin, {
    queryClient: new QueryClient({ defaultOptions: { queries: { retry: false } } }),
  })
  app.use(
    createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/:path(.*)*', component: { render: () => null } }],
    }),
  )
})

const preview: Preview = {
  parameters: {
    controls: {
      matchers: {
        color: /(background|color)$/i,
        date: /Date$/i,
      },
    },
    backgrounds: {
      options: {
        surface: { name: 'surface', value: '#ffffff' },
        page: { name: 'page', value: '#f5f8ff' },
      },
    },
    a11y: { test: 'todo' },
  },
  initialGlobals: {
    backgrounds: { value: 'surface' },
  },
}

export default preview
