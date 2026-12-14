package com.ssafy.etf.community;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CommentMapper {

	/** 삭제되지 않은 글의 삭제되지 않은 댓글. 작성 시각 오름차순, 같으면 ID 오름차순 (MVP-C06) */
	List<CommentRow> findComments(
		@Param("postId")
		long postId);

	/** 댓글을 넣고 만들어진 id를 {@code row}에 채운다 */
	void insertComment(NewCommentRow row);

	/** 방금 쓴 댓글을 목록과 같은 항목으로 읽는다 */
	Optional<CommentRow> findComment(
		@Param("commentId")
		long commentId);

	/** 삭제할 댓글을 FOR UPDATE로 잠가 읽는다. 그 글의 삭제되지 않은 댓글만 찾는다 (MVP-C09) */
	Optional<CommentAuthorRow> lockCommentForDelete(
		@Param("postId")
		long postId,
		@Param("commentId")
		long commentId);

	/** 댓글을 소프트 삭제한다 (MVP-C09) */
	void softDeleteComment(
		@Param("commentId")
		long commentId);
}
