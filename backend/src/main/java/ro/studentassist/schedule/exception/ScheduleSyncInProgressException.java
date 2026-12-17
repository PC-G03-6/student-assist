package ro.studentassist.schedule.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Excepție aruncată când o sincronizare a orarului este deja în desfășurare.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class ScheduleSyncInProgressException extends RuntimeException {

    public ScheduleSyncInProgressException(String message) {
        super(message);
    }
}
