import { beforeEach, describe, expect, it, vi } from 'vitest'
import { http } from '@/shared/api'
import { fetchEtfList, fetchEtfSearchSuggestions } from './etfApi'

vi.mock('@/shared/api', () => ({
  apiPath: (_method: string, path: string) => path,
  http: { get: vi.fn<typeof http.get>() },
}))

describe('fetchEtfList', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
    vi.mocked(http.get).mockResolvedValue({ data: { items: [] } })
  })

  it('검색어와 관련도순 및 페이지 기준일을 함께 전달한다', async () => {
    const params = {
      page: 1,
      size: 2,
      sort: 'relevance' as const,
      q: '더미',
      baseDate: '2026-12-07',
    }
    const signal = new AbortController().signal
    await fetchEtfList(params, signal)
    expect(http.get).toHaveBeenCalledWith('/api/v1/etfs', { params, signal })
  })

  it('검색어 없는 일반 목록 요청도 유지한다', async () => {
    const params = { page: 0, size: 20, sort: 'netAssets,desc' as const }
    await fetchEtfList(params)
    expect(http.get).toHaveBeenCalledWith('/api/v1/etfs', { params, signal: undefined })
  })
})

describe('fetchEtfSearchSuggestions', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset()
    vi.mocked(http.get).mockResolvedValue({ data: { items: [] } })
  })

  it('드롭다운은 자연어 검색을 하지 않는 종목 검색 전용 후보 API를 부른다 (MVP-L10)', async () => {
    const signal = new AbortController().signal
    await fetchEtfSearchSuggestions('반도체', signal)
    expect(http.get).toHaveBeenCalledWith('/api/v1/etfs/search-suggestions', {
      params: { q: '반도체' },
      signal,
    })
  })
})
