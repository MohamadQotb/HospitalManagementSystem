// InvalidStateTransitionException.java
package org.careflow.hospital.exception;

public class InvalidStateTransitionException extends HospitalException {
    public InvalidStateTransitionException(String message) {
        super(message);
    }
}