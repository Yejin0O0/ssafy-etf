import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { computed, reactive, toValue, type MaybeRefOrGetter } from 'vue'
import { enableAutoUnmount, flushPromises, mount, RouterLinkStub } from '@vue/test-utils'

import { ApiError } from '@/shared/api'
import type { EtfDetail } from '@/features/etf'
import { compareFixture, delistedCompareFixture } from '@/features/compare'
import ComparePage from './ComparePage.vue'

type Query = Record<string, string | undefined>

const { mockRouter, mockToast, leaveGuards } = vi.hoisted(() => ({
  mockRouter: {
    push: vi.fn<(to: unknown) => void>(),
    replace: vi.fn<(to: { query: Record<string, string | undefined> }) => void>(),
    afterEach: vi.fn<(hook: unknown) => () => void>(() => () => {}),
  },
  mockToast: { show: vi.fn<(msg: string) => number>() },
  /** 화면이 건 onBeforeRouteLeave. 다른 화면으로 떠나기 시작한 순간을 흉내 낸다 */
  leaveGuards: [] as (() => void)[],
}))

/** 현재 주소. replace는 실제 라우터처럼 이 주소를 바꾼다 */
const route = reactive({ query: {} as Query })

vi.mock('vue-router', async () => {
  const actual = await vi.importActual<typeof import('vue-router')>('vue-router')
  return {
    ...actual,
    useRoute: () => route,
    useRouter: () => mockRouter,
    onBeforeRouteLeave: (guard: () => void) => leaveGuards.push(guard),
  }
})

vi.mock('@/shared/composables/useToast', () => ({ useToast: () => mockToast }))

/** 종목코드별 상세 조회 결과. 없으면 ETF_NOT_FOUND다 */
const details = reactive<Record<string, EtfDetail>>({})
/** 아직 응답이 오지 않은 종목코드 */
const pending = reactive(new Set<string>())
/** 상세 조회가 서버 오류(500)인 종목코드 */
const serverErrors = reactive(new Set<string>())
/** 화면이 상세 조회를 부른 종목코드 */
const requested = new Set<string>()

vi.mock('@/features/etf', async () => {
  const actual = await vi.importActual<typeof import('@/features/etf')>('@/features/etf')
  return {
    ...actual,
    useEtfDetail: (ticker: MaybeRefOrGetter<string>) => {
      const isPending = computed(() => pending.has(toValue(ticker)))
      const found = computed(() => {
        const code = toValue(ticker)
        if (code !== '') requested.add(code)
        return isPending.value ? undefined : details[code]
      })
      const missing = computed(
        () => toValue(ticker) !== '' && !isPending.value && found.value === undefined,
      )
      const failed = computed(() => serverErrors.has(toValue(ticker)))
      return {
        data: computed(() => (failed.value ? undefined : found.value)),
        isPending,
        isError: computed(() => failed.value || missing.value),
        error: computed(() => {
          if (failed.value) return new ApiError(500, 'INTERNAL_SERVER_ERROR', [])
          return missing.value ? new ApiError(404, 'ETF_NOT_FOUND', []) : null
        }),
        refetch: vi.fn<() => void>(),
      }
    },
  }
})

// 앞 테스트의 화면이 남아 같은 주소(route)에 반응하지 않도록 테스트마다 내린다
enableAutoUnmount(afterEach)

function setDetails(...etfs: EtfDetail[]) {
  for (const key of Object.keys(details)) delete details[key]
  for (const etf of etfs) details[etf.ticker] = etf
  pending.clear()
  serverErrors.clear()
  requested.clear()
}

function mountAt(query: Query) {
  route.query = query
  mockRouter.replace.mockImplementation((to) => {
    route.query = to.query
  })
  return mount(ComparePage, {
    global: {
      stubs: {
        RouterLink: RouterLinkStub,
        AppLayout: { template: '<slot />' },
        BaseSkeleton: { template: '<div />' },
        CompareSearchBox: {
          name: 'CompareSearchBox',
          props: ['codes', 'disabled'],
          emits: ['add'],
          template: '<div data-testid="search" :data-disabled="String(disabled)" />',
        },
        teleport: true,
      },
    },
  })
}

const A = compareFixture('00000A', { name: '테스트ETF 가' })
const B = compareFixture('00000B', { name: '테스트ETF 나' })
const C = compareFixture('00000C', { name: '테스트ETF 다' })

const columnNames = (w: ReturnType<typeof mountAt>) =>
  w.findAll('[data-column-head]').map((c) => c.attributes('data-column-head'))

describe('ComparePage (CMP-01·02)', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    leaveGuards.length = 0
    setDetails(A, B)
  })

  describe('주소가 원본이다', () => {
    it('?codes=A,B로 들어오면 A·B가 그 순서로 두 열에 보인다', async () => {
      const w = mountAt({ codes: '00000B,00000A' })
      await flushPromises()
      expect(columnNames(w)).toEqual(['00000B', '00000A'])
      expect(mockRouter.replace).not.toHaveBeenCalled()
      expect(mockToast.show).not.toHaveBeenCalled()
    })

    it('형식이 틀린 코드와 중복은 빼고 주소를 replace로 정리하며 토스트를 한 번 띄운다', async () => {
      const w = mountAt({ codes: 'bad,00000A,00000A' })
      await flushPromises()
      expect(mockRouter.replace).toHaveBeenCalledWith({ query: { codes: '00000A' } })
      expect(mockToast.show).toHaveBeenCalledTimes(1)
      expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 ETF는 뺐어요')
      expect(columnNames(w)).toEqual(['00000A'])
    })

    it('상세 조회가 없는 ETF(404)인 코드도 빼고 주소를 정리하며, 형식 오류와 겹쳐도 토스트는 한 번이다', async () => {
      const w = mountAt({ codes: 'bad,00000A,00000Z' })
      await flushPromises()
      expect(route.query.codes).toBe('00000A')
      expect(mockToast.show).toHaveBeenCalledTimes(1)
      expect(columnNames(w)).toEqual(['00000A'])
    })

    it('상세 화면으로 떠나는 중에 없는 코드(404)가 오면 주소를 고치지 않아 이동을 끊지 않는다', async () => {
      mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      for (const guard of leaveGuards) guard()
      delete details['00000B']
      await flushPromises()
      expect(mockRouter.replace).not.toHaveBeenCalled()
      expect(mockToast.show).not.toHaveBeenCalled()
    })

    it('코드가 3개 이상이면 앞의 2개만 보이고 주소가 2개로 정리된다. 토스트는 띄우지 않는다', async () => {
      const w = mountAt({ codes: '00000A,00000B,00000C' })
      await flushPromises()
      expect(mockRouter.replace).toHaveBeenCalledWith({ query: { codes: '00000A,00000B' } })
      expect(mockToast.show).not.toHaveBeenCalled()
      expect(columnNames(w)).toEqual(['00000A', '00000B'])
    })

    it('형식 오류·없는 코드(404)·중복을 모두 버린 뒤 남은 것 중 앞의 2개를 쓴다. 토스트는 한 번이다', async () => {
      setDetails(A, B, C)
      const w = mountAt({ codes: 'bad,00000Z,00000A,00000A,00000B,00000C' })
      await flushPromises()
      expect(columnNames(w)).toEqual(['00000A', '00000B'])
      expect(route.query.codes).toBe('00000A,00000B')
      expect(mockRouter.replace).toHaveBeenCalledTimes(1)
      expect(mockToast.show).toHaveBeenCalledTimes(1)
    })

    it('앞 열이 없는 코드일 때만 다음 코드를 조회한다', async () => {
      setDetails(A, B, C)
      mountAt({ codes: '00000Z,00000A,00000B,00000C' })
      await flushPromises()
      expect([...requested].sort()).toEqual(['00000A', '00000B', '00000Z'])
    })

    it('주소에 뒤 코드가 남았는데 앞 열 조회가 끝나지 않았으면 주소를 미리 자르지 않는다', async () => {
      setDetails(A, C)
      pending.add('00000B')
      const w = mountAt({ codes: '00000A,00000B,00000C' })
      await flushPromises()
      expect(mockRouter.replace).not.toHaveBeenCalled()

      pending.delete('00000B')
      await flushPromises()
      expect(columnNames(w)).toEqual(['00000A', '00000C'])
      expect(route.query.codes).toBe('00000A,00000C')
      expect(mockRouter.replace).toHaveBeenCalledTimes(1)
      expect(mockToast.show).toHaveBeenCalledTimes(1)
    })

    it('주소에 뒤 코드가 남았어도 앞 열이 서버 오류(404 아님)면 없는 코드로 보지 않고 열을 두고 주소를 정리한다', async () => {
      setDetails(A, B, C)
      serverErrors.add('00000B')
      const w = mountAt({ codes: '00000A,00000B,00000C' })
      await flushPromises()
      expect(columnNames(w)).toEqual(['00000A', '00000B'])
      expect(route.query.codes).toBe('00000A,00000B')
      expect(mockToast.show).not.toHaveBeenCalled()
    })

    it('주소가 바깥에서 새로 들어오면 지난 주소에서 찾은 없는 코드를 잊고 다시 조회한다', async () => {
      setDetails(A, B)
      mountAt({ codes: '00000A,00000Z' })
      await flushPromises()
      expect(route.query.codes).toBe('00000A')

      details['00000Z'] = compareFixture('00000Z', { name: '테스트ETF 라' })
      route.query = { codes: '00000B,00000Z' }
      await flushPromises()
      expect(route.query.codes).toBe('00000B,00000Z')
    })

    it('화면을 정리한 뒤 주소가 바깥에서 다시 잘못된 값으로 바뀌면 토스트를 다시 띄운다', async () => {
      mountAt({ codes: 'bad,00000A' })
      await flushPromises()
      expect(mockToast.show).toHaveBeenCalledTimes(1)

      route.query = { codes: 'bad2,00000B' }
      await flushPromises()
      expect(route.query.codes).toBe('00000B')
      expect(mockToast.show).toHaveBeenCalledTimes(2)
    })

    it('모두 빠지면 주소에서 codes를 없앤다', async () => {
      mountAt({ codes: 'bad' })
      await flushPromises()
      expect(mockRouter.replace).toHaveBeenCalledWith({ query: { codes: undefined } })
    })
  })

  describe('0개·1개', () => {
    it('0개면 검색 바와 비교할 ETF 2개를 골라 달라는 안내가 보인다', async () => {
      const w = mountAt({})
      await flushPromises()
      expect(w.find('[data-testid="search"]').exists()).toBe(true)
      expect(w.text()).toContain('비교할 ETF 2개를 골라 주세요')
      expect(w.find('[data-testid="compare-table"]').exists()).toBe(false)
    })

    it('1개면 절반 너비 열 하나와 하나 더 고르라는 안내가 보인다', async () => {
      const w = mountAt({ codes: '00000A' })
      await flushPromises()
      expect(columnNames(w)).toEqual(['00000A'])
      expect(w.find('[data-testid="compare-empty-slot"]').text()).toContain(
        '하나 더 고르면 비교할 수 있어요',
      )
    })
  })

  describe('담기와 빼기', () => {
    it('검색으로 고르면 주소를 replace로 바꿔 열이 늘고, push로 히스토리를 쌓지 않는다', async () => {
      const w = mountAt({ codes: '00000A' })
      await flushPromises()
      w.findComponent({ name: 'CompareSearchBox' }).vm.$emit('add', '00000B')
      await flushPromises()
      expect(mockRouter.replace).toHaveBeenCalledWith({ query: { codes: '00000A,00000B' } })
      expect(mockRouter.push).not.toHaveBeenCalled()
      expect(columnNames(w)).toEqual(['00000A', '00000B'])
    })

    it('이미 담긴 ETF를 고르면 다시 담지 않는다', async () => {
      const w = mountAt({ codes: '00000A' })
      await flushPromises()
      w.findComponent({ name: 'CompareSearchBox' }).vm.$emit('add', '00000A')
      await flushPromises()
      expect(mockRouter.replace).not.toHaveBeenCalled()
      expect(columnNames(w)).toEqual(['00000A'])
    })

    it('2개가 차면 검색 바가 막히고 안내가 보이며, ✕로 빼면 다시 열린다', async () => {
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      expect(w.find('[data-testid="search"]').attributes('data-disabled')).toBe('true')
      expect(w.text()).toContain('한 번에 2개까지 비교할 수 있어요. 하나를 빼 주세요')

      await w.get('[data-column-head="00000A"] [data-testid="compare-remove"]').trigger('click')
      await flushPromises()
      expect(mockRouter.replace).toHaveBeenCalledWith({ query: { codes: '00000B' } })
      expect(w.find('[data-testid="search"]').attributes('data-disabled')).toBe('false')
      expect(w.text()).not.toContain('한 번에 2개까지')
    })

    it('비교 화면은 로그인 상태를 묻지 않는다(비회원도 쓴다)', async () => {
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      expect(columnNames(w)).toHaveLength(2)
    })
  })

  describe('비교 항목 (CMP-02)', () => {
    it('항목이 CMP-02 순서로 보인다', async () => {
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      expect(w.findAll('[data-row]').map((r) => r.attributes('data-row'))).toEqual([
        'head',
        'price',
        'netAssets',
        'totalFee',
        'risk',
        'returns',
        'distributions',
        'info',
        'holdings',
        'actions',
      ])
      expect(w.find('[data-testid="disclaimer"]').text()).toContain('최종 판단은 직접 해주세요')
    })

    it('순자산총액이 큰 쪽에 더 큼, 총보수가 낮은 쪽에 더 낮음이 붙는다', async () => {
      setDetails(
        compareFixture('00000A', { price: { ...A.price, netAssets: 900_000_000_000 } }),
        compareFixture('00000B', { fees: { ...B.fees, totalFee: 0.0001 } }),
      )
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      const marks = (row: string) =>
        w.findAll(`[data-row="${row}"] [data-cell]`).map((c) => c.find('[data-mark]').exists())
      expect(marks('netAssets')).toEqual([true, false])
      expect(marks('totalFee')).toEqual([false, true])
      expect(w.get('[data-row="netAssets"] [data-mark]').text()).toBe('더 큼')
      expect(w.get('[data-row="totalFee"] [data-mark]').text()).toBe('더 낮음')
    })

    it('두 값이 같으면 더 큼·더 낮음을 붙이지 않는다', async () => {
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      expect(w.find('[data-mark]').exists()).toBe(false)
    })

    it('상위 구성종목은 5개까지 비중과 함께 보인다', async () => {
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      const first = w.findAll('[data-row="holdings"] [data-cell]')[0]!
      expect(first.findAll('li')).toHaveLength(5)
      expect(first.text()).toContain('테스트종목A')
      expect(first.text()).toContain('20.00%')
      expect(first.text()).not.toContain('테스트종목F')
    })

    it('상세 보기는 그 ETF 상세 화면으로 간다', async () => {
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      const links = w.findAllComponents(RouterLinkStub).map((l) => l.props('to'))
      expect(links).toEqual(['/etf/00000A', '/etf/00000B'])
    })
  })

  describe('상장폐지 열', () => {
    it("'상장폐지(폐지일)'과 기본 정보·마지막 종가만 보이고 나머지는 -이며, 더 큼·더 낮음을 붙이지 않는다", async () => {
      setDetails(
        delistedCompareFixture('00000D'),
        compareFixture('00000B', { price: { ...B.price, netAssets: 1 } }),
      )
      const w = mountAt({ codes: '00000D,00000B' })
      await flushPromises()
      const cell = (row: string) => w.findAll(`[data-row="${row}"] [data-cell]`)[0]!
      expect(cell('head').text()).toContain('상장폐지(2026.06.30)')
      expect(cell('price').text()).toContain('10,000원')
      expect(cell('price').text()).toContain('2026.06.29')
      expect(cell('info').text()).toContain('테스트운용')
      expect(cell('info').text()).toContain('테스트지수')
      for (const row of ['netAssets', 'totalFee', 'risk', 'returns', 'distributions', 'holdings']) {
        expect(cell(row).text()).toBe('-')
      }
      expect(w.find('[data-mark]').exists()).toBe(false)
    })
  })

  describe('기준일', () => {
    it('상단 종가 기준일은 상장폐지 열의 마지막 종가일을 빼고 정한다', async () => {
      setDetails(compareFixture('00000A', { price: { ...A.price, baseDate: '2026-06-10' } }), {
        ...delistedCompareFixture('00000D'),
        price: { ...delistedCompareFixture('00000D').price, baseDate: '2026-06-29' },
      })
      const w = mountAt({ codes: '00000A,00000D' })
      await flushPromises()
      expect(w.get('[data-testid="compare-base"]').text()).toContain('6월 10일 종가 기준')
    })

    it('상장폐지 열만 있으면 상단에는 출처만 보인다', async () => {
      setDetails(delistedCompareFixture('00000D'))
      const w = mountAt({ codes: '00000D' })
      await flushPromises()
      const top = w.get('[data-testid="compare-base"]').text()
      expect(top).not.toContain('종가 기준')
      expect(top).toContain('출처')
    })

    it('늦게 수집된 영역은 그 ETF 값 옆에 지연을 붙인다 (MVP-D07)', async () => {
      setDetails(A, compareFixture('00000B', { fees: { ...B.fees, delayed: true } }))
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      expect(
        w
          .findAll('[data-row="totalFee"] [data-cell]')
          .map((c) => c.find('[data-delayed]').exists()),
      ).toEqual([false, true])
      expect(w.findAll('[data-delayed]')).toHaveLength(1)
    })

    it('상단에 M월 D일 종가 기준과 출처를 한 번 보인다', async () => {
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      const top = w.get('[data-testid="compare-base"]').text()
      expect(top).toContain('12월 10일 종가 기준')
      expect(top).toContain('출처')
    })

    it('영역별 기준일이 같으면 항목 이름 쪽에 한 번, 다르면 각 값 옆에 보인다', async () => {
      setDetails(A, compareFixture('00000B', { fees: { ...B.fees, baseDate: '2026-10-31' } }))
      const w = mountAt({ codes: '00000A,00000B' })
      await flushPromises()
      // 구성 기준일은 두 열이 같다
      expect(w.get('[data-row="holdings"] [data-row-label]').text()).toContain('2026.12.04 기준')
      expect(w.find('[data-row="holdings"] [data-cell] [data-base-date]').exists()).toBe(false)
      // 보수 기준일은 다르다
      expect(w.get('[data-row="totalFee"] [data-row-label]').text()).not.toContain('기준')
      expect(
        w.findAll('[data-row="totalFee"] [data-cell] [data-base-date]').map((d) => d.text()),
      ).toEqual(['2026.11.30 기준', '2026.10.31 기준'])
    })
  })
})
