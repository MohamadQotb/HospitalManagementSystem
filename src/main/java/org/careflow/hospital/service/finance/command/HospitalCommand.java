package org.careflow.hospital.service.finance.command;

public interface HospitalCommand {
    void execute();
    void undo();
}