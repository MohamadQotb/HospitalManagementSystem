package org.careflow.hospital.repository;

import org.careflow.hospital.model.Identifiable;
import java.util.List;
import java.util.Optional;

public interface DataRepository<T extends Identifiable> {
    void save(T entity);
    Optional<T> findById(String id);
    List<T> findAll();
    boolean deleteById(String id);
}