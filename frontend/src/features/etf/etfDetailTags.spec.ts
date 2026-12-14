import { describe, expect, it } from 'vitest'

import { etfDetailTags } from './etfDetailTags'
import type { EtfDetail } from './types'

type TagSource = Pick<EtfDetail, 'assetClass' | 'region' | 'currencyHedged' | 'themes'>

const base: TagSource = { assetClass: 'STOCK', region: 'US', currencyHedged: true, themes: [] }
const texts = (source: Partial<TagSource>) =>
  etfDetailTags({ ...base, ...source }).map((t) => t.text)

describe('etfDetailTags', () => {
  it('태그마다 무엇의 값인지 이름표를 붙인다 (목업 상세 태그)', () => {
    const tags = etfDetailTags({ ...base, themes: ['반도체'] })
    expect(tags.map((t) => [t.label, t.text])).toEqual([
      ['자산 유형', '주식'],
      ['투자 지역', '미국'],
      ['환헤지', '환헤지'],
      ['테마', '반도체'],
    ])
  })

  it('주식은 자산 유형과 투자 지역 태그를 붙인다', () => {
    expect(texts({ currencyHedged: null })).toEqual(['주식', '미국'])
  })

  it('주식이 아니면 투자 지역 태그를 붙이지 않는다', () => {
    expect(texts({ assetClass: 'BOND', currencyHedged: null })).toEqual(['채권'])
  })

  it('해외 투자 ETF는 환헤지 여부에 따라 환헤지·환노출 태그를 붙인다', () => {
    expect(texts({ currencyHedged: true })).toContain('환헤지')
    expect(texts({ region: 'OTHER_OVERSEAS', currencyHedged: false })).toContain('환노출')
    expect(texts({ assetClass: 'BOND', currencyHedged: false })).toEqual(['채권', '환노출'])
  })

  it('국내 ETF와 투자 지역을 모르는 ETF에는 환헤지 태그를 붙이지 않는다', () => {
    expect(texts({ region: 'DOMESTIC', currencyHedged: true })).not.toContain('환헤지')
    expect(texts({ region: null, currencyHedged: true })).not.toContain('환헤지')
  })

  it('환헤지 여부를 모르면 환헤지 태그를 붙이지 않는다', () => {
    expect(texts({ currencyHedged: null })).toEqual(['주식', '미국'])
  })

  it('테마는 서비스 분류 태그로 붙이고, 테마가 없거나 미확인이면 붙이지 않는다', () => {
    const tags = etfDetailTags({ ...base, currencyHedged: null, themes: ['반도체', 'AI·기술'] })
    expect(tags.filter((t) => t.kind === 'theme').map((t) => t.text)).toEqual(['반도체', 'AI·기술'])
    expect(texts({ currencyHedged: null, themes: [] })).toEqual(['주식', '미국'])
    expect(texts({ currencyHedged: null, themes: null })).toEqual(['주식', '미국'])
  })

  it('자산 유형이나 주식의 투자 지역을 모르면 그 자리를 미확인(-)으로 둔다', () => {
    expect(etfDetailTags({ ...base, assetClass: null, currencyHedged: null })).toEqual([
      { kind: 'assetClass', label: '자산 유형', text: '-', missing: true },
    ])
    expect(etfDetailTags({ ...base, region: null, currencyHedged: null })).toEqual([
      { kind: 'assetClass', label: '자산 유형', text: '주식', missing: false },
      { kind: 'region', label: '투자 지역', text: '-', missing: true },
    ])
  })

  it('자산 유형을 몰라도 환헤지 여부와 테마 태그는 붙인다', () => {
    expect(texts({ assetClass: null, themes: ['반도체'] })).toEqual(['-', '환헤지', '반도체'])
  })

  it('명세에 없는 코드는 화면에 보이지 않고 미확인(-)으로 본다', () => {
    const unknown = 'GOLD' as TagSource['assetClass']
    expect(etfDetailTags({ ...base, assetClass: unknown, currencyHedged: null })).toEqual([
      { kind: 'assetClass', label: '자산 유형', text: '-', missing: true },
    ])
  })
})
