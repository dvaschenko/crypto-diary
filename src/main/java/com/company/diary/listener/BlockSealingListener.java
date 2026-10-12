package com.company.diary.listener;

import com.company.diary.entity.Block;
import com.company.diary.entity.SecretText;
import com.company.diary.vault.VaultService;
import io.jmix.core.event.EntitySavingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Safety net: a locked block never reaches the database as plaintext.
 */
@Component
public class BlockSealingListener {

    private final VaultService vaultService;

    public BlockSealingListener(final VaultService vaultService) {
        this.vaultService = vaultService;
    }

    @EventListener
    public void onBlockSaving(final EntitySavingEvent<Block> event) {
        Block block = event.getEntity();
        SecretText content = block.getContent();
        if (Boolean.TRUE.equals(content.getLost())) {
            return;
        }
        if (Boolean.TRUE.equals(content.getLocked())) {
            if (content.getPlain() != null) {
                vaultService.seal(content, content.getPlain(), vaultService.blockAad(block));
            }
            if (content.getCipher() == null) {
                throw new IllegalStateException("Locked block without ciphertext: " + block.getId());
            }
        } else {
            content.setCipher(null);
            content.setNonce(null);
        }
    }
}
