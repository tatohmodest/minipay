package com.minipay.web;

import com.minipay.exception.ApiException;
import com.minipay.exception.EmailNotVerifiedException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns exceptions into RFC 7807 "problem+json" responses, e.g.
 * {"type":"about:blank","title":"Insufficient funds","status":422,"detail":"..."}.
 * Extending ResponseEntityExceptionHandler also covers Spring's own errors
 * (bad JSON, failed @Valid, missing header) in the same format.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ProblemDetail handleApi(ApiException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(e.getStatus(), e.getMessage());
        problem.setTitle(e.getTitle());
        if (e instanceof EmailNotVerifiedException notVerified) {
            // Lets the app show "we sent a code to a••••@example.test" and switch to the code screen.
            problem.setProperty("maskedEmail", notVerified.getMaskedEmail());
        }
        return problem;
    }

    @ExceptionHandler({PessimisticLockingFailureException.class, ObjectOptimisticLockingFailureException.class})
    public ProblemDetail handleLockFailure(RuntimeException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The account is busy with another payment. Retry with the same Idempotency-Key.");
        problem.setTitle("Concurrent update");
        return problem;
    }
}
