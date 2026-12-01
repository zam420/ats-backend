package com.deepconnect.ats.common.utils;

import com.deepconnect.ats.common.enums.ValidationFieldType;
import java.util.List;

import org.springframework.util.CollectionUtils;

import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.ValidationException;

public class Validation {

    public static <T> void validateMustAdd(ValidationFieldType validationFieldType, List<T> valueToValidate) {
        if(CollectionUtils.isEmpty(valueToValidate)) {
            throw new ValidationException(CustomExceptionType.VALIDATION_MUST_ADD, validationFieldType);
        }
    }

    public static void validateMaxSize(ValidationFieldType validationFieldType, int maxSize, int valueToValidate) {
        if (valueToValidate > maxSize) {
            throw new ValidationException(CustomExceptionType.VALIDATION_MAX_SIZE, validationFieldType, maxSize);
        }
    }

    public static void validateLengthMax(ValidationFieldType validationFieldType, int maxLength, int lengthToValidate) {
        if (lengthToValidate > maxLength) {
            throw new ValidationException(CustomExceptionType.VALIDATION_LENGTH_MAX, validationFieldType, maxLength);
        }
    }

    public static void validateLength(ValidationFieldType validationFieldType, int minLength, int maxLength, int lengthToValidate) {
        if (lengthToValidate < minLength || lengthToValidate > maxLength) {
            throw new ValidationException(CustomExceptionType.VALIDATION_LENGTH, validationFieldType, minLength, maxLength);
        }
    }

    public static void validateRange(ValidationFieldType validationFieldType, int rangeFrom, int rangeTo, int valueToValidate) {
        if (!(valueToValidate >= rangeFrom && valueToValidate <= rangeTo)) {
            throw new ValidationException(CustomExceptionType.VALIDATION_RANGE, validationFieldType, rangeFrom, rangeTo);
        }
    }

    public static void validateRange(ValidationFieldType validationFieldType, double rangeFrom, double rangeTo, double valueToValidate) {
        if (!(valueToValidate >= rangeFrom && valueToValidate <= rangeTo)) {
            throw new ValidationException(CustomExceptionType.VALIDATION_RANGE, validationFieldType, rangeFrom, rangeTo);
        }
    }
    
}
