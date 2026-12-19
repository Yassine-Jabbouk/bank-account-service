package net.yassine.ebankservice.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import net.yassine.ebankservice.entities.AccountOperation;
import net.yassine.ebankservice.entities.OperationType;
import net.yassine.ebankservice.service.OperationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class OperationRestController {
    private final OperationService operationService;

    public OperationRestController(OperationService operationService) {
        this.operationService = operationService;
    }

    public record OperationRequest(@NotNull OperationType type, @Positive double amount, String description) {}

    @PostMapping("/accounts/{id}/operations")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountOperation record(@PathVariable String id, @Valid @RequestBody OperationRequest request) {
        return operationService.record(id, request.type(), request.amount(), request.description());
    }

    @GetMapping("/accounts/{id}/operations")
    public List<AccountOperation> history(@PathVariable String id) {
        return operationService.history(id);
    }

    @PostMapping("/operations/simulate")
    public List<AccountOperation> simulate(@RequestParam(defaultValue = "20") int count) {
        return operationService.simulate(Math.min(Math.max(count, 1), 500));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
