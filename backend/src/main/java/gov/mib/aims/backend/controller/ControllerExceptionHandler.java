package gov.mib.aims.backend.controller;

import gov.mib.aims.backend.exception.BaseException;
import gov.mib.aims.backend.exception.Errors;
import gov.mib.aims.backend.generated.model.ErrorObject;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.dao.PessimisticLockingFailureException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.CONFLICT;

/**
 * Глобальный обработчик исключений REST API.
 */
@Slf4j
@RestControllerAdvice
public class ControllerExceptionHandler {

    /**
     * Обрабатывает BaseException и возвращает ErrorObject.
     *
     * @param ex исключение
     * @param response HTTP-ответ
     * @return тело ошибки
     */
    @ExceptionHandler(BaseException.class)
    public ErrorObject handleBaseException(BaseException ex, HttpServletResponse response) {
        log.warn("BaseException: code={}, message={}", ex.getCode(), ex.getMessage());
        response.setStatus(ex.getCode());

        return createErrorObject(ex);
    }

    /**
     * Возвращает конфликт при взаимной блокировке или невозможности получить блокировку.
     */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    @ResponseStatus(CONFLICT)
    public ErrorObject handleTransactionConflict(PessimisticLockingFailureException ex) {
        log.warn("Transaction conflict: {}", ex.getMessage());

        return createErrorObject(Errors.transactionConflict());
    }

    /**
     * Обрабатывает отказ в доступе (@PreAuthorize и method security).
     *
     * @param ex исключение
     * @return тело ошибки
     */
    @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
    @ResponseStatus(FORBIDDEN)
    public ErrorObject handleAccessDenied(RuntimeException ex) {
        log.warn("Access denied: {}", ex.getMessage());

        return createErrorObject(Errors.accessDenied());
    }

    /**
     * Обрабатывает ошибки валидации тела запроса.
     *
     * @param ex исключение
     * @return тело ошибки
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(BAD_REQUEST)
    public ErrorObject handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        FieldError fieldError = ex.getBindingResult().getFieldError();
        String message = fieldError != null ? fieldError.getDefaultMessage() : "Validation error";
        log.warn("Validation error: {}", message);

        return createErrorObject(Errors.validationError(message));
    }

    /**
     * Обрабатывает отсутствующий обязательный query/path параметр.
     *
     * @param ex исключение
     * @return тело ошибки
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    @ResponseStatus(BAD_REQUEST)
    public ErrorObject handleMissingServletRequestParameter(MissingServletRequestParameterException ex) {
        log.warn("Missing request parameter: {}", ex.getMessage());

        return createErrorObject(Errors.validationError(ex.getMessage()));
    }

    /**
     * Обрабатывает неверный тип query/path параметра.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(BAD_REQUEST)
    public ErrorObject handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.warn("Invalid request parameter {}: {}", ex.getName(), ex.getMessage());

        return createErrorObject(Errors.validationError("Invalid request parameter: " + ex.getName()));
    }

    /**
     * Обрабатывает ошибки валидации параметров.
     *
     * @param ex исключение
     * @return тело ошибки
     */
    @ExceptionHandler(ConstraintViolationException.class)
    @ResponseStatus(BAD_REQUEST)
    public ErrorObject handleConstraintViolation(ConstraintViolationException ex) {
        log.warn("Constraint violation: {}", ex.getMessage());

        return createErrorObject(Errors.validationError(ex.getMessage()));
    }

    /**
     * Обрабатывает невалидное тело запроса (JSON, enum, формат полей).
     *
     * @param ex исключение
     * @return тело ошибки
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(BAD_REQUEST)
    public ErrorObject handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body: {}", ex.getMessage());

        return createErrorObject(Errors.validationError("Invalid request body"));
    }

    /**
     * Обрабатывает отсутствие ресурса.
     *
     * @param ex исключение
     * @return тело ошибки
     */
    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(NOT_FOUND)
    public ErrorObject handleNoResourceFound(NoResourceFoundException ex) {
        log.warn("Resource not found: {}", ex.getResourcePath());

        return createErrorObject(Errors.notFound());
    }

    /**
     * Обрабатывает необработанные исключения.
     *
     * @param ex исключение
     * @return тело ошибки
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(INTERNAL_SERVER_ERROR)
    public ErrorObject handleException(Exception ex) {
        log.error("Unhandled exception: {}", ex.getMessage(), ex);

        return createErrorObject(Errors.unhandledExceptionError());
    }

    private static ErrorObject createErrorObject(BaseException ex) {
        return new ErrorObject()
                .code(ex.getCode())
                .message(ex.getMessage())
                .humanMessage(ex.getHumanMessage());
    }
}
