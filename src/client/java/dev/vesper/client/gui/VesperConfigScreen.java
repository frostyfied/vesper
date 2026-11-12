package dev.vesper.client.gui;

import dev.vesper.ai.ollama.OllamaClient;
import dev.vesper.ai.ollama.OllamaModelList;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class VesperConfigScreen extends Screen {
	private final Screen parent;
	private ModelListWidget modelListWidget;
	private String selectedModel;
	private String statusText = "Checking Ollama connection...";
	private int statusColor = 0xAAAAAA;
	private boolean isLoading = true;
	private Button saveButton;

	public VesperConfigScreen(Screen parent) {
		super(Component.literal("Vesper Configuration & Model Selector"));
		this.parent = parent;
		this.selectedModel = VesperConfig.get().model;
	}

	@Override
	protected void init() {
		this.modelListWidget = new ModelListWidget(this.minecraft, this.width, this.height - 96, 40, 24);
		this.addWidget(this.modelListWidget);

		int buttonY = this.height - 36;
		int buttonWidth = 100;
		int spacing = 10;
		int startX = (this.width - (buttonWidth * 3 + spacing * 2)) / 2;

		this.saveButton = Button.builder(Component.literal("Save & Apply"), b -> this.saveAndClose())
			.bounds(startX, buttonY, buttonWidth, 20)
			.build();
		this.addRenderableWidget(this.saveButton);

		Button refreshButton = Button.builder(Component.literal("Refresh"), b -> this.fetchModels())
			.bounds(startX + buttonWidth + spacing, buttonY, buttonWidth, 20)
			.build();
		this.addRenderableWidget(refreshButton);

		Button cancelButton = Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
			.bounds(startX + (buttonWidth + spacing) * 2, buttonY, buttonWidth, 20)
			.build();
		this.addRenderableWidget(cancelButton);

		this.fetchModels();
	}

	private void fetchModels() {
		this.isLoading = true;
		this.statusText = "Querying Ollama at " + VesperConfig.get().ollamaUrl + "...";
		this.statusColor = 0xE0E0E0;
		this.modelListWidget.clearAllEntries();

		OllamaClient client = new OllamaClient();
		client.checkConnection().thenAccept(connected -> {
			if (!connected) {
				this.minecraft.execute(() -> {
					this.isLoading = false;
					this.statusText = "Ollama is Offline. Ensure 'ollama serve' is running.";
					this.statusColor = 0xFF5555;
				});
				return;
			}

			client.listModels().thenAccept(modelList -> {
				this.minecraft.execute(() -> {
					this.isLoading = false;
					this.statusText = "Ollama Online (" + modelList.models().size() + " models detected)";
					this.statusColor = 0x55FF55;

					for (OllamaModelList.OllamaModelItem item : modelList.models()) {
						this.modelListWidget.addModel(item.name(), formatSize(item.size()));
					}
				});
			});
		}).exceptionally(ex -> {
			this.minecraft.execute(() -> {
				this.isLoading = false;
				this.statusText = "Connection error: " + ex.getMessage();
				this.statusColor = 0xFF5555;
			});
			return null;
		});
	}

	private void saveAndClose() {
		if (this.selectedModel != null && !this.selectedModel.isBlank()) {
			VesperConfigData config = VesperConfig.get();
			config.model = this.selectedModel;
			VesperConfig.save();
			if (this.minecraft.player != null) {
				this.minecraft.player.displayClientMessage(
					Component.literal("§a[Vesper] Active model set to: §f" + this.selectedModel),
					false
				);
			}
		}
		this.onClose();
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		this.renderTransparentBackground(graphics);
	}

	@Override
	protected void renderBlurredBackground(float delta) {
		// Disabled to prevent Minecraft's full-screen post-processing blur
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		this.modelListWidget.render(graphics, mouseX, mouseY, partialTick);

		// Header
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);

		// Status banner
		graphics.drawCenteredString(this.font, this.statusText, this.width / 2, 26, this.statusColor);
	}

	private static String formatSize(long bytes) {
		if (bytes <= 0) return "0 B";
		double gb = bytes / (1024.0 * 1024.0 * 1024.0);
		if (gb >= 1.0) {
			return String.format("%.1f GB", gb);
		}
		double mb = bytes / (1024.0 * 1024.0);
		return String.format("%.0f MB", mb);
	}

	// Inner list widget for models
	public class ModelListWidget extends ObjectSelectionList<ModelListWidget.ModelEntry> {
		public ModelListWidget(Minecraft minecraft, int width, int height, int y, int itemHeight) {
			super(minecraft, width, height, y, itemHeight);
		}

		public void clearAllEntries() {
			this.clearEntries();
		}

		public void addModel(String modelName, String formattedSize) {
			ModelEntry entry = new ModelEntry(modelName, formattedSize);
			this.addEntry(entry);
			if (entry.modelName.equalsIgnoreCase(selectedModel)) {
				this.setSelected(entry);
			}
		}

		public class ModelEntry extends ObjectSelectionList.Entry<ModelEntry> {
			final String modelName;
			final String formattedSize;

			public ModelEntry(String modelName, String formattedSize) {
				this.modelName = modelName;
				this.formattedSize = formattedSize;
			}

			@Override
			public Component getNarration() {
				return Component.literal(modelName);
			}

			@Override
			public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean isHovered, float partialTick) {
				boolean isActive = this.modelName.equalsIgnoreCase(selectedModel);
				int nameColor = isActive ? 0x55FF55 : (isHovered ? 0xFFFF55 : 0xFFFFFF);

				String displayPrefix = isActive ? "[Active] " : "  ";
				graphics.drawString(font, displayPrefix + this.modelName, left + 4, top + (height - 8) / 2, nameColor);
				graphics.drawString(font, this.formattedSize, left + width - font.width(this.formattedSize) - 8, top + (height - 8) / 2, 0x888888);
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				if (button == 0) {
					selectedModel = this.modelName;
					setSelected(this);
					return true;
				}
				return false;
			}
		}
	}
}
