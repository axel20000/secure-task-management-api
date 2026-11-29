package com.tuapp.todo.dto;

import com.tuapp.todo.model.User;

import java.time.LocalDateTime;

public class UserResponseDTO {

    private final long id;
    private final String email;
    private final String name;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    public UserResponseDTO(User user) {
        id = user.getId();
        email = user.getEmail();
        name = user.getName();
        createdAt = user.getCreatedAt();
        updatedAt = user.getUpdatedAt();
    }
    
    public long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

}