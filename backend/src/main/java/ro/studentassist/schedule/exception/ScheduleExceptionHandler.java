package ro.studentassist.schedule.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import ro.studentassist.schedule.controller.ScheduleController;

import java.util.stream.Collectors;

/**
 * Handler global pentru erorile din {@link ScheduleController}, formatat ca RFC 7807 ProblemDetail.
 */
@RestControllerAdvice(assignableTypes = ScheduleController.class)
public class ScheduleExceptionHandler {

    @ExceptionHandler(GroupNotFoundException.class)
    ProblemDetail handleGroupNotFound(GroupNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "Schedule group not found", ex.getMessage());
    }

    @ExceptionHandler(InvalidScheduleQueryException.class)
    ProblemDetail handleInvalidQuery(InvalidScheduleQueryException ex) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid schedule query", ex.getMessage());
    }

    @ExceptionHandler(ScheduleSyncInProgressException.class)
    ProblemDetail handleSyncInProgress(ScheduleSyncInProgressException ex) {
        return problem(HttpStatus.CONFLICT, "Schedule sync in progress", ex.getMessage());
    }

    @ExceptionHandler(ScheduleConflictException.class)
    ProblemDetail handleScheduleConflict(ScheduleConflictException ex) {
        ProblemDetail problem = problem(HttpStatus.CONFLICT, "Schedule conflict detected", ex.getMessage());
        problem.setProperty("conflicts", ex.getConflicts());
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(Collectors.joining("; "));
        if (detail.isBlank()) {
            detail = "Invalid request body";
        }
        return problem(HttpStatus.BAD_REQUEST, "Validation failed", detail);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ProblemDetail handleMissingParam(MissingServletRequestParameterException ex) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "Missing required parameter",
                "Missing required query parameter '" + ex.getParameterName() + "'"
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return problem(
                HttpStatus.BAD_REQUEST,
                "Invalid parameter type",
                "Invalid value for parameter '" + ex.getName() + "'"
        );
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
