package com.ssafy.etf.community;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.etf.EtfSelection;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;
import com.ssafy.etf.global.pagination.PageInfo;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.member.MemberPageMapper;

@Service
public class PostService {

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);
	private static final String ETF_TICKER_FIELD = "etfTicker";
	private static final String ETF_NOT_SELECTABLE = "ETF_NOT_SELECTABLE";

	private final PostMapper postMapper;
	private final MemberPageMapper memberPageMapper;
	private final EtfSelection etfSelection;
	private final Clock clock;

	public PostService(PostMapper postMapper, MemberPageMapper memberPageMapper, EtfSelection etfSelection,
		Clock clock) {
		this.postMapper = postMapper;
		this.memberPageMapper = memberPageMapper;
		this.etfSelection = etfSelection;
		this.clock = clock;
	}

	public PostListResponse getPostList(int page, int size) {
		int offset = page * size;
		List<PostRow> rows = postMapper.findPosts(offset, size);
		long totalCount = postMapper.countPosts();
		boolean hasNext = (long)(page + 1) * size < totalCount;
		List<PostSummaryItem> items = rows.stream().map(this::toSummaryItem).toList();
		return new PostListResponse(items, new PageInfo(page, size, hasNext, totalCount));
	}

	public PostDetailItem getPostDetail(long postId, Long memberId) {
		PostDetailRow row = postMapper.findPostById(postId)
			.orElseThrow(() -> new PostNotFoundException(postId));
		Long authorId = row.getMemberId();
		boolean isOwner = memberId != null && memberId.equals(authorId);
		// 팔로우 버튼을 둘 수 없는 글(비회원·본인 글·탈퇴한 작성자)은 팔로우를 조회하지 않는다 (MVP-C18)
		Boolean authorFollowing = memberId == null || authorId == null || isOwner
			? null
			: memberPageMapper.isFollowing(memberId, authorId);
		return toDetailItem(row, isOwner, authorFollowing);
	}

	public PostListResponse getMemberPosts(long memberId, int page, int size) {
		List<PostRow> rows = postMapper.findMemberPosts(memberId, (long)page * size, size);
		long totalCount = postMapper.countMemberPosts(memberId);
		return new PostListResponse(rows.stream().map(this::toSummaryItem).toList(),
			new PageInfo(page, size, ((long)page + 1) * size < totalCount, totalCount));
	}

	public FollowingPostListResponse getFollowingPosts(long memberId, int page, int size) {
		List<PostRow> rows = postMapper.findFollowingPosts(memberId, (long)page * size, size);
		long totalCount = postMapper.countFollowingPosts(memberId);
		long followingCount = postMapper.countFollowings(memberId);
		return new FollowingPostListResponse(rows.stream().map(this::toSummaryItem).toList(),
			new PageInfo(page, size, ((long)page + 1) * size < totalCount, totalCount), followingCount);
	}

	/**
	 * 글을 저장하고 만든 글을 돌려준다 (MVP-C03). 제목·본문은 요청에서 이미 정리·검증했다.
	 * 작성 빈도 제한과 중복 방지는 두지 않는다.
	 *
	 * @throws BusinessException 새 태그가 고를 수 없는 ETF면 {@code INVALID_INPUT}({@code ETF_NOT_SELECTABLE}),
	 *     작성자가 그사이 탈퇴했으면 {@code MEMBER_NOT_FOUND}
	 */
	@Transactional
	public PostDetailItem createPost(long memberId, PostCreateRequest request) {
		String etfTicker = request.etfTicker();
		if (etfTicker != null) {
			requireSelectable(etfTicker);
		}
		LocalDateTime createdAt = nowUtc();
		NewPostRow row = new NewPostRow(memberId, request.title(), request.content(), etfTicker, createdAt);
		try {
			postMapper.insertPost(row);
		} catch (DataIntegrityViolationException ex) {
			// 토큰은 아직 유효한데 작성자가 그사이 탈퇴했다(fk_post_member)
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "작성자 회원이 없습니다.", ex);
		}
		return getPostDetail(row.getId(), memberId);
	}

	/**
	 * 작성자 본인이 글의 제목·본문·태그를 바꾼다 (MVP-C04). 글 행을 잠근 채 확인하고 저장한다.
	 * 기존 태그를 그대로 두면 상장폐지됐어도 받고, 새로 붙이거나 바꾸는 태그만 상장 ETF인지 확인한다.
	 *
	 * @throws PostNotFoundException 없거나 삭제된 글 (남의 글이어도 404가 먼저다)
	 * @throws BusinessException 작성자가 아니거나 작성자가 탈퇴한 글이면 {@code FORBIDDEN},
	 *     새 태그가 고를 수 없는 ETF면 {@code INVALID_INPUT}({@code ETF_NOT_SELECTABLE})
	 */
	@Transactional
	public PostDetailItem updatePost(long postId, long memberId, PostUpdateRequest request) {
		PostEditTarget post = postMapper.lockPostForUpdate(postId)
			.orElseThrow(() -> new PostNotFoundException(postId));
		if (post.getMemberId() == null || post.getMemberId() != memberId) {
			throw new BusinessException(CommonErrorCode.FORBIDDEN, "작성자만 게시글을 수정할 수 있습니다. postId=" + postId);
		}
		String etfTicker = request.etfTicker();
		if (etfTicker != null && !etfTicker.equals(post.getEtfTicker())) {
			requireSelectable(etfTicker);
		}
		postMapper.updatePost(postId, request.title(), request.content(), etfTicker, nowUtc());
		return getPostDetail(postId, memberId);
	}

	private void requireSelectable(String etfTicker) {
		if (!etfSelection.isSelectable(etfTicker)) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "고를 수 없는 ETF입니다: " + etfTicker,
				Map.of(BusinessException.ERRORS, List.of(new FieldErrorResponse(ETF_TICKER_FIELD, ETF_NOT_SELECTABLE,
					"상장 ETF만 태그로 고를 수 있습니다."))));
		}
	}

	/** DB에는 UTC로 마이크로초까지 저장한다 (ERD) */
	private LocalDateTime nowUtc() {
		Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
		return LocalDateTime.ofInstant(now, ZoneOffset.UTC);
	}

	/**
	 * 작성자 본인만 글을 소프트 삭제한다 (MVP-C05). 역할과 관계없이 본인인지만 보고, 작성자가 탈퇴한 글은 누구도 지울 수 없다.
	 * 글 행을 잠근 채 확인하고 지워, 같은 글의 댓글 쓰기는 삭제 뒤 POST_NOT_FOUND가 된다 (ERD 6절)
	 */
	@Transactional
	public void deletePost(long postId, long memberId) {
		PostAuthorRow post = postMapper.lockPostForDelete(postId)
			.orElseThrow(() -> new PostNotFoundException(postId));
		if (post.getMemberId() == null || post.getMemberId() != memberId) {
			throw new BusinessException(CommonErrorCode.FORBIDDEN,
				"작성자만 게시글을 삭제할 수 있습니다. postId=" + postId);
		}
		postMapper.softDeletePost(postId);
	}

	private PostSummaryItem toSummaryItem(PostRow row) {
		return new PostSummaryItem(
			row.getId(),
			row.getTitle(),
			row.getMemberId(),
			row.getAuthorNickname(),
			row.getCharacterType(),
			row.getCreatedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST),
			row.getCommentCount(),
			row.getEtfTicker(),
			row.getEtfIsDelisted());
	}

	private PostDetailItem toDetailItem(PostDetailRow row, boolean isOwner, Boolean authorFollowing) {
		return new PostDetailItem(
			row.getId(),
			row.getTitle(),
			row.getContent(),
			row.getMemberId(),
			row.getAuthorNickname(),
			row.getCharacterType(),
			row.getCreatedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST),
			row.getUpdatedAt() != null ? row.getUpdatedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST) : null,
			isOwner,
			row.getCommentCount(),
			row.getEtfTicker(),
			row.getEtfIsDelisted(),
			authorFollowing);
	}
}
