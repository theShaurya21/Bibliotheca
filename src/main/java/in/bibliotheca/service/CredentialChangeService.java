package in.bibliotheca.service;

import in.bibliotheca.entity.Librarian;
import in.bibliotheca.repository.LibrarianRepository;
import java.nio.charset.StandardCharsets;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CredentialChangeService {
    private static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    private final LibrarianRepository librarians;
    private final PasswordEncoder passwordEncoder;

    public CredentialChangeService(LibrarianRepository librarians, PasswordEncoder passwordEncoder) {
        this.librarians = librarians;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public Librarian changeCredentials(String currentUsername, String currentPassword, String newUsername,
                                       String newPassword, String passwordConfirmation) {
        Librarian librarian = verifiedLibrarian(currentUsername, currentPassword);
        String normalizedUsername = validatedUsername(newUsername, librarian);
        validatePassword(newPassword);
        if (!newPassword.equals(passwordConfirmation))
            throw new CredentialChangeException("The new password and confirmation do not match.");
        librarian.changeCredentials(normalizedUsername, passwordEncoder.encode(newPassword));
        return save(librarian);
    }

    @Transactional
    public Librarian changeUsername(String currentUsername, String currentPassword, String newUsername) {
        Librarian librarian = verifiedLibrarian(currentUsername, currentPassword);
        librarian.changeCredentials(validatedUsername(newUsername, librarian), librarian.getPassword());
        return save(librarian);
    }

    @Transactional
    public Librarian changePassword(String currentUsername, String currentPassword, String newPassword,
                                    String passwordConfirmation) {
        Librarian librarian = verifiedLibrarian(currentUsername, currentPassword);
        validatePassword(newPassword);
        if (!newPassword.equals(passwordConfirmation))
            throw new CredentialChangeException("The new password and confirmation do not match.");
        librarian.changeCredentials(librarian.getUsername(), passwordEncoder.encode(newPassword));
        return save(librarian);
    }

    private Librarian verifiedLibrarian(String currentUsername, String currentPassword) {
        Librarian librarian = librarians.findByUsername(currentUsername)
                .orElseThrow(() -> new CredentialChangeException("Your librarian account could not be found. Sign in again."));
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, librarian.getPassword()))
            throw new CredentialChangeException("The current password is incorrect.");
        return librarian;
    }

    private String validatedUsername(String newUsername, Librarian librarian) {
        String normalizedUsername = newUsername == null ? "" : newUsername.trim();
        if (normalizedUsername.length() < 3 || normalizedUsername.length() > 80)
            throw new CredentialChangeException("Username must be between 3 and 80 characters.");
        if (librarians.existsByUsernameAndIdNot(normalizedUsername, librarian.getId()))
            throw new CredentialChangeException("That username is already in use.");
        return normalizedUsername;
    }

    private void validatePassword(String newPassword) {
        if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH
                || newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES
                || !newPassword.matches("(?s).*[a-z].*")
                || !newPassword.matches("(?s).*[A-Z].*")
                || !newPassword.matches("(?s).*\\d.*")
                || !newPassword.matches("(?s).*[\\W_].*"))
            throw new CredentialChangeException(
                    "Password must be at least 12 characters, include uppercase and lowercase letters, a number and a symbol, and be no more than 72 UTF-8 bytes.");
    }

    private Librarian save(Librarian librarian) {
        try {
            return librarians.saveAndFlush(librarian);
        } catch (DataIntegrityViolationException exception) {
            throw new CredentialChangeException("That username is already in use.");
        }
    }

    public static class CredentialChangeException extends RuntimeException {
        public CredentialChangeException(String message) {
            super(message);
        }
    }
}
