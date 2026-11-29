package com.tuapp.todo.security;


import com.tuapp.todo.model.Role;
import com.tuapp.todo.repository.UserRepository;
import com.tuapp.todo.support.AuthTestSupport;
import com.tuapp.todo.support.MutableClock;
import com.tuapp.todo.support.TestClockConfig;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import static org.hamcrest.Matchers.containsString;


/**
 * Token lifetimes, tested by moving the application's Clock.
 * Refresh tokens expire by OUR code, so advancing the clock is enough.
 * Access tokens are checked by Spring's JwtDecoder, which reads the
 * real system clock, so we test them by issuing the token in the past.
 *
 * Integration test: full application context + MockMvc (no real HTTP server,
 * but the whole Spring Security filter chain runs). Tokens come from the real /auth/login,
 * so the "roles" claim, the JwtAuthenticationConverter and @PreAuthorize are all exercised together.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class TokenExpirationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private MutableClock clock;

	@Value("${app.jwt.expiration-minutes}")
	private long accessTokenMinutes;

	@Value("${app.refresh-token.expiration-days}")
	private long refreshTokenDays;


	private AuthTestSupport auth;

	@BeforeEach
	void setUp() {
		clock.set(Instant.now()); // the clock is shared by every test of this class
		auth = new AuthTestSupport(mockMvc, userRepository, passwordEncoder);
	}

	@Test
	void accessToken_issuedLongAgo_isRejectedWith401() throws Exception {
		// Spring tolerates 60 s of clock skew, so go clearly past the lifetime
		clock.set( Instant.now().minus(Duration.ofMinutes(accessTokenMinutes + 5)) );
		String expiredToken = auth.loginAs(Role.USER).accessToken();

		mockMvc.perform( get("/tasks").header("Authorization", "Bearer " + expiredToken) )
				.andExpect( status().isUnauthorized() )
				.andExpect( header().string("WWW-Authenticate", containsString("invalid_token")) );
	}

	@Test
	void refreshToken_justBeforeItsLifetimeEnds_stillWorks() throws Exception {
		AuthTestSupport.Tokens tokens = auth.loginAs(Role.USER);

		clock.advance(Duration.ofDays(refreshTokenDays).minusHours(1));

		auth.refreshOk(tokens.refreshToken());
	}

	@Test
	void refreshToken_afterItsLifetimeEnds_isRejectedWith401() throws Exception {
		AuthTestSupport.Tokens tokens = auth.loginAs(Role.USER);

		clock.advance(Duration.ofDays(refreshTokenDays).plusHours(1));

		auth.refresh(tokens.refreshToken())
				.andExpect(status().isUnauthorized());
	}

	@Test
	void userComesBackAfterTheAccessTokenExpired_refreshGivesAWorkingOne() throws Exception {
		// Logged in 20 minutes ago: the access token is already expired,
		// the refresh token is fine
		clock.set(Instant.now().minus(Duration.ofMinutes(accessTokenMinutes + 5)));

		AuthTestSupport.Tokens oldTokens = auth.loginAs(Role.USER);

		mockMvc.perform( get("/tasks").header("Authorization", "Bearer " + oldTokens.accessToken()) )
				.andExpect( status().isUnauthorized() );

		clock.set(Instant.now()); // the user is back

		AuthTestSupport.Tokens refreshedTokens = auth.refreshOk(oldTokens.refreshToken());

		mockMvc.perform( get("/tasks").header("Authorization", "Bearer " + refreshedTokens.accessToken()) )
				.andExpect( status().isOk() );
	}


}
