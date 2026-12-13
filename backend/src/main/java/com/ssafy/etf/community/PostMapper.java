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

	/**
	 * 댓글 쓰기 전에 삭제되지 않은 글 행을 FOR SHARE로 읽는다. 글 삭제의 FOR UPDATE와 겹치면 그 커밋을 기다린다 (ERD 6절)
	 *
	 * @return 글이 있으면 글 id
	 */
	Optional<Long> lockPostForCommentWrite(
		@Param("postId")
		long postId);

	/** 글을 넣고 만들어진 id를 {@code row}에 채운다 */
	void insertPost(NewPostRow row);

	Optional<PostDetailRow> findPostById(
		@Param("postId")
		long postId);
}
