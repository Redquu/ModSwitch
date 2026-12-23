package com.modswitch.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.util.Map;

public class ModDetailsScreen extends Screen {

    private final Screen parent;
    private final ModFile mod;

    public ModDetailsScreen(
            Screen parent,
            ModFile mod
    ) {
        super(Component.literal(mod.getName()));
        this.parent = parent;
        this.mod = mod;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;

        StringWidget title = new StringWidget(
                Component.literal(this.mod.getName()),
                this.font
        );

        title.setPosition(
                centerX - title.getWidth() / 2,
                20
        );

        this.addRenderableWidget(title);

        StringWidget id = new StringWidget(
                Component.literal(
                        this.mod.getId()
                                + "  •  "
                                + this.mod.getVersion()
                ),
                this.font
        );

        id.setPosition(
                centerX - id.getWidth() / 2,
                40
        );

        this.addRenderableWidget(id);

        int contentX = 40;
        int contentWidth = this.width - 80;

        int currentY = 70;

        MultiLineTextWidget description = new MultiLineTextWidget(
                Component.literal(
                        this.mod.getDescription().isBlank()
                                ? Lang.trs("modswitch.details.no_description")
                                : this.mod.getDescription()
                ),
                this.font
        );

        description.setMaxWidth(contentWidth);
        description.setPosition(contentX, currentY);

        this.addRenderableWidget(description);

        currentY += Math.max(40, description.getHeight() + 15);

        StringWidget file = new StringWidget(
                Component.literal(
                        "File: " + this.mod.getFileName()
                ),
                this.font
        );

        file.setPosition(contentX, currentY);

        this.addRenderableWidget(file);

        currentY += 18;

        String sizeText;

        try {
            long bytes = Files.size(this.mod.getFile());
            double megabytes = bytes / 1024.0 / 1024.0;

            sizeText = String.format(
                    "Size: %.2f MB",
                    megabytes
            );
        } catch (Exception exception) {
            sizeText = "Size: unknown";
        }

        StringWidget size = new StringWidget(
                Component.literal(sizeText),
                this.font
        );

        size.setPosition(contentX, currentY);

        this.addRenderableWidget(size);

        currentY += 22;

        currentY = addDependencySection(
                "Depends",
                this.mod.getDepends(),
                contentX,
                currentY,
                contentWidth
        );

        currentY += 8;

        currentY = addDependencySection(
                "Recommends",
                this.mod.getRecommends(),
                contentX,
                currentY,
                contentWidth
        );

        currentY += 8;

        currentY = addDependencySection(
                "Suggests",
                this.mod.getSuggests(),
                contentX,
                currentY,
                contentWidth
        );

        currentY += 8;

        currentY = addDependencySection(
                "Conflicts",
                this.mod.getConflicts(),
                contentX,
                currentY,
                contentWidth
        );

        currentY += 8;

        addDependencySection(
                "Breaks",
                this.mod.getBreaks(),
                contentX,
                currentY,
                contentWidth
        );

        int buttonWidth = 200;
        int buttonHeight = 20;

        this.addRenderableWidget(
                Button.builder(
                        CommonComponents.GUI_BACK,
                        button -> this.onClose()
                ).bounds(
                        centerX - buttonWidth / 2,
                        this.height - 30,
                        buttonWidth,
                        buttonHeight
                ).build()
        );
    }

    private int addDependencySection(
            String title,
            Map<String, java.util.List<String>> dependencies,
            int x,
            int y,
            int maxWidth
    ) {
        if (dependencies.isEmpty()) {
            return y;
        }

        StringWidget sectionTitle = new StringWidget(
                Component.literal(title),
                this.font
        );

        sectionTitle.setPosition(x, y);

        this.addRenderableWidget(sectionTitle);

        y += 16;

        StringBuilder text = new StringBuilder();

        for (Map.Entry<String, java.util.List<String>> entry :
                dependencies.entrySet()) {

            if (text.length() > 0) {
                text.append("\n");
            }

            text.append(entry.getKey());

            if (!entry.getValue().isEmpty()) {
                text.append("  ");

                text.append(
                        String.join(
                                " OR ",
                                entry.getValue()
                        )
                );
            }
        }

        MultiLineTextWidget dependencyWidget =
                new MultiLineTextWidget(
                        Component.literal(text.toString()),
                        this.font
                );

        dependencyWidget.setMaxWidth(maxWidth);
        dependencyWidget.setPosition(x + 8, y);

        this.addRenderableWidget(dependencyWidget);

        return y + dependencyWidget.getHeight();
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public void renderBackground(
            GuiGraphics guiGraphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        guiGraphics.fill(
                0,
                0,
                this.width,
                this.height,
                0xFF101010
        );
    }
}