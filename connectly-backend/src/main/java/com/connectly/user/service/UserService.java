package com.connectly.user.service;

import com.connectly.common.exception.ResourceNotFoundException;
import com.connectly.common.exception.RequestFailure;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.core.io.Resource;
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
    private final ProfilePhotos photos;

    public UserService(UserRepository users, PasswordEncoder encoder, ProfilePhotos photos) {
        this.photos = photos;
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
        String image = photos.prepare(body.profileImage(), profile(id).profileImage());
        try {
            return users.update(id, body.username(), body.displayName().strip(), image, body.bio())
                    .orElseThrow(() -> new ResourceNotFoundException("User unavailable"));
        } catch (DuplicateKeyException ex) {
            throw new RequestFailure(HttpStatus.CONFLICT, "That username is taken. Choose another.");
        }
    }

    public Resource photo(long id) {
        return photos.load(profile(id).profileImage());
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
