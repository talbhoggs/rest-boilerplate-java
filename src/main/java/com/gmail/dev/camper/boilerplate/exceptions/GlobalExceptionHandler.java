package com.gmail.dev.camper.boilerplate.exceptions;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
  // Custom Exceptions
  //

  @ExceptionHandler(AuthenticationException.class)
  @ResponseBody
  @ResponseStatus(HttpStatus.UNAUTHORIZED)
  public ErrorResponse handleAuthenticationExceptions(Exception exception, WebRequest request) {
    Map<String, String> exceptionMessages = new HashMap<>();
    exceptionMessages.put("errorMessage", exception.getMessage());
    return new ErrorResponse(
        new Date(),
        HttpStatus.UNAUTHORIZED.value(),
        HttpStatus.UNAUTHORIZED.getReasonPhrase(),
        exceptionMessages);
  }

  @ExceptionHandler(AccessDeniedException.class)
  @ResponseBody
  @ResponseStatus(HttpStatus.FORBIDDEN)
  public ErrorResponse handleDeniedExceptions(Exception exception, WebRequest request) {
    Map<String, String> exceptionMessages = new HashMap<>();
    exceptionMessages.put("errorMessage", exception.getMessage());
    return new ErrorResponse(
        new Date(),
        HttpStatus.FORBIDDEN.value(),
        HttpStatus.FORBIDDEN.getReasonPhrase(),
        exceptionMessages);
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    Map<String, String> exceptionMessages = new HashMap<>();
    ex.getBindingResult()
        .getAllErrors()
        .forEach(
            error -> {
              String field = error instanceof FieldError fe ? fe.getField() : error.getObjectName();
              exceptionMessages.put(field, error.getDefaultMessage());
            });
    return ResponseEntity.badRequest()
        .body(
            new ErrorResponse(
                new Date(),
                HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                exceptionMessages));
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    HttpStatus status = HttpStatus.valueOf(statusCode.value());
    Map<String, String> messages = new HashMap<>();
    messages.put("errorMessage", status.getReasonPhrase());
    return ResponseEntity.status(statusCode)
        .headers(headers)
        .body(new ErrorResponse(new Date(), status.value(), status.getReasonPhrase(), messages));
  }

  @ExceptionHandler({ConflictException.class, DataIntegrityViolationException.class})
  @ResponseBody
  @ResponseStatus(HttpStatus.CONFLICT)
  public ErrorResponse handleConflict(Exception exception) {
    // Only our own message is safe to show; DB exceptions can leak schema details.
    String message =
        exception instanceof ConflictException ? exception.getMessage() : "Resource already exists";
    Map<String, String> exceptionMessages = new HashMap<>();
    exceptionMessages.put("errorMessage", message);
    return new ErrorResponse(
        new Date(),
        HttpStatus.CONFLICT.value(),
        HttpStatus.CONFLICT.getReasonPhrase(),
        exceptionMessages);
  }

  // Global Exception Handler
  @ExceptionHandler(Exception.class)
  @ResponseBody
  @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
  public ErrorResponse handleGlobalException(Exception exception, WebRequest request) {
    log.error("Unhandled exception", exception);
    Map<String, String> exceptionMessages = new HashMap<>();
    exceptionMessages.put("errorMessage", "An unexpected error occurred");

    return new ErrorResponse(
        new Date(),
        HttpStatus.INTERNAL_SERVER_ERROR.value(),
        HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(),
        exceptionMessages);
  }
}
