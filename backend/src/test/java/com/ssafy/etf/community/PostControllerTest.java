package com.ssafy.etf.community;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.global.pagination.PageInfo;

@WebMvcTest(PostController.class)
class PostControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PostService postService;

	@Test
	@DisplayName("인증 없이 게시글 목록을 조회할 수 있다")
	void getPostListWithoutAuth() throws Exception {
		given(postService.getPostList(0)).willReturn(
			new PostListResponse(List.of(), new PageInfo(0, 10, false, 0L)));

		mockMvc.perform(get("/api/v1/posts"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("page가 음수이면 400을 반환한다")
	void negativePageReturnsBadRequest() throws Exception {
		mockMvc.perform(get("/api/v1/posts").param("page", "-1"))
			.andExpect(status().isBadRequest());
	}
}
