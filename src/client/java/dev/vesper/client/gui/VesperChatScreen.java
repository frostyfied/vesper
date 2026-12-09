package dev.vesper.client.gui;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.vesper.ai.ollama.OllamaChatMessage;
import dev.vesper.client.voice.VesperVoiceClient;
import dev.vesper.client.voice.VesperVoiceRecorder;
import dev.vesper.config.VesperConfig;
import dev.vesper.entity.VesperEntity;
import dev.vesper.network.CompanionActionPayload;
import dev.vesper.network.RequestChatHistoryPayload;
import dev.vesper.network.SendDialoguePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Type;
import java.util.List;

/**
 * Dedicated conversation interface for Vesper.
 * Provides real-time dialogue exchange, companion health/mode display,
 * scrollable chat history, quick action toggles, and seamless settings access.
 */
public class VesperChatScreen extends Screen {

	private final int companionId;
	private String companionName = "Vesper";
	private float health = 20.0f;
	private float maxHealth = 20.0f;
	private boolean isSitting = false;
	private float distanceMeters = -1.0f;
	private boolean isThinking = false;
	private boolean historyRequested = false;
	private String modelType = "astromech";

	private ChatListWidget chatWidget;
	private EditBox inputBox;
	private Button micButton;
	private Button sendButton;
	private Button toggleSitButton;
	private Button toggleModelButton;
	private Button settingsButton;
	private Button closeButton;

	public VesperChatScreen(VesperEntity companion) {
		super(Component.literal("Conversation with Vesper"));
		this.companionId = companion.getId();
		this.companionName = companion.getName().getString();
		this.health = companion.getHealth();
		this.maxHealth = companion.getMaxHealth();
		this.isSitting = companion.isOrderedToSit();
		this.modelType = companion.getModelType();
		if (Minecraft.getInstance().player != null) {
			this.distanceMeters = Minecraft.getInstance().player.distanceTo(companion);
		}
	}

	public VesperChatScreen(int companionId) {
		super(Component.literal("Conversation with Vesper"));
		this.companionId = companionId;
		if (Minecraft.getInstance().level != null) {
			Entity e = Minecraft.getInstance().level.getEntity(companionId);
			if (e instanceof VesperEntity v) {
				this.companionName = v.getName().getString();
				this.health = v.getHealth();
				this.maxHealth = v.getMaxHealth();
				this.isSitting = v.isOrderedToSit();
				this.modelType = v.getModelType();
				if (Minecraft.getInstance().player != null) {
					this.distanceMeters = Minecraft.getInstance().player.distanceTo(v);
				}
			}
		}
	}

	public int getCompanionId() {
		return this.companionId;
	}

	@Override
	protected void init() {
		super.init();

		int modalWidth = Math.min(460, this.width - 24);
		int modalHeight = Math.min(320, this.height - 24);
		int left = (this.width - modalWidth) / 2;
		int top = (this.height - modalHeight) / 2;

		// Header button: Cycle Model Chassis
		this.toggleModelButton = Button.builder(
			Component.literal(getChassisButtonLabel(this.modelType)),
			b -> this.cycleModel()
		).bounds(left + modalWidth - 275, top + 8, 80, 20)
		 .tooltip(Tooltip.create(Component.literal("Switch companion chassis: Astromech Droid, Rollermech Transformer, or Celestial Sprite.")))
		 .build();
		this.addRenderableWidget(this.toggleModelButton);

		// Header button: Toggle Sit / Follow
		this.toggleSitButton = Button.builder(
			Component.literal(this.isSitting ? "Order Follow" : "Order Sit"),
			b -> this.toggleSit()
		).bounds(left + modalWidth - 190, top + 8, 80, 20)
		 .tooltip(Tooltip.create(Component.literal("Command Vesper to sit or resume following.")))
		 .build();
		this.addRenderableWidget(this.toggleSitButton);

		// Header button: Settings Screen shortcut
		this.settingsButton = Button.builder(
			Component.literal("Settings"),
			b -> this.openSettings()
		).bounds(left + modalWidth - 105, top + 8, 65, 20)
		 .tooltip(Tooltip.create(Component.literal("Open Vesper settings and customization.")))
		 .build();
		this.addRenderableWidget(this.settingsButton);

		// Header button: Close screen
		this.closeButton = Button.builder(
			Component.literal("X"),
			b -> this.onClose()
		).bounds(left + modalWidth - 35, top + 8, 25, 20)
		 .build();
		this.addRenderableWidget(this.closeButton);

		// Chat history list widget
		int listY = top + 34;
		int listH = modalHeight - 72;
		this.chatWidget = new ChatListWidget(this.minecraft, modalWidth - 16, listH, listY, 13);
		this.chatWidget.setX(left + 8);
		this.addRenderableWidget(this.chatWidget);

		// Bottom text input box, mic button, and send button
		int bottomY = top + modalHeight - 30;
		int sendW = 50;
		int micW = 42;
		int inputW = modalWidth - 16 - sendW - micW - 8;

		this.inputBox = new EditBox(this.font, left + 8, bottomY, inputW, 20, Component.literal("Message"));
		this.inputBox.setMaxLength(512);
		this.inputBox.setHint(Component.literal("§7Talk to " + this.companionName + "... (Press Enter to send)"));
		this.addRenderableWidget(this.inputBox);
		this.setInitialFocus(this.inputBox);

		this.micButton = Button.builder(
			Component.literal("Mic"),
			b -> this.toggleMic()
		).bounds(left + 8 + inputW + 4, bottomY, micW, 20)
		 .tooltip(Tooltip.create(Component.literal("Click to record microphone voice. Click again to transcribe and send.")))
		 .build();
		this.addRenderableWidget(this.micButton);

		this.sendButton = Button.builder(
			Component.literal("Send"),
			b -> this.sendMessage()
		).bounds(left + modalWidth - 8 - sendW, bottomY, sendW, 20)
		 .build();
		this.addRenderableWidget(this.sendButton);

		// Request recent chat history from server on first screen open
		if (!this.historyRequested) {
			this.historyRequested = true;
			ClientPlayNetworking.send(new RequestChatHistoryPayload(this.companionId));
		}
	}

	@Override
	public void tick() {
		super.tick();

		// Real-time synchronization of companion health, distance, and sitting state
		if (this.minecraft != null && this.minecraft.level != null) {
			Entity entity = this.minecraft.level.getEntity(this.companionId);
			if (entity instanceof VesperEntity companion) {
				if (!companion.isAlive()) {
					this.onClose();
					return;
				}
				this.health = companion.getHealth();
				this.maxHealth = companion.getMaxHealth();
				this.isSitting = companion.isOrderedToSit();
				if (this.minecraft.player != null) {
					this.distanceMeters = this.minecraft.player.distanceTo(companion);
				}
				if (this.toggleSitButton != null) {
					this.toggleSitButton.setMessage(Component.literal(this.isSitting ? "Order Follow" : "Order Sit"));
				}
			}
		}
	}

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
			this.sendMessage();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	private void sendMessage() {
		String text = this.inputBox.getValue().trim();
		if (text.isEmpty() || this.isThinking) {
			return;
		}

		String playerName = this.minecraft.player != null ? this.minecraft.player.getName().getString() : "You";
		this.chatWidget.addDialogueTurn("§e[" + playerName + "]:", text, 0xFFFF55, 0xE0E0E0);
		this.inputBox.setValue("");

		// Enter thinking state
		this.isThinking = true;
		this.chatWidget.setThinking(true);
		this.sendButton.active = false;

		// Dispatch dialogue packet to server
		ClientPlayNetworking.send(new SendDialoguePayload(this.companionId, text));
	}

	public void onDialogueReceived(String userPrompt, String responseText, String toolFeedback) {
		this.isThinking = false;
		this.chatWidget.setThinking(false);
		this.sendButton.active = true;

		if (toolFeedback != null && !toolFeedback.isBlank()) {
			this.chatWidget.addActionFeedback(toolFeedback);
		}

		if (responseText != null && !responseText.isBlank()) {
			this.chatWidget.addDialogueTurn("§b[" + this.companionName + "]:", responseText, 0x55FFFF, 0xFFFFFF);
		}
	}

	public void loadHistoryJson(String json) {
		if (json == null || json.isBlank() || json.equals("[]")) {
			return;
		}
		try {
			Type listType = new TypeToken<List<OllamaChatMessage>>(){}.getType();
			List<OllamaChatMessage> messages = new Gson().fromJson(json, listType);
			if (messages != null && !messages.isEmpty()) {
				this.chatWidget.clearAll();
				for (OllamaChatMessage msg : messages) {
					if ("user".equalsIgnoreCase(msg.role())) {
						String pName = this.minecraft.player != null ? this.minecraft.player.getName().getString() : "You";
						this.chatWidget.addDialogueTurn("§e[" + pName + "]:", msg.content(), 0xFFFF55, 0xE0E0E0);
					} else if ("assistant".equalsIgnoreCase(msg.role())) {
						this.chatWidget.addDialogueTurn("§b[" + this.companionName + "]:", msg.content(), 0x55FFFF, 0xFFFFFF);
					}
				}
			}
		} catch (Exception ignored) {
		}
	}

	private void toggleSit() {
		this.isSitting = !this.isSitting;
		if (this.toggleSitButton != null) {
			this.toggleSitButton.setMessage(Component.literal(this.isSitting ? "Order Follow" : "Order Sit"));
		}
		ClientPlayNetworking.send(new CompanionActionPayload(this.companionId, "toggle_sit"));
	}

	private void cycleModel() {
		String next;
		if ("astromech".equalsIgnoreCase(this.modelType)) {
			next = "transformer";
		} else if ("transformer".equalsIgnoreCase(this.modelType)) {
			next = "sprite";
		} else {
			next = "astromech";
		}
		this.modelType = next;
		if (this.toggleModelButton != null) {
			this.toggleModelButton.setMessage(Component.literal(getChassisButtonLabel(this.modelType)));
		}
		ClientPlayNetworking.send(new CompanionActionPayload(this.companionId, "cycle_model"));
	}

	private static String getChassisButtonLabel(String model) {
		if ("transformer".equalsIgnoreCase(model)) return "Chassis: Mech";
		if ("sprite".equalsIgnoreCase(model)) return "Chassis: Sprite";
		return "Chassis: Droid";
	}

	private void openSettings() {
		this.minecraft.setScreen(new VesperSettingsScreen(this, VesperConfig.get()));
	}

	private void toggleMic() {
		VesperVoiceRecorder recorder = VesperVoiceRecorder.getInstance();
		if (!recorder.isRecording()) {
			boolean started = recorder.startRecording();
			if (started) {
				if (this.micButton != null) this.micButton.setMessage(Component.literal("§cRec"));
				if (this.inputBox != null) this.inputBox.setHint(Component.literal("§cListening... Click [Rec] to transcribe"));
			}
		} else {
			byte[] wav = recorder.stopRecording();
			if (this.micButton != null) this.micButton.setMessage(Component.literal("..."));
			if (this.inputBox != null) this.inputBox.setHint(Component.literal("§eTranscribing speech..."));

			if (wav != null && wav.length > 44) {
				String url = VesperConfig.get().voiceServiceUrl;
				VesperVoiceClient.getInstance().transcribeAudio(url, wav).thenAccept(text -> {
					if (this.minecraft != null) {
						this.minecraft.execute(() -> {
							if (this.micButton != null) this.micButton.setMessage(Component.literal("Mic"));
							if (this.inputBox != null) {
								this.inputBox.setHint(Component.literal("§7Talk to " + this.companionName + "... (Press Enter to send)"));
								if (text != null && !text.isBlank()) {
									this.inputBox.setValue(text);
									this.sendMessage();
								}
							}
						});
					}
				}).exceptionally(ex -> {
					if (this.minecraft != null) {
						this.minecraft.execute(() -> {
							if (this.micButton != null) this.micButton.setMessage(Component.literal("Mic"));
							if (this.inputBox != null) {
								this.inputBox.setHint(Component.literal("§cSTT failed: " + ex.getMessage()));
							}
						});
					}
					return null;
				});
			} else {
				if (this.micButton != null) this.micButton.setMessage(Component.literal("Mic"));
				if (this.inputBox != null) this.inputBox.setHint(Component.literal("§7Talk to " + this.companionName + "... (Press Enter to send)"));
			}
		}
	}

	@Override
	public void onClose() {
		if (VesperVoiceRecorder.getInstance().isRecording()) {
			VesperVoiceRecorder.getInstance().stopRecording();
		}
		super.onClose();
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		this.renderTransparentBackground(graphics);
	}

	@Override
	protected void renderBlurredBackground(float delta) {
		// Disabled to prevent Minecraft's full-screen post-processing blur (ADR 023)
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		int modalWidth = Math.min(460, this.width - 24);
		int modalHeight = Math.min(320, this.height - 24);
		int left = (this.width - modalWidth) / 2;
		int top = (this.height - modalHeight) / 2;

		// Modal backdrop panel with subtle border
		graphics.fill(left, top, left + modalWidth, top + modalHeight, 0xE010141E);
		graphics.renderOutline(left, top, modalWidth, modalHeight, 0xFF3B5270);

		// Companion Name Title
		graphics.drawString(this.font, "§6§l" + this.companionName + " §7- AI Companion", left + 10, top + 8, 0xFFFFFF);

		// Mode Badge, Health, and Distance indicators
		String modeBadge = this.isThinking ? "§b§l[Thinking...]" : (this.isSitting ? "§e[Sitting]" : "§a[Following]");
		String healthText = String.format("§cHP: §f%.0f/%.0f", this.health, this.maxHealth);
		String distText = this.distanceMeters >= 0 ? String.format(" §7(%.1fm away)", this.distanceMeters) : "";
		graphics.drawString(this.font, modeBadge + "  " + healthText + distText, left + 10, top + 21, 0xFFFFFF);

		super.render(graphics, mouseX, mouseY, partialTick);
	}

	/**
	 * Inner scrollable list widget displaying formatted conversation turns.
	 */
	public static class ChatListWidget extends ObjectSelectionList<ChatListWidget.ChatRowEntry> {
		private ChatRowEntry thinkingEntry = null;

		public ChatListWidget(Minecraft minecraft, int width, int height, int y, int itemHeight) {
			super(minecraft, width, height, y, itemHeight);
		}

		public void clearAll() {
			this.clearEntries();
			this.thinkingEntry = null;
		}

		@Override
		public int getRowWidth() {
			return this.width - 20;
		}

		@Override
		protected int getScrollbarPosition() {
			return this.getX() + this.width - 6;
		}

		@Override
		protected void renderListBackground(GuiGraphics graphics) {
			// Sleek dark translucent container for messages
			graphics.fill(this.getX(), this.getY(), this.getX() + this.width, this.getY() + this.height, 0x90080B12);
			graphics.renderOutline(this.getX(), this.getY(), this.width, this.height, 0x403A4E68);
		}

		public void addDialogueTurn(String speaker, String message, int speakerColor, int textColor) {
			if (this.thinkingEntry != null) {
				this.removeEntry(this.thinkingEntry);
				this.thinkingEntry = null;
			}

			this.addEntry(new ChatRowEntry(Component.literal(speaker), speakerColor));

			int contentWidth = Math.max(60, this.getRowWidth() - 16);
			List<FormattedCharSequence> lines = Minecraft.getInstance().font.split(Component.literal(message), contentWidth);
			for (FormattedCharSequence line : lines) {
				this.addEntry(new ChatRowEntry(line, textColor));
			}

			// Empty spacer entry between turns
			this.addEntry(new ChatRowEntry(Component.empty(), 0));
			this.setScrollAmount(this.getMaxScroll());
		}

		public void addActionFeedback(String feedback) {
			this.addEntry(new ChatRowEntry(Component.literal("§7* Action: " + feedback + " *"), 0xAAAAAA));
			this.setScrollAmount(this.getMaxScroll());
		}

		public void setThinking(boolean thinking) {
			if (this.thinkingEntry != null) {
				this.removeEntry(this.thinkingEntry);
				this.thinkingEntry = null;
			}
			if (thinking) {
				this.thinkingEntry = new ChatRowEntry(Component.literal("§b* " + "Vesper is thinking..." + " *"), 0x55FFFF);
				this.addEntry(this.thinkingEntry);
				this.setScrollAmount(this.getMaxScroll());
			}
		}

		public static class ChatRowEntry extends ObjectSelectionList.Entry<ChatRowEntry> {
			private final Component componentText;
			private final FormattedCharSequence charSeqText;
			private final int color;

			public ChatRowEntry(Component text, int color) {
				this.componentText = text;
				this.charSeqText = null;
				this.color = color;
			}

			public ChatRowEntry(FormattedCharSequence charSeq, int color) {
				this.componentText = null;
				this.charSeqText = charSeq;
				this.color = color;
			}

			@Override
			public Component getNarration() {
				return this.componentText != null ? this.componentText : Component.literal("...");
			}

			@Override
			public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean isHovered, float partialTick) {
				Font font = Minecraft.getInstance().font;
				if (this.componentText != null) {
					graphics.drawString(font, this.componentText, left + 4, top + (height - 8) / 2, this.color);
				} else if (this.charSeqText != null) {
					graphics.drawString(font, this.charSeqText, left + 8, top + (height - 8) / 2, this.color);
				}
			}
		}
	}
}

