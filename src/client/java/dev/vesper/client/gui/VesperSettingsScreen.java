package dev.vesper.client.gui;

import dev.vesper.ai.ollama.OllamaClient;
import dev.vesper.ai.ollama.OllamaModelList;
import dev.vesper.client.voice.VesperVoiceClient;
import dev.vesper.client.voice.VesperVoicePlayer;
import dev.vesper.config.VesperConfig;
import dev.vesper.config.VesperConfigData;
import dev.vesper.network.UpdateConfigPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Unified tabbed in-game settings screen for Vesper.
 * Enables live customization of locomotion physics, ambient chat triggers,
 * AI parameters, and sensory perception with mouse hover tooltips.
 */
public class VesperSettingsScreen extends Screen {

	public enum Tab {
		CHAT("Chat"),
		AI("AI Engine"),
		VOICE("Voice"),
		LOCOMOTION("Locomotion"),
		PERCEPTION("Perception"),
		APPEARANCE("Appearance");

		final String title;
		Tab(String title) {
			this.title = title;
		}
	}

	private static final String[] AVAILABLE_VOICES = {
		"am_michael", "af_heart", "am_adam", "af_bella", "bm_george", "bf_alice", "af_sarah", "ryan"
	};

	private final Screen parent;
	private final VesperConfigData config;
	private Tab currentTab = Tab.CHAT;

	// Tab-specific interactive widgets
	private final List<net.minecraft.client.gui.components.AbstractWidget> activeTabWidgets = new ArrayList<>();

	// Chat Tab Widgets
	private Button chatListeningBtn;
	private Button commandFallbackBtn;
	private EditBox hearingRangeBox;
	private EditBox historyTurnsBox;

	// AI Tab Widgets
	private EditBox ollamaUrlBox;
	private EditBox modelBox;
	private Button detectModelsBtn;
	private EditBox tempBox;
	private EditBox maxTokensBox;
	private EditBox timeoutBox;
	private List<String> detectedModels = new ArrayList<>();
	private int detectedModelIndex = 0;

	// Voice Tab Widgets
	private Button enableVoiceBtn;
	private EditBox voiceServiceUrlBox;
	private Button ttsVoiceBtn;
	private Button ttsSpeedBtn;
	private Button positionalAudioBtn;
	private Button testVoiceBtn;

	// Locomotion Tab Widgets
	private EditBox walkSpeedBox;
	private EditBox sprintMultBox;
	private EditBox stepHeightBox;
	private EditBox followStartBox;
	private EditBox followStopBox;
	private EditBox teleportDistBox;
	private EditBox maxHealthBox;
	private EditBox fallBufferBox;

	// Perception Tab Widgets
	private EditBox entityScanBox;
	private EditBox maxEntitiesBox;
	private EditBox poiScanBox;
	private EditBox maxPoisBox;

	// Appearance Tab Widgets
	private Button modelSelectBtn;

	public VesperSettingsScreen(Screen parent, VesperConfigData initialData) {
		super(Component.literal("Vesper Settings & Customization"));
		this.parent = parent;
		this.config = initialData != null ? initialData : VesperConfig.get();
	}

	@Override
	protected void init() {
		// 1. Top Navigation Bar (Tabs)
		int tabWidth = 66;
		int tabSpacing = 4;
		Tab[] tabs = Tab.values();
		int totalTabsWidth = tabs.length * tabWidth + (tabs.length - 1) * tabSpacing;
		int startX = (this.width - totalTabsWidth) / 2;
		int tabY = 24;

		for (int i = 0; i < tabs.length; i++) {
			Tab tab = tabs[i];
			boolean isCurrent = (tab == this.currentTab);
			int btnX = startX + i * (tabWidth + tabSpacing);

			Button tabBtn = Button.builder(
				Component.literal(isCurrent ? "§a[" + tab.title + "]" : "§7" + tab.title),
				b -> {
					this.saveCurrentTabValues();
					this.currentTab = tab;
					this.rebuildWidgets();
				}
			)
			.bounds(btnX, tabY, tabWidth, 20)
			.tooltip(Tooltip.create(Component.literal("Switch to " + tab.title + " settings.")))
			.build();

			this.addRenderableWidget(tabBtn);
		}

		// 2. Bottom Action Bar (Fixed across all tabs)
		int bottomY = this.height - 28;
		int actionBtnWidth = 95;
		int actionSpacing = 10;
		int actionStartX = (this.width - (actionBtnWidth * 3 + actionSpacing * 2)) / 2;

		Button saveBtn = Button.builder(Component.literal("§aSave & Apply"), b -> this.saveAndApply())
			.bounds(actionStartX, bottomY, actionBtnWidth, 20)
			.tooltip(Tooltip.create(Component.literal("Save all configuration changes and immediately synchronize living companions in the world.")))
			.build();
		this.addRenderableWidget(saveBtn);

		Button resetBtn = Button.builder(Component.literal("Reset Defaults"), b -> this.resetToDefaults())
			.bounds(actionStartX + actionBtnWidth + actionSpacing, bottomY, actionBtnWidth, 20)
			.tooltip(Tooltip.create(Component.literal("Revert all settings to their recommended default values.")))
			.build();
		this.addRenderableWidget(resetBtn);

		Button cancelBtn = Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
			.bounds(actionStartX + (actionBtnWidth + actionSpacing) * 2, bottomY, actionBtnWidth, 20)
			.tooltip(Tooltip.create(Component.literal("Close without saving changes.")))
			.build();
		this.addRenderableWidget(cancelBtn);

		// 3. Build Active Tab Widgets
		this.buildTabWidgets();
	}

	private void buildTabWidgets() {
		this.activeTabWidgets.clear();
		int centerX = this.width / 2;

		switch (this.currentTab) {
			case CHAT -> {
				int y = 56;
				int labelW = 180;
				int widgetW = 120;
				int widgetX = centerX + 10;

				// Row 1: Global Chat Listening Toggle
				this.chatListeningBtn = Button.builder(
					Component.literal(this.config.enableChatListening ? "§aEnabled" : "§cDisabled"),
					b -> {
						this.config.enableChatListening = !this.config.enableChatListening;
						b.setMessage(Component.literal(this.config.enableChatListening ? "§aEnabled" : "§cDisabled"));
					}
				)
				.bounds(widgetX, y, widgetW, 20)
				.tooltip(Tooltip.create(Component.literal("When enabled, typing in normal in-game chat triggers Vesper to respond. No /vesper command required.")))
				.build();
				this.addTabWidget(this.chatListeningBtn);

				// Row 2: Command Only Fallback
				y += 28;
				this.commandFallbackBtn = Button.builder(
					Component.literal(this.config.chatCommandFallbackOnly ? "§cYes (Command Only)" : "§aNo (Chat Active)"),
					b -> {
						this.config.chatCommandFallbackOnly = !this.config.chatCommandFallbackOnly;
						b.setMessage(Component.literal(this.config.chatCommandFallbackOnly ? "§cYes (Command Only)" : "§aNo (Chat Active)"));
					}
				)
				.bounds(widgetX, y, widgetW, 20)
				.tooltip(Tooltip.create(Component.literal("When enabled, normal in-game chat is completely ignored and only '/vesper test <prompt>' triggers her.")))
				.build();
				this.addTabWidget(this.commandFallbackBtn);

				// Row 3: Hearing Range
				y += 28;
				this.hearingRangeBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Hearing Range"));
				this.hearingRangeBox.setValue(String.valueOf(this.config.hearingRange));
				this.hearingRangeBox.setTooltip(Tooltip.create(Component.literal("Maximum distance in blocks from which Vesper can hear player chat. Set to 0 for unlimited worldwide hearing.")));
				this.addTabWidget(this.hearingRangeBox);

				// Row 4: Dialogue History Turns
				y += 28;
				this.historyTurnsBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("History Turns"));
				this.historyTurnsBox.setValue(String.valueOf(this.config.maxChatHistoryTurns));
				this.historyTurnsBox.setTooltip(Tooltip.create(Component.literal("Number of recent conversation turns kept in memory for dialogue continuity (e.g. tracking pronouns and previous context).")));
				this.addTabWidget(this.historyTurnsBox);
			}

			case AI -> {
				int y = 56;
				int widgetW = 150;
				int widgetX = centerX + 10;

				// Row 1: Ollama URL
				this.ollamaUrlBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Ollama URL"));
				this.ollamaUrlBox.setValue(this.config.ollamaUrl);
				this.ollamaUrlBox.setTooltip(Tooltip.create(Component.literal("Local or remote Ollama server API URL (typically http://localhost:11434).")));
				this.addTabWidget(this.ollamaUrlBox);

				// Row 2: Model Name & Detect Button
				y += 28;
				this.modelBox = new EditBox(this.font, widgetX, y, widgetW - 55, 20, Component.literal("Model Name"));
				this.modelBox.setValue(this.config.model);
				this.modelBox.setTooltip(Tooltip.create(Component.literal("Ollama model identifier (e.g. llama3.1:8b).")));
				this.addTabWidget(this.modelBox);

				this.detectModelsBtn = Button.builder(Component.literal("Detect"), b -> this.fetchAndCycleModels())
					.bounds(widgetX + widgetW - 50, y, 50, 20)
					.tooltip(Tooltip.create(Component.literal("Queries local Ollama to detect installed models and cycle through them.")))
					.build();
				this.addTabWidget(this.detectModelsBtn);

				// Row 3: Temperature
				y += 28;
				this.tempBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Temperature"));
				this.tempBox.setValue(String.valueOf(this.config.temperature));
				this.tempBox.setTooltip(Tooltip.create(Component.literal("Inference temperature (0.0 = deterministic/focused, 0.7 = natural balanced, 1.2+ = highly creative).")));
				this.addTabWidget(this.tempBox);

				// Row 4: Max Output Tokens
				y += 28;
				this.maxTokensBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Max Tokens"));
				this.maxTokensBox.setValue(String.valueOf(this.config.maxTokens));
				this.maxTokensBox.setTooltip(Tooltip.create(Component.literal("Maximum token generation budget per turn. Keeps companion responses concise and prevents latency.")));
				this.addTabWidget(this.maxTokensBox);

				// Row 5: Timeout
				y += 28;
				this.timeoutBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Timeout"));
				this.timeoutBox.setValue(String.valueOf(this.config.requestTimeoutSeconds));
				this.timeoutBox.setTooltip(Tooltip.create(Component.literal("Maximum waiting time in seconds before an unanswered Ollama request aborts gracefully.")));
				this.addTabWidget(this.timeoutBox);
			}

			case VOICE -> {
				int widgetX = centerX - 40;
				int widgetW = 220;
				int y = 56;

				// Row 1: Enable Voice Master Toggle
				this.enableVoiceBtn = Button.builder(
					Component.literal(this.config.enableVoice ? "§aEnabled" : "§cDisabled"),
					b -> {
						this.config.enableVoice = !this.config.enableVoice;
						b.setMessage(Component.literal(this.config.enableVoice ? "§aEnabled" : "§cDisabled"));
					}
				)
				.bounds(widgetX, y, widgetW, 20)
				.tooltip(Tooltip.create(Component.literal("Master toggle for Push-to-Talk speech recognition and companion TTS voice playback.")))
				.build();
				this.addTabWidget(this.enableVoiceBtn);

				// Row 2: Voice Service URL
				y += 28;
				this.voiceServiceUrlBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Voice Service URL"));
				this.voiceServiceUrlBox.setMaxLength(256);
				this.voiceServiceUrlBox.setValue(this.config.voiceServiceUrl);
				this.voiceServiceUrlBox.setTooltip(Tooltip.create(Component.literal("Local FastAPI Voice Microservice endpoint (default: http://localhost:5050).")));
				this.addTabWidget(this.voiceServiceUrlBox);

				// Row 3: TTS Voice Selector
				y += 28;
				this.ttsVoiceBtn = Button.builder(
					Component.literal(getVoiceDisplayName(this.config.ttsVoice)),
					b -> {
						this.config.ttsVoice = getNextVoice(this.config.ttsVoice);
						b.setMessage(Component.literal(getVoiceDisplayName(this.config.ttsVoice)));
					}
				)
				.bounds(widgetX, y, widgetW, 20)
				.tooltip(Tooltip.create(Component.literal("Click to cycle companion neural speech voices (Kokoro-82M).")))
				.build();
				this.addTabWidget(this.ttsVoiceBtn);

				// Row 4: Speech Speed
				y += 28;
				this.ttsSpeedBtn = Button.builder(
					Component.literal(String.format("%.2fx Speed", this.config.ttsSpeed)),
					b -> {
						double speed = this.config.ttsSpeed;
						if (speed < 0.95) speed = 1.0;
						else if (speed < 1.1) speed = 1.2;
						else if (speed < 1.25) speed = 1.35;
						else speed = 0.85;
						this.config.ttsSpeed = speed;
						b.setMessage(Component.literal(String.format("%.2fx Speed", speed)));
					}
				)
				.bounds(widgetX, y, widgetW, 20)
				.tooltip(Tooltip.create(Component.literal("Adjust companion speech delivery rate.")))
				.build();
				this.addTabWidget(this.ttsSpeedBtn);

				// Row 5: 3D Positional Audio Toggle and Test Voice Button
				y += 28;
				this.positionalAudioBtn = Button.builder(
					Component.literal(this.config.enablePositionalAudio ? "§a3D Spatial Pan" : "§7Standard Stereo"),
					b -> {
						this.config.enablePositionalAudio = !this.config.enablePositionalAudio;
						b.setMessage(Component.literal(this.config.enablePositionalAudio ? "§a3D Spatial Pan" : "§7Standard Stereo"));
					}
				)
				.bounds(widgetX, y, widgetW - 90, 20)
				.tooltip(Tooltip.create(Component.literal("Enables real-time 3D stereo panning and quadratic distance attenuation based on companion location.")))
				.build();
				this.addTabWidget(this.positionalAudioBtn);

				this.testVoiceBtn = Button.builder(
					Component.literal("Test Voice"),
					b -> {
						b.setMessage(Component.literal("..."));
						VesperVoiceClient.getInstance().synthesizeSpeech(
							this.config.voiceServiceUrl,
							"Vesper voice system operational and ready.",
							this.config.ttsVoice,
							this.config.ttsSpeed
						).thenAccept(wav -> {
							VesperVoicePlayer.getInstance().play(wav, null, false);
							if (this.minecraft != null) {
								this.minecraft.execute(() -> b.setMessage(Component.literal("Test Voice")));
							}
						}).exceptionally(ex -> {
							if (this.minecraft != null) {
								this.minecraft.execute(() -> b.setMessage(Component.literal("Err")));
							}
							return null;
						});
					}
				)
				.bounds(widgetX + widgetW - 85, y, 85, 20)
				.tooltip(Tooltip.create(Component.literal("Test speech synthesis with current voice settings.")))
				.build();
				this.addTabWidget(this.testVoiceBtn);
			}

			case LOCOMOTION -> {
				// Two-column layout for companion physics
				int col1LabelX = centerX - 195;
				int col1BoxX = centerX - 55;
				int col2LabelX = centerX + 15;
				int col2BoxX = centerX + 145;
				int boxW = 45;

				int y = 56;
				// Row 1: Walk Speed & Follow Start
				this.walkSpeedBox = new EditBox(this.font, col1BoxX, y, boxW, 20, Component.literal("Walk Speed"));
				this.walkSpeedBox.setValue(String.valueOf(this.config.baseMovementSpeed));
				this.walkSpeedBox.setTooltip(Tooltip.create(Component.literal("Base walk speed attribute. 0.23 matches human player walking speed (~4.3 blocks/s).")));
				this.addTabWidget(this.walkSpeedBox);

				this.followStartBox = new EditBox(this.font, col2BoxX, y, boxW, 20, Component.literal("Follow Start"));
				this.followStartBox.setValue(String.valueOf(this.config.followStartDistance));
				this.followStartBox.setTooltip(Tooltip.create(Component.literal("Distance in blocks from player before Vesper starts pathfinding to follow.")));
				this.addTabWidget(this.followStartBox);

				// Row 2: Sprint Multiplier & Follow Stop
				y += 28;
				this.sprintMultBox = new EditBox(this.font, col1BoxX, y, boxW, 20, Component.literal("Sprint Mult"));
				this.sprintMultBox.setValue(String.valueOf(this.config.sprintMultiplier));
				this.sprintMultBox.setTooltip(Tooltip.create(Component.literal("Sprint boost multiplier. 1.3x matches vanilla player sprint +30% (~5.6 blocks/s).")));
				this.addTabWidget(this.sprintMultBox);

				this.followStopBox = new EditBox(this.font, col2BoxX, y, boxW, 20, Component.literal("Follow Stop"));
				this.followStopBox.setValue(String.valueOf(this.config.followStopDistance));
				this.followStopBox.setTooltip(Tooltip.create(Component.literal("Distance in blocks from player where Vesper stops walking and idles.")));
				this.addTabWidget(this.followStopBox);

				// Row 3: Step Height & Teleport Dist
				y += 28;
				this.stepHeightBox = new EditBox(this.font, col1BoxX, y, boxW, 20, Component.literal("Step Height"));
				this.stepHeightBox.setValue(String.valueOf(this.config.stepHeight));
				this.stepHeightBox.setTooltip(Tooltip.create(Component.literal("Block height Vesper can walk up without jumping (1.0 = 1 full block, prevents getting stuck).")));
				this.addTabWidget(this.stepHeightBox);

				this.teleportDistBox = new EditBox(this.font, col2BoxX, y, boxW, 20, Component.literal("Teleport Dist"));
				this.teleportDistBox.setValue(String.valueOf(this.config.teleportDistance));
				this.teleportDistBox.setTooltip(Tooltip.create(Component.literal("Distance threshold where Vesper teleports to owner if pathfinding fails or player is far.")));
				this.addTabWidget(this.teleportDistBox);

				// Row 4: Max Health & Fall Buffer
				y += 28;
				this.maxHealthBox = new EditBox(this.font, col1BoxX, y, boxW, 20, Component.literal("Max Health"));
				this.maxHealthBox.setValue(String.valueOf(this.config.maxHealth));
				this.maxHealthBox.setTooltip(Tooltip.create(Component.literal("Companion maximum health attribute (20.0 = 10 hearts, matching the player).")));
				this.addTabWidget(this.maxHealthBox);

				this.fallBufferBox = new EditBox(this.font, col2BoxX, y, boxW, 20, Component.literal("Fall Buffer"));
				this.fallBufferBox.setValue(String.valueOf(this.config.fallDamageBuffer));
				this.fallBufferBox.setTooltip(Tooltip.create(Component.literal("Fall distance in blocks subtracted before taking fall damage (lets Vesper drop 4 blocks safely).")));
				this.addTabWidget(this.fallBufferBox);
			}

			case PERCEPTION -> {
				int y = 56;
				int widgetW = 60;
				int widgetX = centerX + 40;

				// Row 1: Entity Scan Radius
				this.entityScanBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Entity Scan Radius"));
				this.entityScanBox.setValue(String.valueOf(this.config.entityScanRadius));
				this.entityScanBox.setTooltip(Tooltip.create(Component.literal("Distance in blocks around companion scanned for living mobs and entities.")));
				this.addTabWidget(this.entityScanBox);

				// Row 2: Max Entities Reported
				y += 28;
				this.maxEntitiesBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Max Entities Reported"));
				this.maxEntitiesBox.setValue(String.valueOf(this.config.maxEntitiesReported));
				this.maxEntitiesBox.setTooltip(Tooltip.create(Component.literal("Maximum number of closest entities included in the sensory prompt snapshot.")));
				this.addTabWidget(this.maxEntitiesBox);

				// Row 3: POI Scan Radius
				y += 28;
				this.poiScanBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("POI Scan Radius"));
				this.poiScanBox.setValue(String.valueOf(this.config.poiScanRadius));
				this.poiScanBox.setTooltip(Tooltip.create(Component.literal("Horizontal block radius searched for workstations, chests, furnaces, and beds.")));
				this.addTabWidget(this.poiScanBox);

				// Row 4: Max POIs Reported
				y += 28;
				this.maxPoisBox = new EditBox(this.font, widgetX, y, widgetW, 20, Component.literal("Max POIs Reported"));
				this.maxPoisBox.setValue(String.valueOf(this.config.maxPoisReported));
				this.maxPoisBox.setTooltip(Tooltip.create(Component.literal("Maximum number of nearest points of interest included in the sensory prompt snapshot.")));
				this.addTabWidget(this.maxPoisBox);
			}

			case APPEARANCE -> {
				int y = 56;
				int widgetW = 230;
				int widgetX = centerX - 115;

				this.modelSelectBtn = Button.builder(
					Component.literal(getModelDisplayName(this.config.companionModel)),
					b -> {
						String next;
						String cur = this.config.companionModel;
						if ("astromech".equalsIgnoreCase(cur)) {
							next = "transformer";
						} else if ("transformer".equalsIgnoreCase(cur)) {
							next = "sprite";
						} else {
							next = "astromech";
						}
						this.config.companionModel = next;
						b.setMessage(Component.literal(getModelDisplayName(next)));
					}
				)
				.bounds(widgetX, y, widgetW, 20)
				.tooltip(Tooltip.create(Component.literal("Click to cycle companion chassis: Astromech Droid, Rollermech Transformer, or Celestial Sprite.")))
				.build();
				this.addTabWidget(this.modelSelectBtn);
			}
		}
	}

	private void addTabWidget(net.minecraft.client.gui.components.AbstractWidget widget) {
		this.activeTabWidgets.add(widget);
		this.addRenderableWidget(widget);
	}

	private void fetchAndCycleModels() {
		this.detectModelsBtn.setMessage(Component.literal("..."));
		OllamaClient client = new OllamaClient();
		client.listModels().thenAccept(modelList -> {
			this.minecraft.execute(() -> {
				this.detectedModels.clear();
				for (OllamaModelList.OllamaModelItem item : modelList.models()) {
					this.detectedModels.add(item.name());
				}
				if (!this.detectedModels.isEmpty()) {
					this.detectedModelIndex = (this.detectedModelIndex + 1) % this.detectedModels.size();
					String picked = this.detectedModels.get(this.detectedModelIndex);
					this.modelBox.setValue(picked);
					this.detectModelsBtn.setMessage(Component.literal("(" + this.detectedModels.size() + ")"));
				} else {
					this.detectModelsBtn.setMessage(Component.literal("None"));
				}
			});
		}).exceptionally(ex -> {
			this.minecraft.execute(() -> this.detectModelsBtn.setMessage(Component.literal("Err")));
			return null;
		});
	}

	private void saveCurrentTabValues() {
		try {
			switch (this.currentTab) {
				case CHAT -> {
					if (this.hearingRangeBox != null) this.config.hearingRange = Double.parseDouble(this.hearingRangeBox.getValue().trim());
					if (this.historyTurnsBox != null) this.config.maxChatHistoryTurns = Integer.parseInt(this.historyTurnsBox.getValue().trim());
				}
				case AI -> {
					if (this.ollamaUrlBox != null) this.config.ollamaUrl = this.ollamaUrlBox.getValue().trim();
					if (this.modelBox != null) this.config.model = this.modelBox.getValue().trim();
					if (this.tempBox != null) this.config.temperature = Double.parseDouble(this.tempBox.getValue().trim());
					if (this.maxTokensBox != null) this.config.maxTokens = Integer.parseInt(this.maxTokensBox.getValue().trim());
					if (this.timeoutBox != null) this.config.requestTimeoutSeconds = Integer.parseInt(this.timeoutBox.getValue().trim());
				}
				case VOICE -> {
					if (this.voiceServiceUrlBox != null) this.config.voiceServiceUrl = this.voiceServiceUrlBox.getValue().trim();
				}
				case LOCOMOTION -> {
					if (this.walkSpeedBox != null) this.config.baseMovementSpeed = Double.parseDouble(this.walkSpeedBox.getValue().trim());
					if (this.sprintMultBox != null) this.config.sprintMultiplier = Double.parseDouble(this.sprintMultBox.getValue().trim());
					if (this.stepHeightBox != null) this.config.stepHeight = Double.parseDouble(this.stepHeightBox.getValue().trim());
					if (this.followStartBox != null) this.config.followStartDistance = Float.parseFloat(this.followStartBox.getValue().trim());
					if (this.followStopBox != null) this.config.followStopDistance = Float.parseFloat(this.followStopBox.getValue().trim());
					if (this.teleportDistBox != null) this.config.teleportDistance = Float.parseFloat(this.teleportDistBox.getValue().trim());
					if (this.maxHealthBox != null) this.config.maxHealth = Double.parseDouble(this.maxHealthBox.getValue().trim());
					if (this.fallBufferBox != null) this.config.fallDamageBuffer = Float.parseFloat(this.fallBufferBox.getValue().trim());
				}
				case PERCEPTION -> {
					if (this.entityScanBox != null) this.config.entityScanRadius = Double.parseDouble(this.entityScanBox.getValue().trim());
					if (this.maxEntitiesBox != null) this.config.maxEntitiesReported = Integer.parseInt(this.maxEntitiesBox.getValue().trim());
					if (this.poiScanBox != null) this.config.poiScanRadius = Integer.parseInt(this.poiScanBox.getValue().trim());
					if (this.maxPoisBox != null) this.config.maxPoisReported = Integer.parseInt(this.maxPoisBox.getValue().trim());
				}
			}
		} catch (Exception ignored) {
			// Ignore format parsing issues during tab switching
		}
	}

	private void saveAndApply() {
		this.saveCurrentTabValues();

		// Send updated configuration payload to the server for live sync
		ClientPlayNetworking.send(new UpdateConfigPayload(VesperConfig.toJson(this.config)));

		this.onClose();
	}

	private void resetToDefaults() {
		VesperConfigData def = new VesperConfigData();
		this.config.enableChatListening = def.enableChatListening;
		this.config.chatCommandFallbackOnly = def.chatCommandFallbackOnly;
		this.config.hearingRange = def.hearingRange;
		this.config.maxChatHistoryTurns = def.maxChatHistoryTurns;
		this.config.ollamaUrl = def.ollamaUrl;
		this.config.model = def.model;
		this.config.temperature = def.temperature;
		this.config.maxTokens = def.maxTokens;
		this.config.requestTimeoutSeconds = def.requestTimeoutSeconds;
		this.config.baseMovementSpeed = def.baseMovementSpeed;
		this.config.sprintMultiplier = def.sprintMultiplier;
		this.config.stepHeight = def.stepHeight;
		this.config.followStartDistance = def.followStartDistance;
		this.config.followStopDistance = def.followStopDistance;
		this.config.teleportDistance = def.teleportDistance;
		this.config.maxHealth = def.maxHealth;
		this.config.fallDamageBuffer = def.fallDamageBuffer;
		this.config.entityScanRadius = def.entityScanRadius;
		this.config.maxEntitiesReported = def.maxEntitiesReported;
		this.config.poiScanRadius = def.poiScanRadius;
		this.config.maxPoisReported = def.maxPoisReported;
		this.config.companionModel = def.companionModel;
		this.config.enableVoice = def.enableVoice;
		this.config.voiceServiceUrl = def.voiceServiceUrl;
		this.config.ttsVoice = def.ttsVoice;
		this.config.ttsSpeed = def.ttsSpeed;
		this.config.enablePositionalAudio = def.enablePositionalAudio;

		this.rebuildWidgets();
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
		// Disabled to prevent Minecraft's full-screen menu blur shader
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);

		// Screen Title
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 8, 0xFFFFFF);

		// Render descriptive left labels based on current tab
		int centerX = this.width / 2;
		switch (this.currentTab) {
			case CHAT -> {
				int labelX = centerX - 180;
				int y = 62;
				graphics.drawString(this.font, "Ambient In-Game Chat", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Command-Only Fallback", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Hearing Range (blocks)", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Dialogue History Turns", labelX, y, 0xFFFFFF);
			}
			case AI -> {
				int labelX = centerX - 180;
				int y = 62;
				graphics.drawString(this.font, "Ollama Server URL", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Active AI Model", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Inference Temperature", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Max Output Tokens", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Request Timeout (s)", labelX, y, 0xFFFFFF);
			}
			case VOICE -> {
				int labelX = centerX - 180;
				int y = 62;
				graphics.drawString(this.font, "Voice Pipeline (STT/TTS)", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Voice Service URL", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Companion TTS Voice", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Speech Delivery Speed", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "3D Positional Audio", labelX, y, 0xFFFFFF);
			}
			case LOCOMOTION -> {
				int col1LabelX = centerX - 195;
				int col2LabelX = centerX + 15;
				int y = 62;
				graphics.drawString(this.font, "Base Walk Speed", col1LabelX, y, 0xFFFFFF);
				graphics.drawString(this.font, "Follow Start (blocks)", col2LabelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Sprint Multiplier", col1LabelX, y, 0xFFFFFF);
				graphics.drawString(this.font, "Follow Stop (blocks)", col2LabelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Step Height (blocks)", col1LabelX, y, 0xFFFFFF);
				graphics.drawString(this.font, "Teleport Dist (blocks)", col2LabelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Max Health", col1LabelX, y, 0xFFFFFF);
				graphics.drawString(this.font, "Fall Buffer (blocks)", col2LabelX, y, 0xFFFFFF);
			}
			case PERCEPTION -> {
				int labelX = centerX - 180;
				int y = 62;
				graphics.drawString(this.font, "Entity Scan Radius (blocks)", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Max Entities in Snapshot", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "POI Scan Radius (blocks)", labelX, y, 0xFFFFFF);
				y += 28;
				graphics.drawString(this.font, "Max POIs in Snapshot", labelX, y, 0xFFFFFF);
			}
			case APPEARANCE -> {
				int y = 92;
				String model = this.config.companionModel;
				if ("transformer".equalsIgnoreCase(model)) {
					graphics.drawCenteredString(this.font, "§b[Rollermech Transformer Droid]", centerX, y, 0xFFFFFF);
					y += 18;
					graphics.drawCenteredString(this.font, "§7Deploys as a rolling armored cyber-ball when running.", centerX, y, 0xCCCCCC);
					y += 14;
					graphics.drawCenteredString(this.font, "§7Unfolds into an upright combat walker after resting for 2s.", centerX, y, 0xCCCCCC);
					y += 14;
					graphics.drawCenteredString(this.font, "§7Equipped with dual forearm cannons and carbon armor shells.", centerX, y, 0xCCCCCC);
				} else if ("sprite".equalsIgnoreCase(model)) {
					graphics.drawCenteredString(this.font, "§d[Celestial Sprite Familiar]", centerX, y, 0xFFFFFF);
					y += 18;
					graphics.drawCenteredString(this.font, "§7Ethereal starlight familiar hovering in crystalline levitation.", centerX, y, 0xCCCCCC);
					y += 14;
					graphics.drawCenteredString(this.font, "§7Flutters solar wings, orbits satellite crystals, and trails star ribbons.", centerX, y, 0xCCCCCC);
					y += 14;
					graphics.drawCenteredString(this.font, "§7Darts like a comet in flight and curls into a starlight cocoon in standby.", centerX, y, 0xCCCCCC);
				} else {
					graphics.drawCenteredString(this.font, "§e[Astromech Droid]", centerX, y, 0xFFFFFF);
					y += 18;
					graphics.drawCenteredString(this.font, "§7Classic astromech companion inspired by R2-D2.", centerX, y, 0xCCCCCC);
					y += 14;
					graphics.drawCenteredString(this.font, "§7Features rotating dome head, optical eye lens, and tripod drive.", centerX, y, 0xCCCCCC);
					y += 14;
					graphics.drawCenteredString(this.font, "§7Authentic chimes, beeps, chirps, and low-power standby mode.", centerX, y, 0xCCCCCC);
				}
			}
		}
	}

	private static String getModelDisplayName(String model) {
		if ("transformer".equalsIgnoreCase(model)) {
			return "Model: Rollermech Transformer";
		} else if ("sprite".equalsIgnoreCase(model)) {
			return "Model: Celestial Sprite";
		}
		return "Model: Astromech Droid";
	}

	private static String getNextVoice(String current) {
		for (int i = 0; i < AVAILABLE_VOICES.length; i++) {
			if (AVAILABLE_VOICES[i].equalsIgnoreCase(current)) {
				return AVAILABLE_VOICES[(i + 1) % AVAILABLE_VOICES.length];
			}
		}
		return AVAILABLE_VOICES[0];
	}

	private static String getVoiceDisplayName(String voice) {
		if (voice == null) return "Voice: Michael (Kokoro M)";
		return switch (voice.toLowerCase()) {
			case "am_michael" -> "Voice: Michael (Kokoro M)";
			case "af_heart" -> "Voice: Heart (Kokoro F)";
			case "am_adam" -> "Voice: Adam (Kokoro Deep M)";
			case "af_bella" -> "Voice: Bella (Kokoro Clear F)";
			case "bm_george" -> "Voice: George (Kokoro British M)";
			case "bf_alice" -> "Voice: Alice (Kokoro British F)";
			case "af_sarah" -> "Voice: Sarah (Kokoro Soft F)";
			case "ryan", "default", "verity", "piper" -> "Voice: Ryan (Piper Verity M)";
			default -> "Voice: " + voice;
		};
	}
}

