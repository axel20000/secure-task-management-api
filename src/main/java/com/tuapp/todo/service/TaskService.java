package com.tuapp.todo.service;

import com.tuapp.todo.dto.TaskRequestDTO;
import com.tuapp.todo.dto.TaskResponseDTO;
import com.tuapp.todo.model.Task;
import com.tuapp.todo.model.User;
import com.tuapp.todo.repository.TaskRepository;
import com.tuapp.todo.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;

    public TaskService(TaskRepository taskRepository, UserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NoSuchElementException("User not found with id " + userId));
    }

    private Task findTaskForUser(Long userId, Long taskId) {
        return taskRepository.findByIdAndUserId(taskId, userId)
                .orElseThrow(() -> new NoSuchElementException("Task not found with id " + taskId + " for User " + userId));
    }

    public List<TaskResponseDTO> findAllByUser(Long userId) {
        findUser(userId);
        return taskRepository.findByUserId(userId).stream()
                .map(TaskResponseDTO::new)
                .toList();
        //return taskRepository.findAll();
    }

    public TaskResponseDTO findById(Long userId, Long taskId) {
        return new TaskResponseDTO(findTaskForUser(userId, taskId));
        //return taskRepository.findById(id)
        //        .orElseThrow(() -> new NoSuchElementException("Task not found with id " + id));
    }

    public TaskResponseDTO create(Long userId, TaskRequestDTO dto) {
        User user = findUser(userId);
        Task task = new Task();

        task.setTitle(dto.getTitle());
        task.setDescription(dto.getDescription());
        //task.setCompleted(dto.isCompleted());
        task.setCompleted(false);
        task.setUser(user);
        return new TaskResponseDTO(taskRepository.save(task));
        //return taskRepository.save(task);
    }

    public TaskResponseDTO update(Long userId, Long taskId, TaskRequestDTO dto) {
        Task existing = findTaskForUser(userId, taskId);

        existing.setTitle(dto.getTitle());
        existing.setDescription(dto.getDescription());
        existing.setCompleted(dto.isCompleted());
        return new TaskResponseDTO(taskRepository.save(existing));
    }

    public void delete(Long userId, Long taskId) {
        Task existing = findTaskForUser(userId, taskId);
        taskRepository.delete(existing);
    }
}
