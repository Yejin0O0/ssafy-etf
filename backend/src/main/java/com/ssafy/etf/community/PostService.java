package com.ssafy.etf.community;

import java.time.ZoneOffset;
import java.util.List;

import org.springframework.stereotype.Service;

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
		List<PostSummaryItem> items = rows.stream().map(this::toItem).toList();
		return new PostListResponse(items, new PageInfo(page, size, hasNext, totalCount));
	}

	private PostSummaryItem toItem(PostRow row) {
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
}
