package com.company.diary.doc;

import com.company.diary.entity.BlockType;

/**
 * A paragraph or list item of a free entry.
 */
public class BlockDoc {

    private BlockType type = BlockType.PARAGRAPH;
    private String text = "";

    public BlockType getType() {
        return type;
    }

    public void setType(final BlockType type) {
        this.type = type;
    }

    public String getText() {
        return text;
    }

    public void setText(final String text) {
        this.text = text;
    }

    public static BlockDoc of(final BlockType type, final String text) {
        BlockDoc block = new BlockDoc();
        block.setType(type);
        block.setText(text);
        return block;
    }
}
