<script setup lang="ts">
import { computed, nextTick, ref, toRef, useTemplateRef, watch } from 'vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseInput from '@/shared/components/BaseInput.vue'
import { ApiError, getErrorMessage, isRequestCanceled, MemberAuthLostError } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import { useNicknameChange } from '../api/useNicknameChange'
import { useAuthStore } from '../stores/useAuthStore'
import { NICKNAME_RULE_MESSAGE, useNicknameField } from '../composables/useNicknameField'

// 내 정보의 닉네임 자리에서 바로 고친다 (MVP-A11). 규칙은 가입과 같다(MVP-A01)
const props = defineProps<{ nickname: string }>()

const editing = ref(false)
const draft = ref('')
/** 중복이 아닌 실패(네트워크·서버 오류) 안내 */
const failure = ref('')
const current = toRef(props, 'nickname')
const field = useNicknameField(draft, current)
const change = useNicknameChange()
const toast = useToast()
const root = useTemplateRef<HTMLElement>('root')
const auth = useAuthStore()
/** 편집을 시작한 회원의 인증 세대. 저장은 이 회원에게만 보낸다 */
let generation = auth.generation
// 다른 계정으로 바뀌면 이전 회원의 편집을 닫는다
watch(
  () => auth.generation,
  () => {
    editing.value = false
  },
)

const canSave = computed(
  () => draft.value !== props.nickname && field.isAvailable.value && !change.isPending.value,
)

async function focusIn(selector: string) {
  await nextTick()
  root.value?.querySelector<HTMLElement>(selector)?.focus()
}
function startEditing() {
  draft.value = props.nickname
  field.serverError.value = ''
  failure.value = ''
  generation = auth.generation
  editing.value = true
  void focusIn('input')
}
function stopEditing() {
  editing.value = false
  void focusIn('[data-edit-nickname]')
}
function cancel() {
  if (change.isPending.value) return
  stopEditing()
}
function onInput() {
  field.serverError.value = ''
  failure.value = ''
}
async function save() {
  if (!canSave.value) return
  const submitted = draft.value
  failure.value = ''
  try {
    await change.mutateAsync({ nickname: submitted, generation })
    toast.show('닉네임을 바꿨어요')
    stopEditing()
  } catch (cause) {
    // 계정이 바뀌면 편집이 닫히므로(위 watch) 폼 밖의 토스트로 안내한다
    if (isRequestCanceled(cause) || cause instanceof MemberAuthLostError) {
      toast.show('로그인 상태가 바뀌었어요. 내 정보를 다시 확인해 주세요.')
      return
    }
    if (cause instanceof ApiError && cause.code === 'MEMBER_NICKNAME_DUPLICATED')
      field.reject(submitted, getErrorMessage(cause))
    else failure.value = getErrorMessage(cause)
  }
}
</script>

<template>
  <div ref="root">
    <div v-if="!editing" class="flex flex-wrap items-center justify-between gap-3">
      <h2 class="break-all text-20 font-extrabold text-ink">{{ nickname }}</h2>
      <BaseButton variant="text" size="sm" data-edit-nickname @click="startEditing"
        >닉네임 수정</BaseButton
      >
    </div>
    <form v-else class="grid gap-3" aria-label="닉네임 수정" @submit.prevent="save">
      <BaseInput
        v-model="draft"
        label="닉네임"
        name="nickname"
        autocomplete="nickname"
        maxlength="10"
        :disabled="change.isPending.value"
        :error="field.error.value"
        :hint="
          field.isAvailable.value && draft !== nickname
            ? '쓸 수 있는 닉네임이에요'
            : NICKNAME_RULE_MESSAGE
        "
        @input="onInput"
        @keydown.esc.prevent="cancel"
      />
      <p v-if="failure" role="alert" class="text-13 font-semibold text-caution">{{ failure }}</p>
      <div class="flex justify-end gap-2">
        <BaseButton variant="text" size="sm" :disabled="change.isPending.value" @click="cancel"
          >취소</BaseButton
        >
        <BaseButton type="submit" size="sm" :disabled="!canSave">저장</BaseButton>
      </div>
    </form>
  </div>
</template>
