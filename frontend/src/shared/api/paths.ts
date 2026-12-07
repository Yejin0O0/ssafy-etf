import type { paths } from './schema'

type Method = 'get' | 'post' | 'put' | 'patch' | 'delete'

// 명세에 그 메서드가 있는 경로만 고른다. BE가 경로를 바꾸면 예전 주소가 type-check에서 걸린다 (FE 컨벤션 6절)
export type ApiPath<M extends Method> = {
  [P in keyof paths]: paths[P][M] extends undefined ? never : P
}[keyof paths]

/** {ticker} 같은 자리를 값으로 채워 실제 주소를 만든다 */
export function apiPath<M extends Method>(
  _method: M,
  path: ApiPath<M>,
  params: Record<string, string | number> = {},
) {
  return path.replace(/\{(\w+)\}/g, (_, key: string) => encodeURIComponent(String(params[key])))
}
