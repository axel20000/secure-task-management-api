package com.tuapp.todo.dto;

import com.tuapp.todo.model.User;
import com.tuapp.todo.model.Role;

import java.time.LocalDateTime;

public class AdminUserResponseDTO {

    private final long id;
    private final String email;
    private final String name;
    private final Role role;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;

    public AdminUserResponseDTO(User user) {
        id = user.getId();
        email = user.getEmail();
        name = user.getName();
        role = user.getRole();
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

    public Role getRole() {
        return role;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

}