package com.tuapp.todo.security;


import com.tuapp.todo.model.Role;
import com.tuapp.todo.repository.UserRepository;
import com.tuapp.todo.support.AuthTestSupport;
import com.tuapp.todo.support.AuthTestSupport.Tokens;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Deliberately NOT @Transactional: a test-level transaction would make all
 * the "requests" of a test share one persistence context, which does not happen in production (one per request)
 * and the reuse-detection test would fail fail even with correct code.
 * Each test creates its own random user, so no cleanup is needed.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RefreshTokenFlowTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;


	private AuthTestSupport auth;

	@BeforeEach
	void setUp() {
		auth = new AuthTestSupport(mockMvc, userRepository, passwordEncoder);
	}


	@Test
	void login_returnsAccessAndRefreshToken() throws Exception {
		Tokens tokens = auth.loginAs(Role.USER);
		assertThat(tokens.accessToken()).isNotBlank();
		assertThat(tokens.refreshToken()).isNotBlank();
	}

	@Test
	void refresh_returnsNewPair() throws Exception {
		Tokens first = auth.loginAs(Role.USER);

		Tokens second = auth.refreshOk(first.refreshToken());

		// Rotation: the refresh token must change on every use.

		assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
		assertThat(second.accessToken()).isNotBlank();
	}

	@Test
	void refresh_newAccessTokenIsAccepted() throws Exception {
		Tokens first = auth.loginAs(Role.USER);
		Tokens second = auth.refreshOk(first.refreshToken());

		mockMvc.perform(get("/tasks")
						.header("Authorization", "Bearer " + second.accessToken()))
				.andExpect(status().isOk());
	}

	@Test
	void refresh_reusingConsumedToken_returns401() throws Exception {
		Tokens first = auth.loginAs(Role.USER);
		auth.refreshOk(first.refreshToken());

		auth.refresh(first.refreshToken())
				.andExpect(status().isUnauthorized());
	}

	/**
	 * Reuse detection (RFC 9700): presenting an already-consumed token means
	 * it may have leaked, so the token issued by the legitimate refresh must be revoked too.
	 * This only works if the revocation is committed even though the request ends in an
	 * exception (noRollbackFor in RefreshTokenService).
	 * @throws Exception
	 */
	@Test
	void refresh_afterReuseDetected_newerTokenIsRevokedToo() throws Exception {
		Tokens first = auth.loginAs(Role.USER);
		Tokens second = auth.refreshOk(first.refreshToken());

		auth.refresh(first.refreshToken())
				.andExpect(status().isUnauthorized());

		auth.refresh(second.refreshToken())
				.andExpect(status().isUnauthorized());
	}

	@Test
	void refresh_withoutUnkownToken_returns401() throws Exception {
		auth.refresh("this-token-does-not-exist")
				.andExpect(status().isUnauthorized());
	}

	@Test
	void refresh_withBlankToken_returns400WtihFieldError() throws Exception {
		mockMvc.perform(post("/auth/refresh")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("refreshToken"));
	}

	@Test
	void logout_revokesRefreshToken() throws Exception {
		Tokens tokens = auth.loginAs(Role.USER);

		auth.logout(tokens.refreshToken())
				.andExpect(status().isNoContent());

		auth.refresh(tokens.refreshToken())
				.andExpect(status().isUnauthorized());
	}

	@Test
	void logout_isIdempotentAndDoesNotRevealInvalidTokens() throws Exception {
		Tokens tokens = auth.loginAs(Role.USER);

		auth.logout(tokens.refreshToken()).andExpect(status().isNoContent());

		auth.logout(tokens.refreshToken()).andExpect(status().isNoContent());

		auth.logout("garbage").andExpect(status().isNoContent());
	}

}
