// @vitest-environment node
import { ESLint } from 'eslint'
import { beforeAll, describe, expect, it } from 'vitest'

// FE 컨벤션 2절의 추가 규칙이 실제로 걸리는지 확인한다.
const eslint = new ESLint({ cwd: process.cwd() })

async function ruleIds(code: string, filePath: string) {
  const [result] = await eslint.lintText(code, { filePath })
  return result!.messages.map((m) => m.ruleId)
}

describe('ESLint 추가 규칙 (FE 컨벤션 2절)', () => {
  // 첫 lintText는 설정·플러그인·파서를 초기화한다. 전체 테스트 병렬 실행의
  // 초기화 비용을 개별 규칙 검증의 5초 제한과 분리한다.
  beforeAll(async () => {
    await eslint.lintText('export {}\n', {
      filePath: 'src/features/compare/components/CompareTable.ts',
    })
  }, 120_000)

  it('다른 도메인의 안쪽 파일을 직접 import하면 막는다', async () => {
    const ids = await ruleIds(
      "import X from '@/features/etf/components/EtfSummaryCard.vue'\nexport default X\n",
      'src/features/compare/components/CompareTable.ts',
    )
    expect(ids).toContain('no-restricted-imports')
  })

  it('도메인 폴더(index.ts)로 import하면 통과한다', async () => {
    const ids = await ruleIds(
      "import { useEtfDetail } from '@/features/etf'\nexport default useEtfDetail\n",
      'src/features/compare/components/CompareTable.ts',
    )
    expect(ids).not.toContain('no-restricted-imports')
  })

  it('shared/api 밖에서 axios를 import하면 막는다', async () => {
    const ids = await ruleIds(
      "import axios from 'axios'\nexport default axios\n",
      'src/features/etf/api/useEtfList.ts',
    )
    expect(ids).toContain('no-restricted-imports')
  })

  it('shared/api 안에서는 axios를 import할 수 있다', async () => {
    const ids = await ruleIds(
      "import axios from 'axios'\nexport default axios\n",
      'src/shared/api/client.ts',
    )
    expect(ids).not.toContain('no-restricted-imports')
  })

  it('package.json에 없는 패키지를 import하면 막는다 (다른 패키지를 따라 설치된 것 포함)', async () => {
    // @vue/shared는 vue를 따라 node_modules에 있지만 package.json에는 없다
    const ids = await ruleIds(
      "import { isArray } from '@vue/shared'\nexport default isArray\n",
      'src/shared/format/example.ts',
    )
    expect(ids).toContain('import-x/no-extraneous-dependencies')
  })

  it('@/ 별칭은 외부 패키지로 잘못 보지 않는다', async () => {
    const ids = await ruleIds(
      "import { formatWon } from '@/shared/format'\nexport default formatWon\n",
      'src/features/etf/components/Price.ts',
    )
    expect(ids).not.toContain('import-x/no-extraneous-dependencies')
  })

  it('console.log는 막고 console.error는 허용한다', async () => {
    expect(await ruleIds("console.log('x')\n", 'src/main.ts')).toContain('no-console')
    expect(await ruleIds("console.error('x')\n", 'src/main.ts')).not.toContain('no-console')
  })

  it('앱 코드에서 devDependencies 패키지를 import하면 막는다', async () => {
    const ids = await ruleIds(
      "import { mount } from '@vue/test-utils'\nexport default mount\n",
      'src/shared/format/example.ts',
    )
    expect(ids).toContain('import-x/no-extraneous-dependencies')
  })

  it('any를 쓰면 막는다', async () => {
    const ids = await ruleIds('export const x: any = 1\n', 'src/shared/format/example.ts')
    expect(ids).toContain('@typescript-eslint/no-explicit-any')
  })
})
