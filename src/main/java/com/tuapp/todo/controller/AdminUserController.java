package com.tuapp.todo.controller;

import com.tuapp.todo.dto.AdminUserResponseDTO;
import com.tuapp.todo.service.UserService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/users")
// Evaluated before any method of this class runs; requires authority ROLE_ADMIN
// Needs @EnableMethodSecurity (already on SecurityConfig), otherwise it would be ignored silently.
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public List<AdminUserResponseDTO> getAll() {
        return userService.findAll();
    }

}
