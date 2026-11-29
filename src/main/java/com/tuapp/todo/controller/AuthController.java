package com.tuapp.todo.controller;

import com.tuapp.todo.dto.LoginRequestDTO;
import com.tuapp.todo.dto.LoginResponseDTO;
import com.tuapp.todo.dto.RegisterRequestDTO;
import com.tuapp.todo.dto.UserResponseDTO;
import com.tuapp.todo.dto.RefreshRequestDTO;
import com.tuapp.todo.service.AuthService;
import com.tuapp.todo.service.UserService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final UserService userService;

    public AuthController(AuthService authService, UserService userService) {
        this.authService = authService;
        this.userService = userService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> login(@RequestBody @Valid LoginRequestDTO dto) {
        return ResponseEntity.ok(authService.login(dto));
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponseDTO> register(@RequestBody @Valid RegisterRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.register(dto));
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponseDTO> refresh(@RequestBody @Valid RefreshRequestDTO dto) {
        return ResponseEntity.ok(authService.refresh(dto));
    }

    /**
     * 204 whether or not the token existed: the response does not reveal if it was valid
     * (same idea as RFC 7009 token revocation, which answers 200 for invalid tokens too).
     * @param dto
     * @return
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody @Valid RefreshRequestDTO dto) {
        authService.logout(dto);
        return ResponseEntity.noContent().build();
    }
    
}
