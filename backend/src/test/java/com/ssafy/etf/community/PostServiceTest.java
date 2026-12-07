package com.ssafy.etf.community;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

	@Mock
	private PostMapper postMapper;

	private PostService postService;

	@BeforeEach
	void setUp() {
		postService = new PostService(postMapper);
	}

	@Test
	@DisplayName("조회 결과가 없으면 items가 비어 있고 hasNext가 false다")
	void emptyResult() {
		given(postMapper.findPosts(0, 10)).willReturn(List.of());
		given(postMapper.countPosts()).willReturn(0L);

		PostListResponse response = postService.getPostList(0, 10);

		assertThat(response.items()).isEmpty();
		assertThat(response.page().hasNext()).isFalse();
		assertThat(response.page().totalCount()).isEqualTo(0L);
	}

	@Test
	@DisplayName("게시글 항목에 제목·닉네임·캐릭터유형·작성일·댓글수가 포함된다")
	void requiredFields() {
		PostRow row = new PostRow();
		row.setId(1L);
		row.setTitle("게시글 제목");
		row.setAuthorNickname("닉네임");
		row.setCharacterType("S-M-I");
		// DB에 UTC로 저장된 시각 (ERD 10줄). 10:00 UTC → 19:00 KST(+09:00)
		row.setCreatedAt(LocalDateTime.of(2026, 12, 7, 10, 0, 0));
		row.setCommentCount(3);
		given(postMapper.findPosts(0, 10)).willReturn(List.of(row));
		given(postMapper.countPosts()).willReturn(1L);

		PostListResponse response = postService.getPostList(0, 10);

		assertThat(response.items()).hasSize(1);
		PostSummaryItem item = response.items().get(0);
		assertThat(item.id()).isEqualTo(1L);
		assertThat(item.title()).isEqualTo("게시글 제목");
		assertThat(item.authorNickname()).isEqualTo("닉네임");
		assertThat(item.characterType()).isEqualTo("S-M-I");
		assertThat(item.createdAt()).isEqualTo(OffsetDateTime.of(2026, 12, 7, 19, 0, 0, 0, ZoneOffset.ofHours(9)));
		assertThat(item.commentCount()).isEqualTo(3);
	}

	@Test
	@DisplayName("상장폐지 ETF 태그가 있는 글은 etfIsDelisted가 true다")
	void delistedEtf() {
		PostRow row = new PostRow();
		row.setId(1L);
		row.setTitle("제목");
		row.setCreatedAt(LocalDateTime.now());
		row.setEtfTicker("000000");
		row.setEtfIsDelisted(true);
		given(postMapper.findPosts(0, 10)).willReturn(List.of(row));
		given(postMapper.countPosts()).willReturn(1L);

		PostListResponse response = postService.getPostList(0, 10);

		assertThat(response.items().get(0).etfIsDelisted()).isTrue();
	}

	@Test
	@DisplayName("요청한 size로 Mapper를 호출한다")
	void passesSizeToMapper() {
		given(postMapper.findPosts(0, 10)).willReturn(List.of());
		given(postMapper.countPosts()).willReturn(0L);

		postService.getPostList(0, 10);

		verify(postMapper).findPosts(0, 10);
	}
}
