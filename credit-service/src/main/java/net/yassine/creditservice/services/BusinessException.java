package net.yassine.creditservice.services;

import org.springframework.http.HttpStatus;
import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {
    private final HttpStatus status;

    public BusinessException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static BusinessException badRequest(String m) { return new BusinessException(HttpStatus.BAD_REQUEST, m); }
    public static BusinessException notFound(String m) { return new BusinessException(HttpStatus.NOT_FOUND, m); }
    public static BusinessException forbidden(String m) { return new BusinessException(HttpStatus.FORBIDDEN, m); }
    public static BusinessException conflict(String m) { return new BusinessException(HttpStatus.CONFLICT, m); }
}
