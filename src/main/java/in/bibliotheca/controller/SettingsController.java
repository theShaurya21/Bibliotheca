package in.bibliotheca.controller;

import in.bibliotheca.config.LibraryRules;
import in.bibliotheca.entity.Librarian;
import in.bibliotheca.service.CredentialChangeService;
import in.bibliotheca.service.CredentialChangeService.CredentialChangeException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/settings")
public class SettingsController {
    private final CredentialChangeService credentialChanges;
    private final SecurityContextRepository securityContextRepository;
    private final LibraryRules libraryRules;

    public SettingsController(CredentialChangeService credentialChanges,
                              SecurityContextRepository securityContextRepository,
                              LibraryRules libraryRules) {
        this.credentialChanges = credentialChanges;
        this.securityContextRepository = securityContextRepository;
        this.libraryRules = libraryRules;
    }

    @GetMapping({"", "/profile"})
    public String profile(Authentication authentication, Model model) {
        populateSettings(model, authentication.getName());
        return "settings/profile";
    }

    @PostMapping("/profile/credentials")
    public String changeCredentials(@RequestParam String currentPassword,
                                    @RequestParam String newUsername,
                                    @RequestParam String newPassword,
                                    @RequestParam String confirmPassword,
                                    Authentication authentication,
                                    Model model,
                                    RedirectAttributes redirectAttributes,
                                    HttpServletRequest request,
                                    HttpServletResponse response) {
        try {
            Librarian updated = credentialChanges.changeCredentials(authentication.getName(), currentPassword,
                    newUsername, newPassword, confirmPassword);
            refreshAuthentication(updated, request, response);
            redirectAttributes.addFlashAttribute("success", "Your librarian login credentials have been updated.");
            return "redirect:/settings";
        } catch (CredentialChangeException exception) {
            populateSettings(model, newUsername == null ? authentication.getName() : newUsername.trim());
            model.addAttribute("error", exception.getMessage());
            return "settings/profile";
        }
    }

    @PostMapping("/username")
    public String changeUsername(@RequestParam String currentPassword,
                                 @RequestParam String newUsername,
                                 Authentication authentication,
                                 Model model,
                                 RedirectAttributes redirectAttributes,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {
        try {
            Librarian updated = credentialChanges.changeUsername(authentication.getName(), currentPassword, newUsername);
            refreshAuthentication(updated, request, response);
            redirectAttributes.addFlashAttribute("success", "Your username has been updated.");
            return "redirect:/settings";
        } catch (CredentialChangeException exception) {
            populateSettings(model, newUsername == null ? authentication.getName() : newUsername.trim());
            model.addAttribute("error", exception.getMessage());
            return "settings/profile";
        }
    }

    @PostMapping("/password")
    public String changePassword(@RequestParam String currentPassword,
                                 @RequestParam String newPassword,
                                 @RequestParam String confirmPassword,
                                 Authentication authentication,
                                 Model model,
                                 RedirectAttributes redirectAttributes,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {
        try {
            Librarian updated = credentialChanges.changePassword(authentication.getName(), currentPassword,
                    newPassword, confirmPassword);
            refreshAuthentication(updated, request, response);
            redirectAttributes.addFlashAttribute("success", "Your password has been updated.");
            return "redirect:/settings";
        } catch (CredentialChangeException exception) {
            populateSettings(model, authentication.getName());
            model.addAttribute("error", exception.getMessage());
            return "settings/profile";
        }
    }

    private void populateSettings(Model model, String username) {
        model.addAttribute("username", username);
        model.addAttribute("maximumActiveLoans", libraryRules.getMaximumActiveLoans());
        model.addAttribute("loanPeriodDays", libraryRules.getLoanPeriodDays());
        model.addAttribute("maximumRenewals", libraryRules.getMaximumRenewals());
        model.addAttribute("finePerDay", libraryRules.getFinePerDay());
    }

    private void refreshAuthentication(Librarian librarian, HttpServletRequest request, HttpServletResponse response) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(librarian, null, librarian.getAuthorities()));
        securityContextRepository.saveContext(SecurityContextHolder.getContext(), request, response);
    }
}
