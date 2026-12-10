package org.careflow.hospital.service.auth;

import org.careflow.hospital.model.Department;
import org.careflow.hospital.repository.DataRepository;
import java.util.List;

public class DepartmentService {
    private final DataRepository<Department> departmentRepo;

    public DepartmentService(DataRepository<Department> departmentRepo) {
        this.departmentRepo = departmentRepo;
    }

    public Department addDepartment(String name, String description) {
        // TODO: امنع تكرار اسم القسم، ولد ID جديد واحفظ
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public List<Department> getAllDepartments() { return departmentRepo.findAll(); }
}