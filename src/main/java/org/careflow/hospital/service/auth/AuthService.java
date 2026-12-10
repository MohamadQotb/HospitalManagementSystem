package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.exception.UnauthorizedAccessException;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.repository.DataRepository;
import java.util.List;

public class AuthService {
    private final DataRepository<User> userRepo;
    private User currentUser;

    public AuthService(DataRepository<User> userRepo) {
        this.userRepo = userRepo;
    }

    public User login(String username, String password) {
        // TODO: ابحث عن اليوزر، اتأكد إنه active والباسورد صح، وخزنه في currentUser (أو ارمي InvalidOperationException)
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public void logout() { this.currentUser = null; }
    public User getCurrentUser() { return currentUser; }

    public void requireRole(Role... allowedRoles) {
        // TODO: لو مفيش currentUser أو الـ role بتاعه مش ضمن allowedRoles ارمي UnauthorizedAccessException
    }

    public User createUser(User newUser) {
        // TODO: اتأكد إن اللي بينفذ ADMIN وإن الـ username مش مكرر، ثم احفظ
        throw new UnsupportedOperationException("Not implemented yet");
    }

    public List<User> getAllUsers() { return userRepo.findAll(); }
}