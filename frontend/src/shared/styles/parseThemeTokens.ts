export type ThemeToken = { name: string; value: string }
export type TextToken = ThemeToken & { px: number }

export type ThemeTokens = {
  colors: ThemeToken[]
  text: TextToken[]
  radius: ThemeToken[]
  shadow: ThemeToken[]
}

/** theme.css의 @theme 선언을 읽어 Storybook 토큰 문서에 쓴다. 값을 따로 적지 않아 문서와 코드가 어긋나지 않는다. */
export function parseThemeTokens(css: string): ThemeTokens {
  const decls = [...css.matchAll(/--([a-z]+)-([a-z0-9-]+):\s*([^;]+);/g)]
    .map(([, group, name, value]) => ({ group: group!, name: name!, value: value!.trim() }))
    .filter((d) => d.value !== 'initial' && !d.name.includes('--'))

  const pick = (group: string) =>
    decls.filter((d) => d.group === group).map(({ name, value }) => ({ name, value }))

  return {
    colors: pick('color'),
    text: pick('text')
      .filter((t) => !t.name.endsWith('-line-height'))
      .map((t) => ({ ...t, px: Number.parseFloat(t.value) * 16 })),
    radius: pick('radius'),
    shadow: pick('shadow'),
  }
}
