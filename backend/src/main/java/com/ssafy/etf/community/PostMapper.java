package com.ssafy.etf.community;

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

	Optional<PostDetailRow> findPostById(
		@Param("postId")
		long postId);

	/**
	 * 삭제되지 않은 글 행을 {@code FOR UPDATE}로 잠가 읽는다. 댓글 쓰기의 {@code FOR SHARE} 읽기는 삭제가 끝날 때까지 기다린다
	 * (ERD 6절, MVP-C05~C09 공통)
	 */
	Optional<PostAuthorRow> lockPostForDelete(
		@Param("postId")
		long postId);

	/** {@code deleted_at}을 기록한다. 댓글 행은 지우지 않고 글의 삭제 상태로 가린다 */
	void softDeletePost(
		@Param("postId")
		long postId);
}
