package pureneko.conveyor_belt_plus.client.screens;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import pureneko.conveyor_belt_plus.network.NetworkChannel;
import org.lwjgl.glfw.GLFW;
import pureneko.conveyor_belt_plus.blocks.SplitterValve;
import pureneko.conveyor_belt_plus.filter.FilterRule;
import pureneko.conveyor_belt_plus.network.SplitterNetworking.Edit;
import pureneko.conveyor_belt_plus.screen.SplitterMenu;
import pureneko.conveyor_belt_plus.screen.SplitterMenu.Control;
import pureneko.conveyor_belt_plus.util.ItemRate;

/** A compact panel that fits a 320x240 scaled viewport without covering inventory slots. */
public final class SplitterScreen extends AbstractContainerScreen<SplitterMenu> {
    private static final ResourceLocation CONTAINER = ResourceLocation.tryParse("minecraft:textures/gui/container/generic_54.png");
    private static final Direction[] FACES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final int TEXT = 0x404040, WARN = 0xAA0000;
    private final Button[] faces = new Button[4];
    private Direction face;
    private int selected;
    private Button enabled, mode;
    private EditBox input, output, tag;
    private boolean invalidTag;
    private int seenInput, seenOutput;

    public SplitterScreen(SplitterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = SplitterMenu.INVENTORY_Y + 82;
        inventoryLabelY = SplitterMenu.INVENTORY_Y - 12;
        face = menu.initialFace;
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("screen.conveyor_belt_plus.valve." + key, args);
    }

    private SplitterValve valve() { return menu.splitter.valve(face); }

    private Component role(Direction dir) {
        return tr(menu.splitter.outgoingBeltTier(dir) > 0 ? "sending"
                : menu.splitter.isPortUsed(dir) ? "receiving" : "unused");
    }

    @Override protected void init() {
        String oldTag = tag == null ? null : tag.getValue();
        String oldInput = input == null ? null : input.getValue();
        String oldOutput = output == null ? null : output.getValue();
        super.init();
        if (menu.splitter == null) return;
        for (int i = 0; i < FACES.length; i++) {
            var dir = FACES[i];
            faces[i] = addRenderableWidget(Button.builder(tr(dir.getName()), b -> {
                commitRates();
                face = dir;
                selected = 0;
                selectRule(0);
                readRates();
            }).bounds(leftPos + 8 + i * 41, topPos + 19, 37, 18).build());
        }
        enabled = addRenderableWidget(Button.builder(Component.empty(), b ->
                send(Control.ENABLED, String.valueOf(!valve().enabled())))
                .bounds(leftPos + 8, topPos + 41, 78, 18).tooltip(Tooltip.create(tr("switch_help"))).build());
        mode = addRenderableWidget(Button.builder(Component.empty(), b ->
                send(Control.WHITELIST, String.valueOf(!valve().whitelist())))
                .bounds(leftPos + 90, topPos + 41, 78, 18).tooltip(Tooltip.create(tr("mode_help"))).build());
        input = rateField(36, "input");
        output = rateField(118, "output");
        tag = addRenderableWidget(new EditBox(font, leftPos + 36, topPos + 106, 110, 16, tr("tag")));
        tag.setMaxLength(256);
        tag.setHint(Component.literal("#forge:ingots/iron"));
        var tagHelp = Tooltip.create(tr("tag_help"));
        tag.setTooltip(tagHelp);
        tag.setResponder(value -> {
            invalidTag = false;
            tag.setTooltip(value.isEmpty() ? tagHelp : null);
        });
        addRenderableWidget(Button.builder(Component.literal("+"), b -> applyTag())
                .bounds(leftPos + 150, topPos + 105, 18, 18).tooltip(Tooltip.create(tr("add_tag"))).build());
        if (oldTag == null) {
            readRates();
            selectRule(selected);
        } else {
            tag.setValue(oldTag);
            input.setValue(oldInput);
            output.setValue(oldOutput);
        }
    }

    private EditBox rateField(int x, String name) {
        var field = addRenderableWidget(new EditBox(font, leftPos + x, topPos + 63, 50, 16, tr(name)));
        field.setMaxLength(7);
        field.setFilter(s -> s.isEmpty() || s.matches("[0-9]{1,7}") && Integer.parseInt(s) <= ItemRate.MAX);
        field.setHint(tr("unlimited"));
        field.setTooltip(Tooltip.create(tr("rate_help")));
        return field;
    }

    private static String number(int value) { return value == ItemRate.UNLIMITED ? "" : Integer.toString(value); }

    private void readRates() {
        input.setValue(number(seenInput = valve().inputRate()));
        output.setValue(number(seenOutput = valve().outputRate()));
    }

    private void commitRates() {
        if (input == null) return;
        if (!input.getValue().equals(number(seenInput))) {
            seenInput = input.getValue().isEmpty() ? -1 : Integer.parseInt(input.getValue());
            send(Control.INPUT, String.valueOf(seenInput));
            input.setValue(number(seenInput));
        }
        if (!output.getValue().equals(number(seenOutput))) {
            seenOutput = output.getValue().isEmpty() ? -1 : Integer.parseInt(output.getValue());
            send(Control.OUTPUT, String.valueOf(seenOutput));
            output.setValue(number(seenOutput));
        }
    }

    private void send(Control control, String value) {
        NetworkChannel.sendToServer(new Edit(menu.containerId, face, control, selected, value));
    }

    private void selectRule(int slot) {
        selected = slot;
        var rule = valve().rule(slot);
        tag.setValue(rule.isTagRule() ? rule.tagId() : "");
    }

    private void applyTag() {
        try {
            var rule = FilterRule.tag(tag.getValue());
            send(Control.TAG, rule.tagId());
            invalidTag = false;
            setFocused(null);
        } catch (IllegalArgumentException ex) { invalidTag = true; }
    }

    public record GhostTarget(int slot, Rect2i area) {}

    public List<GhostTarget> ghostTargets() {
        var result = new ArrayList<GhostTarget>(SplitterValve.SLOTS);
        for (int i = 0; i < SplitterValve.SLOTS; i++)
            result.add(new GhostTarget(i, new Rect2i(leftPos + 79 + i * 18, topPos + 83, 18, 18)));
        return result;
    }

    public void acceptGhost(int slot, ItemStack stack) {
        if (stack.isEmpty() || menu.splitter == null) return;
        selected = slot;
        tag.setValue("");
        send(Control.ITEM, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (menu.splitter == null) return false;
        if (input.isFocused() || output.isFocused()) commitRates();
        for (var target : ghostTargets()) {
            if (!target.area.contains((int) x, (int) y)) continue;
            setFocused(null);
            selectRule(target.slot);
            if (button == 1) {
                send(Control.CLEAR, "");
                tag.setValue("");
            } else if (button == 0 && !menu.getCarried().isEmpty()) acceptGhost(selected, menu.getCarried());
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (getFocused() instanceof EditBox field && field.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (field == tag) applyTag();
                else { commitRates(); setFocused(null); }
            } else if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (field != tag) readRates();
                setFocused(null);
            } else if (key == GLFW.GLFW_KEY_TAB) {
                commitRates();
                setFocused(field == input ? output : field == output ? tag : input);
            } else field.keyPressed(key, scan, mods);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void onClose() {
        commitRates();
        super.onClose();
    }

    @Override protected void renderBg(GuiGraphics g, float delta, int mouseX, int mouseY) {
        if (menu.splitter == null) return;
        int x = leftPos, y = topPos;
        // Vanilla chest atlas. Stretch only the blank panel between header and inventory.
        int inventoryTop = SplitterMenu.INVENTORY_Y - 14;
        g.blit(CONTAINER, x, y, 0, 0, imageWidth, 17);
        g.blit(CONTAINER, x, y + 17, imageWidth, inventoryTop - 17, 0f, 5f, imageWidth, 12, 256, 256);
        g.blit(CONTAINER, x, y + inventoryTop, 0, 126, imageWidth, 96);
        for (int i = 0; i < FACES.length; i++) faces[i].active = FACES[i] != face;
        for (var target : ghostTargets()) {
            int sx = target.area.getX(), sy = target.area.getY();
            g.blit(CONTAINER, sx, sy, 7, 17, 18, 18);
            if (selected == target.slot) g.renderOutline(sx, sy, 18, 18, 0xFFFFFF80);
            var rule = valve().rule(target.slot);
            if (!rule.isEmpty()) {
                g.renderItem(rule.icon(), sx + 1, sy + 1);
                if (rule.isTagRule()) {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 200);
                    g.drawString(font, "#", sx + 11, sy + 9, 0xFFFFFF87);
                    g.pose().popPose();
                }
            }
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        if (menu.splitter == null) return;
        super.renderLabels(g, mx, my);
        Component status = tr("status", tr(face.getName()), role(face));
        if (font.width(title) + font.width(status) > 155) status = role(face);
        g.drawString(font, status, imageWidth - 8 - font.width(status), titleLabelY, valve().enabled() ? TEXT : WARN, false);
        g.drawString(font, tr("input"), 8, 67, TEXT, false);
        g.drawString(font, tr("output"), 90, 67, TEXT, false);
        g.drawString(font, tr("filter"), 8, 88, TEXT, false);
        g.drawString(font, tr("tag"), 8, 110, TEXT, false);
        g.drawString(font, tr(invalidTag ? "invalid" : "help"), 8, 126, invalidTag ? WARN : TEXT, false);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        if (menu.splitter == null) { onClose(); return; }
        var valve = valve();
        if (!input.isFocused() && !output.isFocused()
                && (seenInput != valve.inputRate() || seenOutput != valve.outputRate())) readRates();
        enabled.setMessage(tr(valve.enabled() ? "open" : "closed"));
        mode.setMessage(Component.translatable("screen.conveyor_belt_plus.filter_" + (valve.whitelist() ? "whitelist" : "blacklist")));
        renderBackground(g);
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
        for (var target : ghostTargets()) if (target.area.contains(mx, my)) {
            var rule = valve.rule(target.slot);
            var text = rule.isEmpty() ? tr("empty", target.slot + 1)
                    : rule.isTagRule() ? Component.literal("#" + rule.tagId()) : rule.icon().getHoverName();
            g.renderComponentTooltip(font, List.of(text, tr("marker_help")), mx, my);
        }
    }
}
