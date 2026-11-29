package com.tuapp.todo.dto;

public class LoginResponseDTO {

    private final String token;
    private final String refreshToken;
    private final long expiresInMinutes;

    public LoginResponseDTO(String token, String refreshToken, long expiresInMinutes) {
        this.token = token;
        this.refreshToken = refreshToken;
        this.expiresInMinutes = expiresInMinutes;
    }
    
    public String getToken() {
        return token;
    }

    public String getRefreshToken() {
        return refreshToken;
    }

    public long getExpiresInMinutes() {
        return expiresInMinutes;
    }

}