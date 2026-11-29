package sn.seap.commun;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> api(ApiException e) {
        return ResponseEntity.status(e.getStatut()).body(pd(e.getStatut(), e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> validation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " : " + f.getDefaultMessage())
                .collect(Collectors.joining(" ; "));
        return ResponseEntity.badRequest().body(pd(400, "Données invalides : " + msg));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> refus(AccessDeniedException e) {
        return ResponseEntity.status(403).body(pd(403, "Accès refusé"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> integrite(DataIntegrityViolationException e) {
        LOG.warn("Violation d'intégrité : {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(409).body(pd(409, "Opération refusée : la donnée existe déjà ou est encore référencée"));
    }

    private static ProblemDetail pd(int statut, String message) {
        ProblemDetail pd = ProblemDetail.forStatus(statut);
        pd.setDetail(message);
        return pd;
    }
}
