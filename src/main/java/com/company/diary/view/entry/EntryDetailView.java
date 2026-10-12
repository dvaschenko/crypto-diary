package com.company.diary.view.entry;

import com.company.diary.entity.Block;
import com.company.diary.entity.BlockType;
import com.company.diary.entity.Entry;
import com.company.diary.entity.EntryKind;
import com.company.diary.vault.VaultLockedException;
import com.company.diary.vault.VaultService;
import com.company.diary.vault.VaultUiEvent;
import org.springframework.context.event.EventListener;
import com.company.diary.view.main.MainView;
import com.company.diary.view.vault.VaultDialogs;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Route;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.action.DialogAction;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.DataContext;
import io.jmix.flowui.view.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Route(value = "entries/:id", layout = MainView.class)
@ViewController(id = "Entry.detail")
@ViewDescriptor(path = "entry-detail-view.xml")
@EditedEntityContainer("entryDc")
public class EntryDetailView extends StandardDetailView<Entry> implements BlockEditor.Callbacks {

    @ViewComponent
    private VerticalLayout blocksBox;
    @ViewComponent
    private Span saveStatus;
    @ViewComponent
    private CollectionContainer<Block> blocksDc;
    @ViewComponent
    private DataContext dataContext;
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private VaultService vaultService;
    @Autowired
    private VaultDialogs vaultDialogs;
    @Autowired
    private Dialogs dialogs;

    private final List<BlockEditor> editors = new ArrayList<>();
    /** Plaintext of locked blocks as last sealed, by block id. */
    private final Map<UUID, String> sealedText = new HashMap<>();
    /** Locked-block edits not yet sealed (e.g. the vault was closed), by block id. */
    private final Map<UUID, String> pending = new HashMap<>();

    @Subscribe
    public void onInit(final InitEvent event) {
        // autosave reports in saveStatus instead of a toast every few seconds
        setShowSaveNotification(false);
    }

    @Subscribe
    public void onInitEntity(final InitEntityEvent<Entry> event) {
        Entry entry = event.getEntity();
        entry.setEntryDate(LocalDate.now());
        entry.setKind(EntryKind.FREE);
    }

    @Subscribe
    public void onReady(final ReadyEvent event) {
        if (blocksDc.getItems().isEmpty()) {
            addBlock();
        } else {
            rebuildEditors();
        }
        Shortcuts.addShortcutListener(blocksBox, this::addBlock, Key.ENTER, KeyModifier.CONTROL)
                .listenOn(blocksBox);
    }

    @Subscribe(id = "addBlockButton", subject = "clickListener")
    public void onAddBlockButtonClick(final ClickEvent<JmixButton> event) {
        addBlock();
    }

    private void addBlock() {
        Block block = dataContext.create(Block.class);
        block.setEntry(getEditedEntity());
        block.setType(BlockType.PARAGRAPH);
        block.setPosition(blocksDc.getItems().size());
        blocksDc.getMutableItems().add(block);
        rebuildEditors();
    }

    private List<Block> sortedBlocks() {
        return blocksDc.getItems().stream().sorted(Comparator.comparing(Block::getPosition)).toList();
    }

    private void rebuildEditors() {
        blocksBox.removeAll();
        editors.clear();
        for (Block block : sortedBlocks()) {
            BlockEditor editor = new BlockEditor(block,
                    messageBundle.getMessage("block.hidden"),
                    messageBundle.getMessage("block.reveal"),
                    messageBundle.getMessage("block.lost"), this);
            String known = pending.containsKey(block.getId()) ? pending.get(block.getId())
                    : sealedText.get(block.getId());
            if (known != null && vaultService.isUnlocked()) {
                editor.showRevealed(known);
            }
            editors.add(editor);
            blocksBox.add(editor);
        }
    }

    @Override
    public void textChanged(final BlockEditor editor, final String text) {
        Block block = editor.getBlock();
        if (!Boolean.TRUE.equals(block.getContent().getLocked())) {
            block.getContent().setPlain(text);
            saveNow();
            return;
        }
        pending.put(block.getId(), text);
        if (vaultService.isUnlocked()) {
            saveNow();
        } else {
            saveStatus.setText(messageBundle.getMessage("notSavedLocked"));
            vaultDialogs.ensureUnlocked(this::saveNow);
        }
    }

    @Override
    public void toggleLock(final BlockEditor editor) {
        vaultDialogs.ensureUnlocked(() -> {
            Block block = editor.getBlock();
            UUID id = block.getId();
            if (Boolean.TRUE.equals(block.getContent().getLocked())) {
                String plain = pending.containsKey(id) ? pending.remove(id)
                        : sealedText.containsKey(id) ? sealedText.get(id)
                        : vaultService.reveal(block.getContent(), vaultService.blockAad(block));
                block.getContent().setLocked(false);
                block.getContent().setCipher(null);
                block.getContent().setNonce(null);
                block.getContent().setPlain(plain);
                sealedText.remove(id);
            } else {
                String plain = editor.getText();
                vaultService.seal(block.getContent(), plain, vaultService.blockAad(block));
                sealedText.put(id, plain);
            }
            saveNow();
            rebuildEditors();
        });
    }

    @Override
    public void reveal(final BlockEditor editor) {
        vaultDialogs.ensureUnlocked(this::revealAll);
    }

    private void revealAll() {
        for (BlockEditor editor : editors) {
            Block block = editor.getBlock();
            if (Boolean.TRUE.equals(block.getContent().getLocked())
                    && !Boolean.TRUE.equals(block.getContent().getLost()) && !editor.isRevealed()) {
                String plain = vaultService.reveal(block.getContent(), vaultService.blockAad(block));
                sealedText.put(block.getId(), plain);
                editor.showRevealed(plain);
            }
        }
    }

    @Override
    public void move(final BlockEditor editor, final int delta) {
        List<Block> sorted = sortedBlocks();
        int from = sorted.indexOf(editor.getBlock());
        int to = from + delta;
        if (to < 0 || to >= sorted.size()) {
            return;
        }
        sorted.get(to).setPosition(from);
        editor.getBlock().setPosition(to);
        saveNow();
        rebuildEditors();
    }

    @Override
    public void remove(final BlockEditor editor) {
        Block block = editor.getBlock();
        boolean empty = !Boolean.TRUE.equals(block.getContent().getLocked()) && editor.getText().isBlank();
        if (empty) {
            removeBlock(editor);
            return;
        }
        dialogs.createOptionDialog()
                .withHeader(messageBundle.getMessage("block.deleteHeader"))
                .withText(messageBundle.getMessage("block.deleteText"))
                .withActions(
                        new DialogAction(DialogAction.Type.YES).withHandler(e -> removeBlock(editor)),
                        new DialogAction(DialogAction.Type.NO))
                .open();
    }

    private void removeBlock(final BlockEditor editor) {
        Block block = editor.getBlock();
        blocksDc.getMutableItems().remove(block);
        dataContext.remove(block);
        List<Block> sorted = sortedBlocks();
        for (int i = 0; i < sorted.size(); i++) {
            sorted.get(i).setPosition(i);
        }
        sealedText.remove(block.getId());
        pending.remove(block.getId());
        saveNow();
        rebuildEditors();
    }

    /**
     * The vault was closed (idle, header button, session end): hide decrypted text again.
     * Pending edits stay in memory and are sealed after the next unlock.
     */
    @EventListener
    public void onVaultUiEvent(final VaultUiEvent event) {
        if (event.isLocked()) {
            sealedText.clear();
            rebuildEditors();
        }
    }

    @Override
    public boolean hasUnsavedChanges() {
        return super.hasUnsavedChanges() || !pending.isEmpty();
    }

    @Subscribe
    public void onBeforeSave(final BeforeSaveEvent event) {
        if (pending.isEmpty()) {
            return;
        }
        if (vaultService.isUnlocked()) {
            sealPending();
        } else {
            event.preventSave();
            vaultDialogs.ensureUnlocked(() -> {
                sealPending();
                event.resume();
            });
        }
    }

    private void sealPending() {
        for (Map.Entry<UUID, String> e : new ArrayList<>(pending.entrySet())) {
            Block block = blocksDc.getItem(e.getKey());
            vaultService.seal(block.getContent(), e.getValue(), vaultService.blockAad(block));
            sealedText.put(e.getKey(), e.getValue());
            pending.remove(e.getKey());
        }
    }

    /**
     * Seals pending locked edits and saves the entry. Public for UI tests.
     */
    public void saveNow() {
        try {
            sealPending();
            dataContext.save();
            if (vaultService.isUnlocked()) {
                vaultService.touch();
            }
            saveStatus.setText(messageBundle.getMessage("saved"));
        } catch (VaultLockedException e) {
            saveStatus.setText(messageBundle.getMessage("notSavedLocked"));
        }
    }
}
