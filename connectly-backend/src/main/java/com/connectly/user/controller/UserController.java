package com.connectly.user.controller;

import com.connectly.user.dto.ProfilePage;
import com.connectly.user.dto.ProfileUpdate;
import com.connectly.user.dto.UserProfile;
import com.connectly.user.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService users;

    public UserController(UserService users) {
        this.users = users;
    }

    @GetMapping("/me")
    public UserProfile me(Principal principal) {
        return users.profile(Long.parseLong(principal.getName()));
    }

    @PutMapping("/me")
    public UserProfile update(Principal principal, @Valid @RequestBody ProfileUpdate body) {
        return users.update(Long.parseLong(principal.getName()), body);
    }

    @GetMapping(value = "/{id}/photo", produces = "image/jpeg")
    public org.springframework.core.io.Resource photo(@PathVariable @Min(1) long id) {
        return users.photo(id);
    }

    @GetMapping("/{id}")
    public UserProfile profile(@PathVariable @Min(1) long id) {
        return users.profile(id);
    }

    @GetMapping("/search")
    public ProfilePage search(Principal principal, @RequestParam @NotBlank @Size(max = 30) String q,
                              @RequestParam(defaultValue = "0") @Min(0) int page,
                              @RequestParam(defaultValue = "20") @Min(1) int size) {
        return users.search(Long.parseLong(principal.getName()), q, PageRequest.of(page, Math.min(size, 50)));
    }
}
