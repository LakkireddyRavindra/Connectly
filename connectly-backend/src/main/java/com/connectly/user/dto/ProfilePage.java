package com.connectly.user.dto;

import java.util.List;

public record ProfilePage(List<UserProfile> content, int page, int size, boolean hasNext) {}
