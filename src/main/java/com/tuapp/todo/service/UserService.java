package com.tuapp.todo.service;

import com.tuapp.todo.dto.RegisterRequestDTO;
import com.tuapp.todo.dto.UserResponseDTO;
import com.tuapp.todo.dto.AdminUserResponseDTO;
import com.tuapp.todo.model.User;
import com.tuapp.todo.repository.UserRepository;
import com.tuapp.todo.exception.EmailAlreadyExistsException;

import org.springframework.stereotype.Service;

import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Locale;
import java.util.List;
import java.util.Optional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(normalizeEmail(email));
    }

    public UserResponseDTO register(RegisterRequestDTO dto) {
        String email = normalizeEmail(dto.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException("Email already registered");
        }

        User user = new User();
        user.setName(dto.getName().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));

        return new UserResponseDTO(userRepository.save(user));
    }

    public List<AdminUserResponseDTO> findAll() {
        return userRepository.findAll().stream().map(AdminUserResponseDTO::new).toList();
    }

}
