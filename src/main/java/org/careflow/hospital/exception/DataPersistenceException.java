package org.careflow.hospital.exception;



public class DataPersistenceException extends HospitalException {
    public DataPersistenceException(String message) {
        super(message);
    }

    public DataPersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}