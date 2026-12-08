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

	Optional<PostDetailRow> findPostById(
		@Param("postId")
		long postId);
}
