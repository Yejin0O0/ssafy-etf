package com.ssafy.etf.community;

import java.time.ZoneOffset;
import java.util.List;

import org.springframework.stereotype.Service;

import com.ssafy.etf.global.pagination.PageInfo;

@Service
public class PostService {

	private static final int PAGE_SIZE = 10;
	private static final ZoneOffset KST = ZoneOffset.ofHours(9);

	private final PostMapper postMapper;

	public PostService(PostMapper postMapper) {
		this.postMapper = postMapper;
	}

	public PostListResponse getPostList(int page) {
		int offset = page * PAGE_SIZE;
		List<PostRow> rows = postMapper.findPosts(offset, PAGE_SIZE);
		long totalCount = postMapper.countPosts();
		boolean hasNext = (long)(page + 1) * PAGE_SIZE < totalCount;
		List<PostSummaryItem> items = rows.stream().map(this::toItem).toList();
		return new PostListResponse(items, new PageInfo(page, PAGE_SIZE, hasNext, totalCount));
	}

	private PostSummaryItem toItem(PostRow row) {
		return new PostSummaryItem(
			row.getId(),
			row.getTitle(),
			row.getAuthorNickname(),
			row.getCharacterType(),
			row.getCreatedAt().atOffset(KST),
			row.getCommentCount(),
			row.getEtfTicker(),
			row.getEtfIsDelisted());
	}
}
