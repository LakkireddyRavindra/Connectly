package com.connectly.block.service;

import com.connectly.block.dto.BlockView;
import com.connectly.block.repository.BlockRepository;
import com.connectly.common.exception.RequestFailure;
import com.connectly.user.service.UserService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BlockService {
    private final BlockRepository blocks;
    private final UserService users;

    public BlockService(BlockRepository blocks, UserService users) {
        this.blocks = blocks;
        this.users = users;
    }

    public boolean isBlockedEitherWay(long a, long b) {
        return blocks.existsBetween(a, b);
    }

    @Transactional
    public void block(long owner, long target) {
        if (owner == target) {
            throw new RequestFailure(HttpStatus.BAD_REQUEST, "You cannot block yourself.");
        }
        users.lockPair(owner, target);
        blocks.add(owner, target);
    }

    @Transactional
    public void unblock(long owner, long target) {
        blocks.remove(owner, target);
    }

    public List<BlockView> list(long owner) {
        return blocks.list(owner);
    }
}
