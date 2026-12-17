package ro.studentassist.community.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class PeerNotFoundException extends RuntimeException {

    public PeerNotFoundException(String id) {
        super("Student peer " + id + " not found");
    }
}
