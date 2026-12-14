package com.connectly.conversation.dto;

import java.util.List;

public record MessagePage(List<MessageView> content, Long nextBeforeId, Long nextAfterId, boolean hasNext) {}
