export { clearGuestResult, readGuestResult, saveGuestResult } from './guestResultStorage'
export { askGuestResultTransfer } from './guestResultTransfer'
export { savePausedAttempt, takePausedAttempt, type PausedAttempt } from './pausedAttemptStorage'
export {
  findProfileTypeContent,
  periodTag,
  RESULT_DISCLAIMER,
  topicTag,
  type ProfileTypeContent,
} from './profileTypeContent'
export { AXIS_LABELS } from './axisLabels'
export { rememberMemberSubmission, takeMemberSubmission } from './memberSubmissionMemory'
export { pickResultSource, type ResultSource } from './resultSource'
export { isNoResult, useMyRiskProfileResult } from './api/useMyRiskProfileResult'
export { readSubmitEntry, type SubmitEntry } from './submitRequest'
export {
  buildSharePath,
  isSharePreview,
  readSharedResult,
  SHARE_PREVIEW_STATE,
  toChannel,
  type ShareChannel,
  type SharedResult,
} from './shareLink'
export type {
  GuestRiskProfileResult,
  RiskProfileAxis,
  RiskProfileEventRequest,
  RiskProfileMemberResult,
  RiskProfileResult,
  RiskProfileResultSubmitRequest,
} from './types'
export { recordRiskProfileEvent } from './api/riskProfileEvents'
export {
  dropResultReached,
  handOffResultReached,
  reportResultReached,
  takeResultReached,
} from './resultReached'
export { useRiskProfileTest } from './composables/useRiskProfileTest'
export { useLostLogin } from './composables/useLostLogin'
export { default as RiskProfileTestStart } from './components/RiskProfileTestStart.vue'
export { default as RiskProfileLoginChoice } from './components/RiskProfileLoginChoice.vue'
export { default as RiskProfileQuestionScreen } from './components/RiskProfileQuestionScreen.vue'
export { default as RiskProfileQuestionStep } from './components/RiskProfileQuestionStep.vue'
export { default as RiskProfileSubmitFailure } from './components/RiskProfileSubmitFailure.vue'
export { default as RiskProfileSubmitLoading } from './components/RiskProfileSubmitLoading.vue'
export { default as RiskProfileResultView } from './components/RiskProfileResultView.vue'
export { default as GuestResultTransferDialog } from './components/GuestResultTransferDialog.vue'
