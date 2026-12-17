package com.connectly.message.service;

import com.connectly.block.service.BlockService;
import com.connectly.common.exception.RequestFailure;
import com.connectly.conversation.service.ChatChanges;
import com.connectly.conversation.service.ConversationService;
import com.connectly.user.service.UserService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Service
public class MessageActionsService {
    private final JdbcClient db;
    private final ConversationService chats;
    private final ChatChanges changes;
    private final UserService users;
    private final BlockService blocks;

    public MessageActionsService(JdbcClient db, ConversationService chats, ChatChanges changes,
                                 UserService users, BlockService blocks) {
        this.db = db;
        this.chats = chats;
        this.changes = changes;
        this.users = users;
        this.blocks = blocks;
    }

    @Transactional
    public void change(long caller, long chat, long id, String edit, boolean personal) {
        long peer = chats.peerForMember(chat, caller);
        users.lockPair(caller, peer);
        if (personal) {
            int inserted = db.sql("""
                    INSERT INTO message_deletions(message_id, user_id)
                    SELECT id, viewer_id FROM visible_messages
                    WHERE id = ? AND conversation_id = ? AND viewer_id = ?
                    """).params(id, chat, caller).update();
            if (inserted == 0) throw new RequestFailure(NOT_FOUND, "Message unavailable.");
            invalidate(chat, caller);
            return;
        }
        if (edit != null && blocks.isBlockedEitherWay(caller, peer)) {
            throw new RequestFailure(FORBIDDEN, "Messaging unavailable.");
        }
        // Only a visible original send can be changed, even on retries or concurrent requests.
        String update = edit == null
                ? "content = NULL, deleted_at = clock_timestamp(), edited_at = NULL"
                : "content = :text, edited_at = clock_timestamp()";
        var query = db.sql("UPDATE messages SET " + update + """
                , updated_at = clock_timestamp()
                WHERE id = :id AND conversation_id = :chat AND sender_id = :caller
                  AND deleted_at IS NULL AND created_at > clock_timestamp() - interval '120 seconds'
                  AND EXISTS (SELECT 1 FROM visible_messages WHERE id = :id AND viewer_id = :caller)
                """ + (edit == null ? "" : " AND message_type = 'TEXT'"))
                .param("chat", chat).param("caller", caller).param("id", id);
        if (edit != null) query = query.param("text", edit);
        if (query.update() != 1) throw new RequestFailure(CONFLICT, "Message unavailable or two-minute window closed.");
        if (edit == null) db.sql("DELETE FROM message_attachments WHERE message_id = ?").param(id).update();
        invalidate(chat, caller);
        invalidate(chat, peer);
    }

    private void invalidate(long chat, long user) {
        db.sql("""
                UPDATE conversation_participants SET history_version = history_version + 1
                WHERE conversation_id = ? AND user_id = ?
                """).params(chat, user).update();
        changes.refresh(chat, user);
    }
}
