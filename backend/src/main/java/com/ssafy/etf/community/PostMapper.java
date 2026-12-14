package com.ssafy.etf.community;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PostMapper {

	List<PostRow> findPosts(
		@Param("offset")
		int offset,
		@Param("size")
		int size);

	long countPosts();

	List<PostRow> findMemberPosts(
		@Param("memberId")
		long memberId,
		@Param("offset")
		long offset,
		@Param("size")
		int size);

	long countMemberPosts(long memberId);

	/** 커뮤니티 팔로잉 탭: 회원이 지금 팔로우 중인 회원의 삭제되지 않은 글 (MVP-C20) */
	List<PostRow> findFollowingPosts(
		@Param("memberId")
		long memberId,
		@Param("offset")
		long offset,
		@Param("size")
		int size);

	long countFollowingPosts(long memberId);

	/** 회원이 지금 팔로우 중인 회원 수. 탈퇴한 회원은 follow 행이 없어 빠진다 */
	long countFollowings(long memberId);

	/** 삭제되지 않은 글이 있으면 true */
	boolean existsPost(
		@Param("postId")
		long postId);

	/** 글을 넣고 만들어진 id를 {@code row}에 채운다 */
	void insertPost(NewPostRow row);

	/** 삭제되지 않은 글 행을 FOR UPDATE로 잠가 읽는다. 수정 권한·기존 태그 확인용 */
	Optional<PostEditTarget> lockPostForUpdate(
		@Param("postId")
		long postId);

	/** 제목·본문·태그와 수정 시각(UTC)을 바꾼다 */
	void updatePost(
		@Param("postId")
		long postId,
		@Param("title")
		String title,
		@Param("content")
		String content,
		@Param("etfTicker")
		String etfTicker,
		@Param("updatedAt")
		LocalDateTime updatedAt);

	Optional<PostDetailRow> findPostById(
		@Param("postId")
		long postId);

	/**
	 * 삭제되지 않은 글 행을 {@code FOR UPDATE}로 잠가 읽는다 (ERD 6절, MVP-C05~C09 공통).
	 * 삭제 뒤 댓글이 저장되지 않으려면 댓글 작성·수정·삭제도 같은 트랜잭션에서 글 행을 {@code FOR SHARE}로 읽어
	 * {@code deleted_at}을 확인해야 한다. {@link #existsPost}처럼 잠그지 않는 읽기로는 이 순서가 지켜지지 않는다
	 */
	Optional<PostAuthorRow> lockPostForDelete(
		@Param("postId")
		long postId);

	/** {@code deleted_at}을 기록한다. 댓글 행은 지우지 않고 글의 삭제 상태로 가린다 */
	void softDeletePost(
		@Param("postId")
		long postId);

	/**
	 * 댓글 작성·수정·삭제 전에 글 행을 FOR SHARE로 읽는다. 글 삭제의 FOR UPDATE가 끝나길 기다렸다가 삭제된 상태를 본다 (ERD 6절,
	 * MVP-C05~C09 공통). 트랜잭션 안에서 불러야 잠금이 유지된다
	 *
	 * @return 삭제되지 않은 글이면 글 ID
	 */
	Optional<Long> lockPostForCommentWrite(
		@Param("postId")
		long postId);
}
