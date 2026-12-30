package com.gmail.dev.camper.boilerplate.exceptions;

/** Thrown when a request conflicts with existing state (mapped to HTTP 409). */
public class ConflictException extends RuntimeException {
  public ConflictException(String message) {
    super(message);
  }
}
