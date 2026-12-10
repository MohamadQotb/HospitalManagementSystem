// InsufficientStockException.java
package org.careflow.hospital.exception;

public class InsufficientStockException extends HospitalException {
    public InsufficientStockException(String message) {
        super(message);
    }
}