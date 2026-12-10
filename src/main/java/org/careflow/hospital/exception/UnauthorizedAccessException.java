// UnauthorizedAccessException.java
package org.careflow.hospital.exception;

public class UnauthorizedAccessException extends HospitalException {
    public UnauthorizedAccessException(String message) {
        super(message);
    }
}