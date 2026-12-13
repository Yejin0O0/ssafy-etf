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
}
