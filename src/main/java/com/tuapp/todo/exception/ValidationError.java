package com.tuapp.todo.exception;

public record ValidationError(String field, String message) {}