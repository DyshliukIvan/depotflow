package com.ivandyshliuk.depotflow.inventory;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


@RestControllerAdvice
public class ApiExeptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExeptionHandler.class);

    @ExceptionHandler(DublicateResourseExeption.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleDuplicateResourse(DublicateResourseExeption exeption) {
        return new ApiError(exeption.getMessage());
    }


    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiError handleResourceNotFound(ResourceNotFoundException exception) {
        return new ApiError(exception.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException exception) {
        Throwable cause = exception.getCause();
        while (cause != null) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation) {
                String constraintName = violation.getConstraintName();
                String message = switch (constraintName == null ? "" : constraintName) {
                    case "products_sku_key" -> "Product with this SKU already exists";
                    case "warehouses_code_key" -> "Warehouse with this code already exists";
                    case "uq_stock_items_product_warehouse" -> "Stock item already exists for this product and warehouse";
                    case "fulfillment_orders_reference_key" -> "Order reference already exists";
                    default -> null;
                };
                if (message != null) return new ResponseEntity<>(new ApiError(message), HttpStatus.CONFLICT);
            }
            cause = cause.getCause();
        }
        log.warn("Unexpected database constraint failure", exception);
        return new ResponseEntity<>(new ApiError("Internal server error"), HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError MethodArgumentNotValid(MethodArgumentNotValidException exception) {
        var fieldError = exception.getBindingResult().getFieldError();
        if (fieldError != null) return new ApiError(fieldError.getField() + ": " + fieldError.getDefaultMessage());
        return new ApiError("Invalid request");
    }

    @ExceptionHandler(StockConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleStockConflict(StockConflictException exception) {
        return new ApiError(exception.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiError handleStaleWrite() {
        return new ApiError("Stock changed concurrently; retry the operation");
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class,
                       HttpMessageNotReadableException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiError handleInvalidArgument() {
        return new ApiError("Invalid request");
    }
}
