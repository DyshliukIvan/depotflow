package com.ivandyshliuk.depotflow;

import com.ivandyshliuk.depotflow.inventory.ApiExeptionHandler;
import com.ivandyshliuk.depotflow.inventory.CreateProductRequest;
import com.ivandyshliuk.depotflow.inventory.Product;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

public class ApiExeptionHandlerTest {
    @Test
    void duplicateSkuReturnsConflict() {
        var violation = new org.hibernate.exception.ConstraintViolationException("Duplicate SKU", null, "products_sku_key");
        var exeption = new DataIntegrityViolationException("Database error", violation);
        var apiexeption = new ApiExeptionHandler();
        var response = apiexeption.handleDataIntegrity(exeption);
        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }


    @Test
    void otherConstraintReturnsInternalServerError() {
        var violation = new org.hibernate.exception.ConstraintViolationException("Internal server error", null, "some_other_constraint");
        var exeption = new DataIntegrityViolationException("Database error", violation);
        var apiexeption = new ApiExeptionHandler();
        var response = apiexeption.handleDataIntegrity(exeption);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
    }

    @Test
    void nestedDuplicateSkuReturnsConflict() {
        var violation = new org.hibernate.exception.ConstraintViolationException("Duplicate SKU", null, "products_sku_key");
        var exeptionParent = new RuntimeException("Runtime error", violation);
        var exeptionChild = new DataIntegrityViolationException("Database error", exeptionParent);
        var apiexeption = new ApiExeptionHandler();
        var response = apiexeption.handleDataIntegrity(exeptionChild);
        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }

    @Test
    void noCauseReturnsInternalServerError() {
        var exeption = new DataIntegrityViolationException("Database error");
        var apiexeption = new ApiExeptionHandler();
        var response = apiexeption.handleDataIntegrity(exeption);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
    }

    @Test
    void blankSkuIsRejected() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = new CreateProductRequest("    ", "Keyboard");
            var violations = validator.validate(request);
            assertEquals(1, violations.size());
            var violation = violations.iterator().next();
            assertEquals("sku", violation.getPropertyPath().toString());
        }
    }

    @Test
    void oversizedSkuIsRejected() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = new CreateProductRequest("A".repeat(65), "Keyboard");
            var violations = validator.validate(request);
            assertEquals(1, violations.size());
            var violation = violations.iterator().next();
            assertEquals("sku", violation.getPropertyPath().toString());
        }
    }

    @Test
    void skuAtMaxLengthIsAccepted() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = new CreateProductRequest("A".repeat(64), "Keyboard");
            var violations = validator.validate(request);
            assertEquals(0, violations.size());
        }
    }

    @Test
    void MethodArgumentNotValidTest1() {
        var request = new CreateProductRequest("", "Keyboard");
        var bindingResult = new BeanPropertyBindingResult(request, "request");
        bindingResult.addError(
                new FieldError("request", "sku", "must not be blank")
        );
        var exception = new MethodArgumentNotValidException(null, bindingResult);
        var apiexeption = new ApiExeptionHandler();
        var response = apiexeption.MethodArgumentNotValid(exception);
        assertEquals("sku: must not be blank", response.message());
    }

    @Test
    void MethodArgumentNotValidTest2() {
        var request = new CreateProductRequest("1234", "Keyboard");
        var bindingResult = new BeanPropertyBindingResult(request, "request");
        bindingResult.addError(
                new FieldError("request", "sku", "must not be blank")
        );
        var exception = new MethodArgumentNotValidException(null, bindingResult);
        var apiexeption = new ApiExeptionHandler();
        var response = apiexeption.MethodArgumentNotValid(exception);
        assertEquals("sku: must not be blank", response.message());
    }
}
