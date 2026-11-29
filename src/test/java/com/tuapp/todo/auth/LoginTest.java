package com.tuapp.todo.auth;


import com.tuapp.todo.repository.UserRepository;
import com.tuapp.todo.support.AuthTestSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 *
 */
@SpringBootTest
@AutoConfigureMockMvc
class LoginTest {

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


	private static String PASSWORD = "password123";

	private String registeredEmail() throws Exception {
		String email = UUID.randomUUID() + "@test.example";
		auth.register(email, "Login Test", PASSWORD)
				.andExpect(status().isCreated());
		return email;
	}

	@Test
	void login_withWrongPassword_returns401() throws Exception {
		String email = registeredEmail();

		auth.login(email, "wrong-password")
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value("Invalid credentials"));
	}

	/** Same status and message as a wrong password: the response must not reveal which email exists **/
	@Test
	void login_withUnknownEmail_returnsTheSame401() throws Exception {
		auth.login(UUID.randomUUID()+"@test.example", "some-password")
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value("Invalid credentials"));
	}

	@Test
	void login_isCaseInsensitiveOnEmail() throws Exception {
		String email = registeredEmail();

		auth.login(email.toUpperCase(), PASSWORD)
				.andExpect(status().isOk());
	}

	@Test
	void login_withBlankFields_returns400() throws Exception {
		auth.login("", "")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.length()").value(2));
	}

	@Test
	void login_responseContainsBothTokensAndExpiration() throws Exception {
		String email = registeredEmail();

		auth.login(email, PASSWORD)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andExpect(jsonPath("$.refreshToken").isNotEmpty())
				//This hardcoded number should change in the future according to real the value from environment/properties variable
				.andExpect(jsonPath("$.expiresInMinutes").value(15));
	}

}
