package in.bibliotheca;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.bibliotheca.entity.Librarian;
import in.bibliotheca.repository.LibrarianRepository;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CredentialChangeTest {
    private static final String CURRENT_PASSWORD = "InitialPasswordForTest2026!";
    private static final String NEW_PASSWORD = "ChangedPasswordForTest2026!";

    @Autowired private MockMvc mvc;
    @Autowired private LibrarianRepository librarians;
    @Autowired private PasswordEncoder passwordEncoder;

    private Librarian librarian;
    private Librarian duplicate;

    @BeforeEach
    void createLibrarian() {
        librarian = librarians.save(new Librarian("credential-test-" + UUID.randomUUID(),
                passwordEncoder.encode(CURRENT_PASSWORD)));
    }

    @AfterEach
    void removeTestLibrarians() {
        if (librarian != null) librarians.findById(librarian.getId()).ifPresent(librarians::delete);
        if (duplicate != null) librarians.findById(duplicate.getId()).ifPresent(librarians::delete);
    }

    @Test
    void changesCredentialsAndNewLoginWorksImmediately() throws Exception {
        String newUsername = "updated-" + UUID.randomUUID();
        long id = librarian.getId();

        MvcResult login = mvc.perform(formLogin().user(librarian.getUsername()).password(CURRENT_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(post("/settings/profile/credentials").session(session).with(csrf())
                        .param("currentPassword", CURRENT_PASSWORD)
                        .param("newUsername", newUsername)
                        .param("newPassword", NEW_PASSWORD)
                        .param("confirmPassword", NEW_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/settings"));

        mvc.perform(get("/settings").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(newUsername)));

        Librarian updated = librarians.findById(id).orElseThrow();
        assertEquals(newUsername, updated.getUsername());
        assertNotEquals(NEW_PASSWORD, updated.getPassword());
        assertTrue(passwordEncoder.matches(NEW_PASSWORD, updated.getPassword()));
        assertEquals(id, updated.getId());

        mvc.perform(formLogin().user(newUsername).password(NEW_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void changesUsernameWithoutChangingPassword() throws Exception {
        String newUsername = "renamed-" + UUID.randomUUID();
        String originalHash = librarians.findById(librarian.getId()).orElseThrow().getPassword();

        mvc.perform(usernameChangeRequest(librarian.getUsername(), CURRENT_PASSWORD, newUsername))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/settings"));

        Librarian updated = librarians.findById(librarian.getId()).orElseThrow();
        assertEquals(newUsername, updated.getUsername());
        assertEquals(originalHash, updated.getPassword());
        mvc.perform(formLogin().user(newUsername).password(CURRENT_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void changesPasswordWithoutChangingUsername() throws Exception {
        String changedPassword = "DifferentPasswordForTest2026!";

        mvc.perform(passwordChangeRequest(librarian.getUsername(), CURRENT_PASSWORD,
                        changedPassword, changedPassword))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/settings"));

        Librarian updated = librarians.findById(librarian.getId()).orElseThrow();
        assertEquals(librarian.getUsername(), updated.getUsername());
        assertTrue(passwordEncoder.matches(changedPassword, updated.getPassword()));
        mvc.perform(formLogin().user(librarian.getUsername()).password(changedPassword))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void rejectsIncorrectCurrentPasswordWithoutChangingCredentials() throws Exception {
        mvc.perform(usernameChangeRequest(librarian.getUsername(), "IncorrectCurrentPassword",
                        "another-" + UUID.randomUUID()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("The current password is incorrect.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("IncorrectCurrentPassword"))));

        assertEquals(librarian.getUsername(), librarians.findById(librarian.getId()).orElseThrow().getUsername());
        assertTrue(passwordEncoder.matches(CURRENT_PASSWORD, librarian.getPassword()));
    }

    @Test
    void rejectsDuplicateUsername() throws Exception {
        String duplicateUsername = "existing-" + UUID.randomUUID();
        duplicate = librarians.save(new Librarian(duplicateUsername, passwordEncoder.encode(CURRENT_PASSWORD)));

        mvc.perform(usernameChangeRequest(librarian.getUsername(), CURRENT_PASSWORD, duplicateUsername))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("That username is already in use.")));

        assertEquals(librarian.getUsername(), librarians.findById(librarian.getId()).orElseThrow().getUsername());
    }

    @Test
    void rejectsMismatchedPasswordConfirmation() throws Exception {
        mvc.perform(passwordChangeRequest(librarian.getUsername(), CURRENT_PASSWORD,
                        NEW_PASSWORD, "DifferentPasswordForTest2026!"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "The new password and confirmation do not match.")));

        assertEquals(librarian.getUsername(), librarians.findById(librarian.getId()).orElseThrow().getUsername());
    }

    @Test
    void rejectsPasswordBelowMinimumLength() throws Exception {
        mvc.perform(passwordChangeRequest(librarian.getUsername(), CURRENT_PASSWORD, "short", "short"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Password must be at least 12 characters")));

        assertFalse(passwordEncoder.matches("short", librarians.findById(librarian.getId()).orElseThrow().getPassword()));
    }

    @Test
    void rejectsPasswordMissingRequiredCharacterTypes() throws Exception {
        String weakPassword = "alllowercaseanddigits123";
        mvc.perform(passwordChangeRequest(librarian.getUsername(), CURRENT_PASSWORD, weakPassword, weakPassword))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "include uppercase and lowercase letters, a number and a symbol")));
    }

    @Test
    void settingsPageRequiresAuthenticationAndRendersCredentialForm() throws Exception {
        mvc.perform(get("/settings")).andExpect(status().is3xxRedirection());

        mvc.perform(get("/settings").with(user(librarian.getUsername()).roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Account Information")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Change Username")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Change Password")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Library Information")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Application Preferences")));

        mvc.perform(get("/settings/profile").with(user(librarian.getUsername()).roles("LIBRARIAN")))
                .andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder usernameChangeRequest(
            String username, String currentPassword, String newUsername) {
        return post("/settings/username")
                .with(user(username).roles("LIBRARIAN"))
                .with(csrf())
                .param("currentPassword", currentPassword)
                .param("newUsername", newUsername);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder passwordChangeRequest(
            String username, String currentPassword, String newPassword, String confirmation) {
        return post("/settings/password")
                .with(user(username).roles("LIBRARIAN"))
                .with(csrf())
                .param("currentPassword", currentPassword)
                .param("newPassword", newPassword)
                .param("confirmPassword", confirmation);
    }
}
