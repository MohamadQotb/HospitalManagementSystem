package org.careflow.hospital.service.auth;

import org.careflow.hospital.exception.InvalidOperationException;
import org.careflow.hospital.exception.UnauthorizedAccessException;
import org.careflow.hospital.model.Role;
import org.careflow.hospital.model.User;
import org.careflow.hospital.repository.DataRepository;
import org.careflow.hospital.util.IdGenerator;

import java.util.List;

/**
 * Handles authentication, session state, role-based authorization, and user lifecycle management.
 */
public class AuthService {
    private static final String USER_ID_PREFIX = "USR";

    private final DataRepository<User> userRepo;
    private User currentUser;

    public AuthService(DataRepository<User> userRepo) {
        if (userRepo == null) {
            throw new InvalidOperationException("User repository must not be null.");
        }
        this.userRepo = userRepo;
        ensureDefaultAdminExists();
    }

    private void ensureDefaultAdminExists() {
        List<User> existingUsers = userRepo.findAll();
        if (existingUsers == null || existingUsers.isEmpty()) {
            User defaultAdmin = new User(
                    "USR-1001",
                    "admin",
                    "admin123",
                    "System Administrator",
                    Role.ADMIN
            );
            defaultAdmin.setActive(true);
            userRepo.save(defaultAdmin);
        }
    }

    public User login(String username, String password) {
        if (isBlank(username) || isBlank(password)) {
            throw new InvalidOperationException("Username and password are required.");
        }

        String normalizedUsername = username.trim();
        User matchedUser = userRepo.findAll().stream()
                .filter(user -> user.getUsername() != null
                        && user.getUsername().trim().equalsIgnoreCase(normalizedUsername))
                .findFirst()
                .orElseThrow(() -> new InvalidOperationException("Invalid username or password."));

        if (!matchedUser.isActive()) {
            throw new InvalidOperationException("User account is deactivated.");
        }

        if (!password.equals(matchedUser.getPassword())) {
            throw new InvalidOperationException("Invalid username or password.");
        }

        this.currentUser = matchedUser;
        return matchedUser;
    }

    public void logout() {
        this.currentUser = null;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public boolean isLoggedIn() {
        return currentUser != null;
    }

    public void requireRole(Role... allowedRoles) {
        if (currentUser == null) {
            throw new UnauthorizedAccessException("Authentication required. Please log in.");
        }
        if (!currentUser.isActive()) {
            throw new UnauthorizedAccessException("Current user account is inactive.");
        }
        if (allowedRoles == null || allowedRoles.length == 0) {
            throw new UnauthorizedAccessException("No roles are permitted for this operation.");
        }

        Role currentRole = currentUser.getRole();
        for (Role allowedRole : allowedRoles) {
            if (allowedRole != null && allowedRole == currentRole) {
                return;
            }
        }

        throw new UnauthorizedAccessException("Access denied for role: " + currentRole);
    }

    public User createUser(User newUser) {
        requireRole(Role.ADMIN);

        if (newUser == null) {
            throw new InvalidOperationException("User details must not be null.");
        }
        if (isBlank(newUser.getUsername())) {
            throw new InvalidOperationException("Username is required.");
        }
        if (isBlank(newUser.getPassword())) {
            throw new InvalidOperationException("Password is required.");
        }
        if (isBlank(newUser.getFullName())) {
            throw new InvalidOperationException("Full name is required.");
        }
        if (newUser.getRole() == null) {
            throw new InvalidOperationException("User role is required.");
        }

        String normalizedUsername = newUser.getUsername().trim();
        List<User> existingUsers = userRepo.findAll();

        boolean duplicateUsername = existingUsers.stream()
                .anyMatch(existing -> existing.getUsername() != null
                        && existing.getUsername().trim().equalsIgnoreCase(normalizedUsername));
        if (duplicateUsername) {
            throw new InvalidOperationException("Username already exists: " + normalizedUsername);
        }

        if (isBlank(newUser.getId())) {
            newUser.setId(IdGenerator.nextId(USER_ID_PREFIX, existingUsers));
        } else if (userRepo.findById(newUser.getId().trim()).isPresent()) {
            throw new InvalidOperationException("User ID already exists: " + newUser.getId());
        } else {
            newUser.setId(newUser.getId().trim());
        }

        newUser.setUsername(normalizedUsername);
        newUser.setFullName(newUser.getFullName().trim());
        newUser.setActive(true);

        userRepo.save(newUser);
        return newUser;
    }

    public User deactivateUser(String userId) {
        requireRole(Role.ADMIN);
        User target = findUserOrThrow(userId);

        if (currentUser.getId() != null && currentUser.getId().equals(target.getId())) {
            throw new InvalidOperationException("Admin cannot deactivate their own account.");
        }
        if (!target.isActive()) {
            throw new InvalidOperationException("User is already deactivated.");
        }

        target.setActive(false);
        userRepo.save(target);
        return target;
    }

    public User activateUser(String userId) {
        requireRole(Role.ADMIN);
        User target = findUserOrThrow(userId);

        if (target.isActive()) {
            throw new InvalidOperationException("User is already active.");
        }

        target.setActive(true);
        userRepo.save(target);
        return target;
    }

    public void deleteUser(String userId) {
        requireRole(Role.ADMIN);
        User target = findUserOrThrow(userId);

        if (currentUser.getId() != null && currentUser.getId().equals(target.getId())) {
            throw new InvalidOperationException("Admin cannot delete their own account.");
        }

        userRepo.deleteById(target.getId());
    }

    public List<User> getAllUsers() {
        return userRepo.findAll();
    }

    private User findUserOrThrow(String userId) {
        if (isBlank(userId)) {
            throw new InvalidOperationException("User ID is required.");
        }
        return userRepo.findById(userId.trim())
                .orElseThrow(() -> new InvalidOperationException("User not found: " + userId));
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
