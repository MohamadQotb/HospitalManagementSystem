package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.model.Department;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.util.IdGenerator;

import java.util.List;

/**
 * Manages hospital departments, uniqueness validations, and lookup operations.
 */
public class DepartmentService {
    private static final String DEPARTMENT_ID_PREFIX = "DEPT";

    private final DataRepository<Department> departmentRepo;

    public DepartmentService(DataRepository<Department> departmentRepo) {
        if (departmentRepo == null) {
            throw new InvalidOperationException("Department repository must not be null.");
        }
        this.departmentRepo = departmentRepo;
    }

    public Department addDepartment(String name, String description) {
        if (isBlank(name)) {
            throw new InvalidOperationException("Department name is required.");
        }

        String normalizedName = name.trim();
        String normalizedDescription = description == null ? "" : description.trim();
        List<Department> existingDepartments = departmentRepo.findAll();

        boolean duplicateName = existingDepartments.stream()
                .anyMatch(dept -> dept.getName() != null
                        && dept.getName().trim().equalsIgnoreCase(normalizedName));
        if (duplicateName) {
            throw new InvalidOperationException("Department already exists: " + normalizedName);
        }

        String id = IdGenerator.nextId(DEPARTMENT_ID_PREFIX, existingDepartments);
        Department department = new Department(id, normalizedName, normalizedDescription);
        departmentRepo.save(department);
        return department;
    }

    public List<Department> getAllDepartments() {
        return departmentRepo.findAll();
    }

    public Department getDepartmentById(String departmentId) {
        if (isBlank(departmentId)) {
            throw new InvalidOperationException("Department ID is required.");
        }
        return departmentRepo.findById(departmentId.trim())
                .orElseThrow(() -> new InvalidOperationException("Department not found: " + departmentId));
    }

    public Department updateDepartment(String departmentId, String newName, String newDescription) {
        Department existing = getDepartmentById(departmentId);

        if (isBlank(newName)) {
            throw new InvalidOperationException("Department name is required.");
        }

        String normalizedName = newName.trim();
        String normalizedDescription = newDescription == null ? "" : newDescription.trim();

        boolean duplicateOther = departmentRepo.findAll().stream()
                .anyMatch(other -> other.getId() != null
                        && !other.getId().equals(existing.getId())
                        && other.getName() != null
                        && other.getName().trim().equalsIgnoreCase(normalizedName));
        if (duplicateOther) {
            throw new InvalidOperationException("Department already exists: " + normalizedName);
        }

        existing.setName(normalizedName);
        existing.setDescription(normalizedDescription);
        departmentRepo.save(existing);
        return existing;
    }

    public void deleteDepartment(String departmentId) {
        Department existing = getDepartmentById(departmentId);
        departmentRepo.deleteById(existing.getId());
    }

    public boolean departmentExists(String departmentId) {
        if (isBlank(departmentId)) {
            return false;
        }
        return departmentRepo.findById(departmentId.trim()).isPresent();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
