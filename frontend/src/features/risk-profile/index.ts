export { clearGuestResult, readGuestResult, saveGuestResult } from './guestResultStorage'
export { clearMemberResult, readMemberResult, rememberMemberResult } from './memberResultMemory'
export {
  findProfileTypeContent,
  RESULT_DISCLAIMER,
  type ProfileTypeContent,
} from './profileTypeContent'
export { AXIS_LABELS } from './axisLabels'
export type {
  GuestRiskProfileResult,
  RiskProfileAxis,
  RiskProfileEventRequest,
  RiskProfileResult,
  RiskProfileResultSubmitRequest,
} from './types'
export { recordRiskProfileEvent } from './api/riskProfileEvents'
export { useRiskProfileTest } from './composables/useRiskProfileTest'
export { default as RiskProfileTestStart } from './components/RiskProfileTestStart.vue'
export { default as RiskProfileQuestionScreen } from './components/RiskProfileQuestionScreen.vue'
export { default as RiskProfileQuestionStep } from './components/RiskProfileQuestionStep.vue'
export { default as RiskProfileSubmitFailure } from './components/RiskProfileSubmitFailure.vue'
export { default as RiskProfileSubmitLoading } from './components/RiskProfileSubmitLoading.vue'
export { default as RiskProfileResultView } from './components/RiskProfileResultView.vue'
