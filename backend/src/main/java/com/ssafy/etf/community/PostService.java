package com.ssafy.etf.community;

import org.springframework.stereotype.Service;

@Service
public class PostService {

	private final PostMapper postMapper;

	public PostService(PostMapper postMapper) {
		this.postMapper = postMapper;
	}

	public PostListResponse getPostList(int page) {
		return null;
	}
}
