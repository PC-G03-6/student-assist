package ro.studentassist.schedule.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Excepție aruncată pentru parametri de interogare invalizi în API-ul de orar.
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidScheduleQueryException extends RuntimeException {

    public InvalidScheduleQueryException(String message) {
        super(message);
    }
}
