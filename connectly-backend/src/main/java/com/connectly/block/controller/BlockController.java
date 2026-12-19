package com.connectly.block.controller;

import com.connectly.block.dto.BlockView;
import com.connectly.block.service.BlockService;
import jakarta.validation.constraints.Positive;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/blocks")
public class BlockController {
    private final BlockService blocks;

    public BlockController(BlockService blocks) {
        this.blocks = blocks;
    }

    @PostMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(Principal caller, @PathVariable @Positive long userId) {
        blocks.block(Long.parseLong(caller.getName()), userId);
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(Principal caller, @PathVariable @Positive long userId) {
        blocks.unblock(Long.parseLong(caller.getName()), userId);
    }

    @GetMapping
    public List<BlockView> list(Principal caller) {
        return blocks.list(Long.parseLong(caller.getName()));
    }
}
