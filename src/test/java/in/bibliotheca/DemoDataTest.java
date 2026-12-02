package in.bibliotheca;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.bibliotheca.entity.Loan;
import in.bibliotheca.entity.Reservation;
import in.bibliotheca.repository.*;
import in.bibliotheca.service.CredentialChangeService;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
        "app.demo-data=true",
        "app.demo-username=seed-test-librarian",
        "app.demo-password=temporary-test-password"
})
class DemoDataTest {
    @Autowired private BookRepository books;
    @Autowired private MemberRepository members;
    @Autowired private LoanRepository loans;
    @Autowired private ReservationRepository reservations;
    @Autowired private LibrarianRepository librarians;
    @Autowired private CommandLineRunner initializer;
    @Autowired private CredentialChangeService credentialChanges;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void initializesRepeatableLibraryDemonstrationData() {
        assertEquals(30, books.count());
        assertEquals(10, members.count());
        assertTrue(loans.countByStatusAndDueDateBefore(Loan.Status.ACTIVE, LocalDate.now()) >= 2);
        assertEquals(loans.countByStatus(Loan.Status.ACTIVE), books.sumTotalCopies() - books.sumAvailableCopies());
        assertEquals(1, reservations.countByStatus(Reservation.Status.WAITING));
        String passwordHash = librarians.findByUsername("seed-test-librarian").orElseThrow().getPassword();
        assertTrue(passwordHash.startsWith("$2"));

        assertDoesNotThrow(() -> initializer.run());
        assertEquals(30, books.count());
        assertEquals(10, members.count());
        assertEquals(passwordHash, librarians.findByUsername("seed-test-librarian").orElseThrow().getPassword());
    }

    @Test
    @Transactional
    void rerunningInitializerPreservesManuallyChangedLibrarianCredentials() throws Exception {
        String changedPassword = "ChangedSeedCredentials2026!";
        var changed = credentialChanges.changeCredentials("seed-test-librarian", "temporary-test-password",
                "renamed-seed-librarian", changedPassword, changedPassword);
        long librarianId = changed.getId();
        long librarianCount = librarians.count();

        initializer.run();

        assertEquals(librarianCount, librarians.count());
        var persisted = librarians.findById(librarianId).orElseThrow();
        assertEquals("renamed-seed-librarian", persisted.getUsername());
        assertTrue(passwordEncoder.matches(changedPassword, persisted.getPassword()));
        assertTrue(librarians.findByUsername("seed-test-librarian").isEmpty());
    }
}
