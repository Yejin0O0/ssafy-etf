package com.ssafy.etf.community;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CommentMapper {

	/** 삭제되지 않은 글의 삭제되지 않은 댓글. 작성 시각 오름차순, 같으면 ID 오름차순 (MVP-C06) */
	List<CommentRow> findComments(
		@Param("postId")
		long postId);
}
