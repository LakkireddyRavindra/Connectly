package com.connectly.block.repository;

import com.connectly.block.dto.BlockView;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class BlockRepository {
    private final JdbcClient db;

    public BlockRepository(JdbcClient db) {
        this.db = db;
    }

    public boolean existsBetween(long a, long b) {
        return db.sql("""
                SELECT EXISTS (SELECT 1 FROM user_blocks
                    WHERE (blocker_id, blocked_id) IN ((?, ?), (?, ?)))
                """).params(a, b, b, a).query(Boolean.class).single();
    }

    public void add(long owner, long target) {
        db.sql("INSERT INTO user_blocks(blocker_id, blocked_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
                .params(owner, target).update();
    }

    public void remove(long owner, long target) {
        db.sql("DELETE FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?")
                .params(owner, target).update();
    }

    public List<BlockView> list(long owner) {
        return db.sql("SELECT blocked_id AS user_id, created_at FROM user_blocks WHERE blocker_id = ? ORDER BY id DESC")
                .param(owner).query((rs, row) -> new BlockView(rs.getLong(1), rs.getTimestamp(2).toInstant())).list();
    }
}
