package com.deepconnect.ats.common.exception;

import org.springframework.http.HttpStatus;

import com.deepconnect.ats.common.enums.CustomExceptionType;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * Used when sending an email fails
 * EmailSendException
 */
@Slf4j
@Getter
public class EmailSendException extends LoggedCustomException {

    public EmailSendException(CustomExceptionType exceptionType, String email) {
        super(exceptionType, HttpStatus.INTERNAL_SERVER_ERROR, "Email: " + email);
    }
    
}