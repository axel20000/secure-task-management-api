package com.tuapp.todo.controller;

import com.tuapp.todo.dto.TaskRequestDTO;
import com.tuapp.todo.dto.TaskResponseDTO;
import com.tuapp.todo.service.TaskService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import jakarta.validation.Valid;

import java.util.List;

@RestController
@RequestMapping("/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    private long getUserId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    @GetMapping
    public List<TaskResponseDTO> getAll(/** @PathVariable Long userId **/@AuthenticationPrincipal Jwt jwt) {
        return taskService.findAllByUser(getUserId(jwt));
    }

    @GetMapping("/{taskId}")
    public ResponseEntity<TaskResponseDTO> getById(/** @PathVariable Long userId, **/@AuthenticationPrincipal Jwt jwt, @PathVariable Long taskId) {
        return ResponseEntity.ok(taskService.findById(getUserId(jwt), taskId));
    }

    @PostMapping
    public ResponseEntity<TaskResponseDTO> create(/** @PathVariable Long userId, **/@AuthenticationPrincipal Jwt jwt, @RequestBody @Valid TaskRequestDTO dto) {
        TaskResponseDTO created = taskService.create(getUserId(jwt), dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{taskId}")
    public ResponseEntity<TaskResponseDTO> update(/** @PathVariable Long userId, **/@AuthenticationPrincipal Jwt jwt, @PathVariable Long taskId, @RequestBody @Valid TaskRequestDTO dto) {
        return ResponseEntity.ok(taskService.update(getUserId(jwt), taskId, dto));
    }

    @DeleteMapping("/{taskId}")
    public ResponseEntity<Void> delete(/** @PathVariable Long userId, **/@AuthenticationPrincipal Jwt jwt, @PathVariable Long taskId) {
        taskService.delete(getUserId(jwt), taskId);
        return ResponseEntity.noContent().build();
    }
}
