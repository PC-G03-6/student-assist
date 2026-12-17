package ro.studentassist.community.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class InvalidConnectionStateException extends RuntimeException {

    public InvalidConnectionStateException(String message) {
        super(message);
    }
}
