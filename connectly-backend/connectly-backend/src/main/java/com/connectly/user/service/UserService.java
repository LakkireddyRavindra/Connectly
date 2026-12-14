package com.connectly.user.service;

import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.user.dto.UserProfile;
import com.connectly.user.dto.ProfileUpdate;
import com.connectly.user.dto.ProfilePage;
import org.springframework.data.domain.Pageable;
import com.connectly.user.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
public class UserService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String dummyHash;

    public UserService(UserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    public Optional<UserProfile> register(String username, String email, String password, String displayName) {
        return users.insert(username, email, encoder.encode(password),
                displayName == null || displayName.isBlank() ? username : displayName.strip());
    }

    public Optional<Long> authenticate(String username, String password) {
        var credentials = users.credentials(username);
        String hash = credentials.map(UserRepository.Credentials::passwordHash).orElse(dummyHash);
        return encoder.matches(password, hash)
                ? credentials.map(UserRepository.Credentials::id) : Optional.empty();
    }

    public UserProfile update(long id, ProfileUpdate body) {
        return users.update(id, body.displayName().strip(), body.profileImage(), body.bio())
                .orElseThrow(() -> new ResourceNotFoundException("User unavailable"));
    }

    public ProfilePage search(long caller, String query, Pageable page) {
        var rows = users.search(caller, query.strip(), page);
        int size = page.getPageSize();
        return new ProfilePage(rows.stream().limit(size).toList(), page.getPageNumber(), size, rows.size() > size);
    }

    public void lockPair(long a, long b) {
        if (!users.lockPair(a, b)) {
            throw new ResourceNotFoundException("User unavailable");
        }
    }

    public UserProfile profile(long id) {
        return users.find(id).orElseThrow(() -> new ResourceNotFoundException("User unavailable"));
    }
}
