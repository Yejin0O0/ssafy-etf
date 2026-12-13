package com.ssafy.etf.community;

import java.time.ZoneOffset;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.pagination.PageInfo;

@Service
public class PostService {

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	private final PostMapper postMapper;

	public PostService(PostMapper postMapper) {
		this.postMapper = postMapper;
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
		boolean isOwner = memberId != null && memberId.equals(row.getMemberId());
		return toDetailItem(row, isOwner);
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
			row.getAuthorNickname(),
			row.getCharacterType(),
			row.getCreatedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST),
			row.getCommentCount(),
			row.getEtfTicker(),
			row.getEtfIsDelisted());
	}

	private PostDetailItem toDetailItem(PostDetailRow row, boolean isOwner) {
		return new PostDetailItem(
			row.getId(),
			row.getTitle(),
			row.getContent(),
			row.getAuthorNickname(),
			row.getCharacterType(),
			row.getCreatedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST),
			row.getUpdatedAt() != null ? row.getUpdatedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST) : null,
			isOwner,
			row.getCommentCount(),
			row.getEtfTicker(),
			row.getEtfIsDelisted());
	}
}
