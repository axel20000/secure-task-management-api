package com.tuapp.todo.exception;

public class EmailAlreadyExistsException extends RuntimeException {

	public EmailAlreadyExistsException(String msg) {
		super(msg);
	}

}