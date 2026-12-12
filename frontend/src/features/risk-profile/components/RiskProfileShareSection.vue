<script setup lang="ts">
import { computed, onBeforeUnmount, watch } from 'vue'
import { useRouter } from 'vue-router'
import BaseButton from '@/shared/components/BaseButton.vue'
import { useToast } from '@/shared/composables/useToast'
import { recordRiskProfileEvent } from '../api/riskProfileEvents'
import { findProfileTypeContent } from '../profileTypeContent'
import { renderShareImage, shareImageFileName } from '../shareImage'
import {
  buildSharedScreenPath,
  buildSharePath,
  SHARE_PREVIEW_STATE,
  type ShareChannel,
} from '../shareLink'
import type { RiskProfileResult } from '../types'

// 결과 링크 공유 (MVP-T08)와 이미지 공유 (MVP-T07). 목업 결과 화면의 '결과 공유하기' 영역과 오른쪽 아래 화면 고정 자리다.
// 회원의 계정 결과(MVP-T06)도 공유하므로 링크에 쓰는 세 값만 받는다
const props = defineProps<{
  result: Pick<RiskProfileResult, 'profileType' | 'investmentPeriod' | 'interestTopic'>
}>()
const toast = useToast()

const linkOf = (ref: ShareChannel) => window.location.origin + buildSharePath(props.result, ref)
const copyUrl = computed(() => linkOf('copy'))
const router = useRouter()
// 미리보기는 주소가 아니라 화면 이동 상태로 표시해 공유 화면 조회에서 뺀다 (MVP-T11)
function openPreview() {
  const { path, query } = router.resolve(buildSharedScreenPath(props.result))
  void router.push({ path, query, state: SHARE_PREVIEW_STATE })
}

// '나는 차곡차곡 수집가래!', '나는 꼼꼼한 단골이래!'처럼 받침에 따라 붙인다
function shareTitle() {
  const name = findProfileTypeContent(props.result.profileType)?.name ?? props.result.profileType
  const last = name.charCodeAt(name.length - 1) - 0xac00
  const hasFinal = last >= 0 && last < 11172 && last % 28 !== 0
  return `나는 ${name}${hasFinal ? '이래' : '래'}!`
}

// 공유 클릭은 사용자가 받은 링크의 ref로 한 번 남긴다. 기록은 기다리지 않는다 (MVP-T11)
function recordShareClick(shareChannel: ShareChannel) {
  void recordRiskProfileEvent({ eventType: 'share_click', shareChannel })
}

async function copyLink(message = '링크를 복사했어요') {
  recordShareClick('copy')
  try {
    await navigator.clipboard.writeText(linkOf('copy'))
    toast.show(message)
  } catch (error) {
    console.error(error)
    toast.show('복사가 막혀 있어요. 아래 주소를 직접 복사해주세요')
  }
}

// 공유창을 열 수 있으면 공유창(ref=share), 아니면 링크 복사(ref=copy)다.
// 사용자가 공유창을 닫으면(AbortError) 아무것도 하지 않는다. 공유창을 열었으므로 share 클릭으로 센다
async function shareLink() {
  if (typeof navigator.share !== 'function') {
    await copyLink('공유창을 열 수 없어서 링크를 대신 복사했어요')
    return
  }
  try {
    await navigator.share({ title: shareTitle(), url: linkOf('share') })
    recordShareClick('share')
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      recordShareClick('share')
      return
    }
    console.error(error)
    await copyLink('공유창을 열 수 없어서 링크를 대신 복사했어요')
  }
}

// 결과 이미지 공유 (MVP-T07). 파일 공유를 지원하면 공유창(인스타 선택 가능), 아니면 저장하고 인스타 스토리를 안내한다.
// 인스타 이미지 공유 경로는 링크가 없어 측정하지 않으므로 이벤트를 남기지 않는다 (MVP-T11)
function saveImage(file: File) {
  const url = URL.createObjectURL(file)
  const link = document.createElement('a')
  link.href = url
  link.download = file.name
  link.click()
  // 바로 해제하면 저장이 취소되는 브라우저가 있어 조금 뒤에 해제한다
  setTimeout(() => URL.revokeObjectURL(url), 1000)
  toast.show(
    '다운로드를 요청했어요. 파일이 보이면 인스타 스토리에 올려 보세요. 없으면 이미지 공유를 다시 눌러 주세요.',
  )
}

// 먼저 그려 둔 파일은 다음 클릭의 사용자 활성화 안에서 바로 공유할 수 있다.
let pendingImage: { profileType: string; file: Promise<File>; ready?: File } | null = null
function prepareImage() {
  const { profileType } = props.result
  if (pendingImage?.profileType !== profileType) {
    const file = renderShareImage(profileType, window.location.host).then(
      (blob) => new File([blob], shareImageFileName(profileType), { type: 'image/png' }),
    )
    const image: NonNullable<typeof pendingImage> = { profileType, file }
    void file.then(
      (ready) => {
        image.ready = ready
      },
      () => {
        if (pendingImage === image) pendingImage = null
      },
    )
    pendingImage = image
  }
  return pendingImage
}
function warmImage() {
  prepareImage()
}

let sharing = false
let preparingVersion: number | undefined
let resultVersion = 0
function invalidateImageShare() {
  resultVersion += 1
}
watch(
  () => [
    props.result,
    props.result.profileType,
    props.result.investmentPeriod,
    props.result.interestTopic,
  ],
  invalidateImageShare,
  { flush: 'sync' },
)
onBeforeUnmount(invalidateImageShare)

async function shareImage() {
  const version = resultVersion
  if (sharing || preparingVersion === version) return
  const image = prepareImage()
  let file = image.ready
  const wasReady = file !== undefined
  if (!file) {
    preparingVersion = version
    try {
      file = await image.file
    } catch (error) {
      if (version !== resultVersion) return
      console.error(error)
      toast.show('이미지를 만들지 못했어요. 다시 해 주세요')
      return
    } finally {
      if (preparingVersion === version) preparingVersion = undefined
    }
  }
  if (version !== resultVersion) return
  if (
    typeof navigator.share !== 'function' ||
    typeof navigator.canShare !== 'function' ||
    !navigator.canShare({ files: [file] })
  ) {
    saveImage(file)
    return
  }
  if (!wasReady) {
    toast.show('이미지가 준비됐어요. 이미지 공유를 한 번 더 눌러 주세요.')
    return
  }

  sharing = true
  try {
    await navigator.share({ files: [file] })
  } catch (error) {
    if (version !== resultVersion) return
    if (error instanceof DOMException && error.name === 'AbortError') return
    console.error(error)
    saveImage(file)
  } finally {
    sharing = false
  }
}
</script>

<template>
  <section aria-labelledby="result-share-title" class="mt-14 desktop:mt-22">
    <h2
      id="result-share-title"
      class="text-20 font-extrabold tracking-tight text-ink desktop:text-24"
    >
      결과 공유하기
    </h2>
    <div class="mt-5 rounded-2xl bg-page p-5 desktop:p-6">
      <p class="text-15 leading-relaxed text-ink-body desktop:text-16">
        링크에는 유형 코드와 태그 두 개만 담겨요.<br />이름이나 답변은 담기지 않아요.
      </p>
      <span
        data-testid="result-share-url"
        class="mt-2.5 block font-mono text-13 break-all text-ink-sub select-all"
        >{{ copyUrl }}</span
      >
      <!-- 새 탭 열기는 화면 이동 상태를 넘기지 못해 미리보기를 조회로 세므로, 주소 링크 대신 버튼으로 연다 -->
      <button
        data-testid="result-share-preview"
        type="button"
        class="mt-2.5 inline-flex text-14 font-bold text-brand underline underline-offset-4 focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus"
        @click="openPreview"
      >
        친구가 보는 화면 미리보기 →
      </button>
      <div class="mt-4.5 flex flex-wrap gap-2.5">
        <BaseButton data-testid="result-share" variant="secondary" @click="shareLink"
          >공유하기</BaseButton
        >
        <BaseButton data-testid="result-copy-link" variant="secondary" @click="copyLink()"
          >링크 복사</BaseButton
        >
        <BaseButton
          data-testid="result-share-image"
          variant="secondary"
          @pointerdown="warmImage"
          @focus="warmImage"
          @click="shareImage"
          >이미지 공유</BaseButton
        >
      </div>
    </div>

    <!-- 화면 고정 공유 자리 (목업 오른쪽 아래 [공유하기]). 결과 화면에서만 그린다.
         이미지 공유(MVP-T07)도 화면 고정이라 [공유하기] 왼쪽에 둔다 -->
    <div
      class="fixed right-4 bottom-4 z-10 flex items-center gap-2 desktop:right-7 desktop:bottom-7"
    >
      <button
        data-testid="result-share-image"
        type="button"
        aria-label="결과 이미지 공유"
        class="inline-flex h-13 items-center rounded-full border-2 border-brand-line bg-surface px-5 text-16 font-semibold text-ink shadow-pop hover:opacity-90 focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus"
        @pointerdown="warmImage"
        @focus="warmImage"
        @click="shareImage"
      >
        이미지 공유
      </button>
      <button
        data-testid="result-share"
        type="button"
        aria-label="결과 공유하기"
        class="inline-flex h-13 items-center gap-2 rounded-full bg-ink px-5.5 text-16 font-semibold text-white shadow-pop hover:opacity-90 focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus"
        @click="shareLink"
      >
        <svg width="18" height="18" viewBox="0 0 20 20" aria-hidden="true">
          <path
            d="M10 13V3m-4 4 4-4 4 4M4 11v5h12v-5"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </svg>
        공유하기
      </button>
    </div>
  </section>
</template>
