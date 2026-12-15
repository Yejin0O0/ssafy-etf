import type { components } from '@/shared/api/schema'

/** 평가 결과 (MVP-D09). 조회와 평가 남기기의 응답이 같다 */
export type EtfRatingResult = components['schemas']['EtfRatingResponse']
/** 평가 요청이 원하는 최종 상태. NONE이면 평가를 지운다 (MVP-D08 보충) */
export type EtfRatingChoice = components['schemas']['EtfRatingRequest']['rating']
/** 회원이 남긴 평가 값 */
export type EtfRatingValue = NonNullable<EtfRatingResult['myRating']>
