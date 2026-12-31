package com.trialchamberreset.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.trialchamberreset.ResetMode;
import com.trialchamberreset.ScanSummary;
import com.trialchamberreset.client.ClientConfig;
import com.trialchamberreset.network.TrialResetPayloads;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Veinminer-inspired translucent tabbed UI for instantly resetting Trial Chamber cooldowns.
 */
public final class TrialResetScreen extends Screen {
	private enum Tab {
		MODES("Reset Modes"),
		SETTINGS("Settings");

		final String label;

		Tab(String label) {
			this.label = label;
		}
	}

	private record ClickZone(int x, int y, int w, int h, Runnable action, boolean clippedToPanel) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	// Veinminer-inspired palette
	private static final int COL_BACKDROP = 0x68090B0E;
	private static final int COL_PANEL_BG = 0xB80E1014;
	private static final int COL_PANEL_BORDER = 0xFF3E424B;
	private static final int COL_CARD_BG = 0xB422252C;
	private static final int COL_CARD_HOVER = 0xC82B303A;
	private static final int COL_CARD_SELECTED = 0xCC2E3440;
	private static final int COL_CARD_BORDER = 0xFF14161B;
	private static final int COL_ICON_BG = 0xCC111318;
	private static final int COL_ICON_BORDER = 0xFF4A4E59;
	private static final int COL_BTN_BG = 0xFF3A3E46;
	private static final int COL_BTN_HOVER = 0xFF4E535E;
	private static final int COL_BTN_DARK = 0xFF23262D;
	private static final int COL_BTN_BORDER_LIGHT = 0xFF666C78;
	private static final int COL_BTN_BORDER_DARK = 0xFF17191E;
	private static final int COL_TAB_ACTIVE = 0xCC1E222A;
	private static final int COL_TAB_INACTIVE = 0x99111318;
	private static final int COL_TEXT_PRIMARY = 0xFFF2F4F8;
	private static final int COL_TEXT_MUTED = 0xFFA4AAB6;
	private static final int COL_GOLD = 0xFFF5B731;
	private static final int COL_GREEN = 0xFF55E06E;
	private static final int COL_RED = 0xFFF26464;
	private static final int COL_AMBER = 0xFFF0B84C;

	private final ClientConfig config;
	private Tab activeTab = Tab.MODES;
	private ResetMode selectedMode;
	private ScanSummary scanSummary = ScanSummary.EMPTY;
	private boolean hasScanData = false;
	private boolean scanPending = false;
	private boolean showHelpOverlay = false;
	private boolean serverModAvailable = true;

	private String statusMessage = "Select a scope or press 'Reset Now' on any row to clear the 30-minute cooldown.";
	private int statusColor = COL_TEXT_MUTED;

	private double scrollOffset = 0.0;
	private double maxScroll = 0.0;

	private final List<ClickZone> clickZones = new ArrayList<>();

	// Cached item icons for cards
	private static final ItemStack ICON_ENTIRE = new ItemStack(Items.TRIAL_SPAWNER);
	private static final ItemStack ICON_ROOM = new ItemStack(Items.CHISELED_COPPER.weathering().unaffected());
	private static final ItemStack ICON_NEAREST = new ItemStack(Items.OMINOUS_TRIAL_KEY);
	private static final ItemStack ICON_SPAWNER = new ItemStack(Items.BREEZE_ROD);
	private static final ItemStack ICON_RADIUS = new ItemStack(Items.COPPER_BULB.weathering().unaffected());
	private static final ItemStack ICON_VAULT = new ItemStack(Items.VAULT);
	private static final ItemStack ICON_OMINOUS = new ItemStack(Items.OMINOUS_BOTTLE);
	private static final ItemStack ICON_CLOCK = new ItemStack(Items.CLOCK);
	private static final ItemStack ICON_BELL = new ItemStack(Items.BELL);
	private static final ItemStack ICON_COMPASS = new ItemStack(Items.COMPASS);
	private static final ItemStack ICON_SWORD = new ItemStack(Items.IRON_SWORD);
	private static final ItemStack ICON_DOOR = new ItemStack(Items.COPPER_DOOR.weathering().unaffected());

	// Layout metrics computed each frame
	private int panelX;
	private int panelY;
	private int panelW;
	private int panelH;
	private int listTop;
	private int listBottom;

	public TrialResetScreen(ClientConfig config) {
		super(Component.literal("Trial Chamber Reset"));
		this.config = config;
		this.selectedMode = config.getSelectedMode();
	}

	@Override
	protected void init() {
		super.init();
		this.serverModAvailable = ClientPlayNetworking.canSend(TrialResetPayloads.ScanRequestPayload.TYPE);
		if (this.serverModAvailable) {
			requestScan();
		} else {
			this.statusMessage = "Server does not have Trial Chamber Reset installed.";
			this.statusColor = COL_RED;
		}
	}

	private void requestScan() {
		if (!ClientPlayNetworking.canSend(TrialResetPayloads.ScanRequestPayload.TYPE)) {
			return;
		}
		this.scanPending = true;
		ClientPlayNetworking.send(new TrialResetPayloads.ScanRequestPayload(this.config.toResetOptions()));
	}

	private void sendReset(ResetMode mode) {
		this.selectedMode = mode;
		this.config.setSelectedMode(mode);
		this.config.save();

		if (!ClientPlayNetworking.canSend(TrialResetPayloads.ResetRequestPayload.TYPE)) {
			this.statusMessage = "Cannot reset: Trial Chamber Reset mod is not active on this server.";
			this.statusColor = COL_RED;
			return;
		}

		this.statusMessage = "Resetting " + mode.displayName() + "...";
		this.statusColor = COL_AMBER;
		ClientPlayNetworking.send(new TrialResetPayloads.ResetRequestPayload(mode, this.config.toResetOptions()));
	}

	public void onScanResponse(ScanSummary summary) {
		this.scanSummary = summary;
		this.hasScanData = true;
		this.scanPending = false;
		if (!summary.canUse()) {
			this.statusMessage = "Operator permission is required on this server to reset Trial Chambers.";
			this.statusColor = COL_RED;
		}
	}

	public void onResetResult(TrialResetPayloads.ResetResultPayload payload) {
		this.scanSummary = payload.updatedSummary();
		this.hasScanData = true;
		this.scanPending = false;
		this.statusMessage = (payload.success() ? "✓ " : "✗ ") + payload.feedbackMessage();
		this.statusColor = payload.success() ? COL_GREEN : COL_RED;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		if (this.minecraft != null && this.minecraft.level != null) {
			this.extractBlurredBackground(graphics);
		}
		graphics.fill(0, 0, this.width, this.height, COL_BACKDROP);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		this.clickZones.clear();
		int mouseX = graphics.mouseX();
		int mouseY = graphics.mouseY();

		// Compute responsive layout
		int marginX = Math.max(18, Math.min(44, this.width / 16));
		this.panelX = marginX;
		this.panelW = Math.max(300, this.width - marginX * 2);
		this.panelY = 58;
		int footerH = 38;
		this.panelH = Math.max(130, this.height - this.panelY - footerH);
		int statusBarH = 22;
		this.listTop = this.panelY + 6;
		this.listBottom = this.panelY + this.panelH - statusBarH - 4;

		// 2. Top Centered Tab Bar ("Reset Modes" | "Settings")
		renderTopTabs(graphics, mouseX, mouseY);

		// 3. Top Header Strip (Location pill on left + "↻ Scan" button on right, matching "+ Pattern")
		renderHeaderStrip(graphics, mouseX, mouseY);

		// 4. Main Dark Translucent Container Panel
		graphics.fill(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, COL_PANEL_BG);
		drawBorder(graphics, this.panelX, this.panelY, this.panelW, this.panelH, COL_PANEL_BORDER);

		// 5. Scrollable Card List inside Scissor Clip
		graphics.enableScissor(this.panelX + 1, this.listTop, this.panelX + this.panelW - 1, this.listBottom);
		if (this.activeTab == Tab.MODES) {
			renderModesTab(graphics, mouseX, mouseY);
		} else {
			renderSettingsTab(graphics, mouseX, mouseY);
		}
		graphics.disableScissor();

		// Scrollbar thumb if needed
		renderScrollbar(graphics);

		// 6. Status strip along the bottom inside the main panel
		renderStatusBar(graphics, statusBarH);

		// 7. Bottom Centered Footer Bar ("Done" | "HELP" | "Reset")
		renderFooter(graphics, mouseX, mouseY);

		// 8. Optional Help Modal Overlay
		if (this.showHelpOverlay) {
			renderHelpOverlay(graphics, mouseX, mouseY);
		}
	}

	private void renderTopTabs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int tabW = Math.min(155, (this.panelW - 20) / 2);
		int tabH = 24;
		int totalW = tabW * 2;
		int startX = (this.width - totalW) / 2;
		int tabY = 6;

		Tab[] tabs = Tab.values();
		for (int i = 0; i < tabs.length; i++) {
			Tab tab = tabs[i];
			int tx = startX + i * tabW;
			boolean isActive = this.activeTab == tab;
			boolean hovered = !this.showHelpOverlay && isHovered(mouseX, mouseY, tx, tabY, tabW, tabH);

			int bg = isActive ? COL_TAB_ACTIVE : (hovered ? 0xB4191C22 : COL_TAB_INACTIVE);
			int border = isActive ? 0xFF6A707D : 0xFF343840;
			g.fill(tx, tabY, tx + tabW, tabY + tabH, bg);
			drawBorder(g, tx, tabY, tabW, tabH, border);

			if (isActive) {
				// Crisp white active underline bar just like Veinminer screenshot
				int underlineW = Math.min(44, tabW - 24);
				int ux = tx + (tabW - underlineW) / 2;
				g.fill(ux, tabY + tabH - 3, ux + underlineW, tabY + tabH - 1, 0xFFFFFFFF);
			}

			int textColor = isActive ? COL_TEXT_PRIMARY : (hovered ? 0xFFD2D7E0 : COL_TEXT_MUTED);
			g.centeredText(this.font, tab.label, tx + tabW / 2, tabY + 8, textColor);

			if (!this.showHelpOverlay) {
				final Tab targetTab = tab;
				this.clickZones.add(new ClickZone(tx, tabY, tabW, tabH, () -> {
					if (this.activeTab != targetTab) {
						this.activeTab = targetTab;
						this.scrollOffset = 0.0;
						playClickSound();
					}
				}, false));
			}
		}
	}

	private void renderHeaderStrip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int stripY = 35;

		// Left side: compact location & permission indicator
		String locText;
		int dotColor;
		if (!this.serverModAvailable) {
			locText = "Server Mod Missing";
			dotColor = COL_RED;
		} else if (!this.hasScanData) {
			locText = "Scanning Trial Chambers...";
			dotColor = COL_AMBER;
		} else if (!this.scanSummary.canUse()) {
			locText = "OP Permission Required";
			dotColor = COL_RED;
		} else if (this.scanSummary.inTrialChamber()) {
			locText = "Inside Trial Chamber";
			dotColor = COL_GREEN;
		} else if (this.scanSummary.nearestChamberDistance() >= 0) {
			locText = "Nearest Chamber: " + this.scanSummary.nearestChamberDistance() + "m away";
			dotColor = COL_AMBER;
		} else {
			locText = "Outside Trial Chamber";
			dotColor = COL_TEXT_MUTED;
		}

		int pillH = 18;
		int pillW = this.font.width(locText) + 22;
		g.fill(this.panelX, stripY, this.panelX + pillW, stripY + pillH, 0xA814171D);
		drawBorder(g, this.panelX, stripY, pillW, pillH, 0xFF3A3E48);
		g.fill(this.panelX + 6, stripY + 6, this.panelX + 12, stripY + 12, dotColor);
		g.text(this.font, locText, this.panelX + 17, stripY + 5, COL_TEXT_PRIMARY);

		// Right side: "↻ Scan" button (matching "+ Pattern" position & style in Veinminer screenshot)
		int scanW = 76;
		int scanH = 18;
		int scanX = this.panelX + this.panelW - scanW;
		String scanLabel = this.scanPending ? "Scanning..." : "↻ Scan";
		drawMcButton(g, scanX, stripY, scanW, scanH, scanLabel, COL_TEXT_PRIMARY, mouseX, mouseY, false, () -> {
			playClickSound();
			requestScan();
		});
	}

	private void renderModesTab(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		ResetMode[] modes = ResetMode.values();
		int cardH = 52;
		int cardGap = 4;
		int padX = 6;
		int cardW = this.panelW - padX * 2 - 6; // leave 6px for scrollbar
		int totalContentH = modes.length * (cardH + cardGap) - cardGap;
		int viewportH = this.listBottom - this.listTop;
		this.maxScroll = Math.max(0.0, totalContentH - viewportH);
		this.scrollOffset = Math.clamp(this.scrollOffset, 0.0, this.maxScroll);

		int startY = this.listTop - (int) Math.round(this.scrollOffset);

		for (int i = 0; i < modes.length; i++) {
			ResetMode mode = modes[i];
			int cx = this.panelX + padX;
			int cy = startY + i * (cardH + cardGap);
			if (cy + cardH < this.listTop || cy > this.listBottom) {
				continue;
			}
			renderModeCard(g, mode, cx, cy, cardW, cardH, mouseX, mouseY);
		}
	}

	private void renderModeCard(
			GuiGraphicsExtractor g,
			ResetMode mode,
			int x,
			int y,
			int w,
			int h,
			int mouseX,
			int mouseY
	) {
		boolean selected = this.selectedMode == mode;
		boolean inClip = mouseY >= this.listTop && mouseY <= this.listBottom;
		boolean cardHovered = !this.showHelpOverlay && inClip && isHovered(mouseX, mouseY, x, y, w, h);

		int bg = selected ? COL_CARD_SELECTED : (cardHovered ? COL_CARD_HOVER : COL_CARD_BG);
		g.fill(x, y, x + w, y + h, bg);

		// Outer border: glowing accent border when selected (like "Stairs Down 1x4" in screenshot!)
		int borderCol = selected ? mode.accentColor() : (cardHovered ? 0xFF565C69 : COL_CARD_BORDER);
		drawBorder(g, x, y, w, h, borderCol);

		// Left solid colored vertical accent stripe (4px)
		g.fill(x, y, x + 4, y + h, mode.accentColor());

		// Left square framed Minecraft item icon (32x32)
		int iconBoxX = x + 10;
		int iconBoxY = y + (h - 34) / 2;
		int iconBoxSize = 34;
		g.fill(iconBoxX, iconBoxY, iconBoxX + iconBoxSize, iconBoxY + iconBoxSize, COL_ICON_BG);
		drawBorder(g, iconBoxX, iconBoxY, iconBoxSize, iconBoxSize, COL_ICON_BORDER);
		g.item(getIconForMode(mode), iconBoxX + 9, iconBoxY + 9);

		// Right-side "Reset Now" action button inside each card
		int actionW = 78;
		int actionH = 22;
		int actionX = x + w - actionW - 10;
		int actionY = y + (h - actionH) / 2;
		boolean canClickReset = this.serverModAvailable && (!this.hasScanData || this.scanSummary.canUse());
		boolean actionHovered = !this.showHelpOverlay && inClip && isHovered(mouseX, mouseY, actionX, actionY, actionW, actionH);

		int actionBg = !canClickReset ? 0xFF26282E : (actionHovered ? 0xFF3E4552 : 0xFF2D313A);
		int actionBorder = !canClickReset ? 0xFF3A3D45 : (actionHovered ? mode.accentColor() : 0xFF5C6270);
		g.fill(actionX, actionY, actionX + actionW, actionY + actionH, actionBg);
		drawBorder(g, actionX, actionY, actionW, actionH, actionBorder);
		g.centeredText(
				this.font,
				"Reset Now",
				actionX + actionW / 2,
				actionY + 7,
				canClickReset ? (actionHovered ? 0xFFFFFFFF : COL_TEXT_PRIMARY) : 0xFF707580
		);

		if (!this.showHelpOverlay && canClickReset) {
			this.clickZones.add(new ClickZone(actionX, actionY, actionW, actionH, () -> {
				playClickSound();
				sendReset(mode);
			}, true));
		}

		// Title & Live Scan Badge (Top Row)
		int contentX = iconBoxX + iconBoxSize + 10;
		int contentRight = actionX - 10;
		g.text(this.font, mode.displayName(), contentX, y + 7, COL_TEXT_PRIMARY);

		String liveBadge = formatLiveBadge(mode);
		int badgeColor = getLiveBadgeColor(mode);
		int badgeW = this.font.width(liveBadge);
		int titleRight = contentX + this.font.width(mode.displayName()) + 10;
		if (contentRight - badgeW > titleRight) {
			g.text(this.font, liveBadge, contentRight - badgeW, y + 7, badgeColor);
		}

		// Bottom Row inside card: Veinminer-style inline controls!
		int ctrlY = y + 25;
		int ctrlH = 18;
		int cursorX = contentX;

		// 1) Target Mode Pill (Cooldown Only vs Force All)
		String targetLabel = this.config.resetCooldownOnly ? "• Cooldown Only" : "• Force All";
		int targetW = Math.max(88, this.font.width(targetLabel) + 14);
		if (cursorX + targetW <= contentRight) {
			drawInlinePill(g, cursorX, ctrlY, targetW, ctrlH, targetLabel,
					this.config.resetCooldownOnly ? COL_TEXT_PRIMARY : COL_AMBER, mouseX, mouseY, inClip, () -> {
						playClickSound();
						this.config.resetCooldownOnly = !this.config.resetCooldownOnly;
						this.config.save();
						requestScan();
					});
			cursorX += targetW + 5;
		}

		// 2) Signature Veinminer Accent Color Swatch Square (18x18)
		int swatchSize = 18;
		if (cursorX + swatchSize <= contentRight) {
			g.fill(cursorX, ctrlY, cursorX + swatchSize, ctrlY + swatchSize, mode.accentColor());
			drawBorder(g, cursorX, ctrlY, swatchSize, swatchSize, 0xFF14161A);
			cursorX += swatchSize + 5;
		}

		// 3) Vaults Pill (for multi-block chamber/room/radius modes) or Ominous Pill (for single spawner)
		if (mode != ResetMode.NEAREST_SPAWNER) {
			boolean vaultsAllowed = !this.hasScanData || this.scanSummary.vaultResetAllowed();
			String vaultLabel = !vaultsAllowed
					? "Vaults: Off"
					: (this.config.resetVaults ? "Vaults: ON" : "Vaults: Off");
			int vaultW = Math.max(70, this.font.width(vaultLabel) + 12);
			if (cursorX + vaultW <= contentRight) {
				int vCol = !vaultsAllowed ? 0xFF707580 : (this.config.resetVaults ? COL_GREEN : COL_TEXT_MUTED);
				drawInlinePill(g, cursorX, ctrlY, vaultW, ctrlH, vaultLabel, vCol, mouseX, mouseY, inClip, () -> {
					if (!vaultsAllowed) {
						this.statusMessage = "Vault resetting is disabled by the server config.";
						this.statusColor = COL_AMBER;
						return;
					}
					playClickSound();
					this.config.resetVaults = !this.config.resetVaults;
					this.config.save();
					requestScan();
				});
				cursorX += vaultW + 5;
			}
		}

		// 4) Mode-specific inline control pill (Radius stepper, Search Range stepper, or Ominous toggle)
		if (mode == ResetMode.CUSTOM_RADIUS) {
			drawStepperPills(g, cursorX, ctrlY, ctrlH, contentRight, this.config.customRadius + "m", mouseX, mouseY, inClip,
					() -> {
						this.config.customRadius = Math.max(8, this.config.customRadius - 8);
						this.config.save();
						requestScan();
					},
					() -> {
						this.config.customRadius = Math.min(128, this.config.customRadius + 8);
						this.config.save();
						requestScan();
					});
		} else if (mode == ResetMode.NEAREST_CHAMBER) {
			drawStepperPills(g, cursorX, ctrlY, ctrlH, contentRight, this.config.searchChunkRadius + " ch", mouseX, mouseY, inClip,
					() -> {
						this.config.searchChunkRadius = Math.max(4, this.config.searchChunkRadius - 2);
						this.config.save();
						requestScan();
					},
					() -> {
						this.config.searchChunkRadius = Math.min(12, this.config.searchChunkRadius + 2);
						this.config.save();
						requestScan();
					});
		} else {
			String ominousLabel = this.config.clearOminous ? "Ominous: Clear" : "Ominous: Keep";
			int omW = Math.max(82, this.font.width(ominousLabel) + 12);
			if (cursorX + omW <= contentRight) {
				drawInlinePill(g, cursorX, ctrlY, omW, ctrlH, ominousLabel,
						this.config.clearOminous ? COL_TEXT_PRIMARY : COL_AMBER, mouseX, mouseY, inClip, () -> {
							playClickSound();
							this.config.clearOminous = !this.config.clearOminous;
							this.config.save();
						});
			}
		}

		// Register card body selection click zone LAST so inner buttons take priority!
		if (!this.showHelpOverlay) {
			this.clickZones.add(new ClickZone(x, y, w, h, () -> {
				if (this.selectedMode != mode) {
					this.selectedMode = mode;
					this.config.setSelectedMode(mode);
					this.config.save();
					playClickSound();
				}
			}, true));
		}
	}

	private void renderSettingsTab(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int cardH = 44;
		int cardGap = 4;
		int padX = 6;
		int cardW = this.panelW - padX * 2 - 6;
		int rowCount = 8;
		int totalContentH = rowCount * (cardH + cardGap) - cardGap;
		int viewportH = this.listBottom - this.listTop;
		this.maxScroll = Math.max(0.0, totalContentH - viewportH);
		this.scrollOffset = Math.clamp(this.scrollOffset, 0.0, this.maxScroll);

		int y = this.listTop - (int) Math.round(this.scrollOffset);
		int x = this.panelX + padX;

		renderToggleSettingCard(g, x, y, cardW, cardH, 0xFF4ADE62, ICON_CLOCK,
				"Cooldown Filter",
				"Reset only spawners on 30-minute cooldown, or force-reset active ones too.",
				this.config.resetCooldownOnly ? "Cooldown Only" : "Cooldown + Active",
				this.config.resetCooldownOnly ? COL_GREEN : COL_AMBER,
				mouseX, mouseY, () -> {
					this.config.resetCooldownOnly = !this.config.resetCooldownOnly;
					this.config.save();
					requestScan();
				});
		y += cardH + cardGap;

		boolean vaultsAllowed = !this.hasScanData || this.scanSummary.vaultResetAllowed();
		renderToggleSettingCard(g, x, y, cardW, cardH, 0xFF52A5F7, ICON_VAULT,
				"Reset Trial Vaults",
				vaultsAllowed
						? "Also clear rewarded players from Trial Vaults so they can be looted again."
						: "Disabled by server configuration (allowVaultReset = false).",
				!vaultsAllowed ? "Server Disabled" : (this.config.resetVaults ? "ON" : "OFF"),
				!vaultsAllowed ? COL_RED : (this.config.resetVaults ? COL_GREEN : COL_TEXT_MUTED),
				mouseX, mouseY, () -> {
					if (!vaultsAllowed) {
						return;
					}
					this.config.resetVaults = !this.config.resetVaults;
					this.config.save();
					requestScan();
				});
		y += cardH + cardGap;

		renderToggleSettingCard(g, x, y, cardW, cardH, 0xFFEBB852, ICON_OMINOUS,
				"Clear Ominous Trial State",
				"Return ominous spawners back to normal mode when resetting.",
				this.config.clearOminous ? "ON" : "OFF",
				this.config.clearOminous ? COL_GREEN : COL_TEXT_MUTED,
				mouseX, mouseY, () -> {
					this.config.clearOminous = !this.config.clearOminous;
					this.config.save();
				});
		y += cardH + cardGap;

		renderToggleSettingCard(g, x, y, cardW, cardH, 0xFFEB7A34, ICON_SWORD,
				"Despawn Active Mobs on Force Reset",
				"When Force All is active, remove currently spawned trial mobs during reset.",
				this.config.despawnActiveMobs ? "ON" : "OFF",
				this.config.despawnActiveMobs ? COL_AMBER : COL_TEXT_MUTED,
				mouseX, mouseY, () -> {
					this.config.despawnActiveMobs = !this.config.despawnActiveMobs;
					this.config.save();
				});
		y += cardH + cardGap;

		renderToggleSettingCard(g, x, y, cardW, cardH, 0xFFA678E2, ICON_BELL,
				"Reset Sounds & Particles",
				"Play the Trial Spawner shutter chime and copper flame bursts on reset.",
				this.config.playEffects ? "ON" : "OFF",
				this.config.playEffects ? COL_GREEN : COL_TEXT_MUTED,
				mouseX, mouseY, () -> {
					this.config.playEffects = !this.config.playEffects;
					this.config.save();
				});
		y += cardH + cardGap;

		renderToggleSettingCard(g, x, y, cardW, cardH, 0xFF52A5F7, ICON_DOOR,
				"Auto-Close Menu After Reset",
				"Close this UI automatically after a successful reset.",
				this.config.closeAfterReset ? "ON" : "OFF",
				this.config.closeAfterReset ? COL_GREEN : COL_TEXT_MUTED,
				mouseX, mouseY, () -> {
					this.config.closeAfterReset = !this.config.closeAfterReset;
					this.config.save();
				});
		y += cardH + cardGap;

		renderNumericSettingCard(g, x, y, cardW, cardH, 0xFFA678E2, ICON_RADIUS,
				"Custom Reset Radius",
				"Block radius used by the Custom Radius reset mode (8 - 128 blocks).",
				this.config.customRadius + " blocks",
				mouseX, mouseY,
				() -> {
					this.config.customRadius = Math.max(8, this.config.customRadius - 8);
					this.config.save();
					requestScan();
				},
				() -> {
					this.config.customRadius = Math.min(128, this.config.customRadius + 8);
					this.config.save();
					requestScan();
				});
		y += cardH + cardGap;

		renderNumericSettingCard(g, x, y, cardW, cardH, 0xFFEBB852, ICON_COMPASS,
				"Nearest Chamber Search Range",
				"Loaded chunk radius scanned when locating the Nearest Trial Chamber (4 - 12 chunks).",
				this.config.searchChunkRadius + " chunks",
				mouseX, mouseY,
				() -> {
					this.config.searchChunkRadius = Math.max(4, this.config.searchChunkRadius - 2);
					this.config.save();
					requestScan();
				},
				() -> {
					this.config.searchChunkRadius = Math.min(12, this.config.searchChunkRadius + 2);
					this.config.save();
					requestScan();
				});
	}

	private void renderToggleSettingCard(
			GuiGraphicsExtractor g,
			int x,
			int y,
			int w,
			int h,
			int accent,
			ItemStack icon,
			String title,
			String subtitle,
			String valueLabel,
			int valueColor,
			int mouseX,
			int mouseY,
			Runnable onToggle
	) {
		if (y + h < this.listTop || y > this.listBottom) {
			return;
		}
		boolean inClip = mouseY >= this.listTop && mouseY <= this.listBottom;
		boolean hovered = !this.showHelpOverlay && inClip && isHovered(mouseX, mouseY, x, y, w, h);

		g.fill(x, y, x + w, y + h, hovered ? COL_CARD_HOVER : COL_CARD_BG);
		drawBorder(g, x, y, w, h, hovered ? 0xFF565C69 : COL_CARD_BORDER);
		g.fill(x, y, x + 4, y + h, accent);

		int boxX = x + 10;
		int boxY = y + (h - 28) / 2;
		g.fill(boxX, boxY, boxX + 28, boxY + 28, COL_ICON_BG);
		drawBorder(g, boxX, boxY, 28, 28, COL_ICON_BORDER);
		g.item(icon, boxX + 6, boxY + 6);

		int btnW = 104;
		int btnH = 20;
		int btnX = x + w - btnW - 10;
		int btnY = y + (h - btnH) / 2;

		int textX = boxX + 36;
		int maxTextW = Math.max(40, btnX - textX - 10);
		g.text(this.font, title, textX, y + 9, COL_TEXT_PRIMARY);
		g.text(this.font, trimToWidth(subtitle, maxTextW), textX, y + 23, COL_TEXT_MUTED);

		drawInlinePill(g, btnX, btnY, btnW, btnH, valueLabel, valueColor, mouseX, mouseY, inClip, () -> {
			playClickSound();
			onToggle.run();
		});
	}

	private void renderNumericSettingCard(
			GuiGraphicsExtractor g,
			int x,
			int y,
			int w,
			int h,
			int accent,
			ItemStack icon,
			String title,
			String subtitle,
			String valueLabel,
			int mouseX,
			int mouseY,
			Runnable onMinus,
			Runnable onPlus
	) {
		if (y + h < this.listTop || y > this.listBottom) {
			return;
		}
		boolean inClip = mouseY >= this.listTop && mouseY <= this.listBottom;
		boolean hovered = !this.showHelpOverlay && inClip && isHovered(mouseX, mouseY, x, y, w, h);

		g.fill(x, y, x + w, y + h, hovered ? COL_CARD_HOVER : COL_CARD_BG);
		drawBorder(g, x, y, w, h, hovered ? 0xFF565C69 : COL_CARD_BORDER);
		g.fill(x, y, x + 4, y + h, accent);

		int boxX = x + 10;
		int boxY = y + (h - 28) / 2;
		g.fill(boxX, boxY, boxX + 28, boxY + 28, COL_ICON_BG);
		drawBorder(g, boxX, boxY, 28, 28, COL_ICON_BORDER);
		g.item(icon, boxX + 6, boxY + 6);

		int ctrlW = 112;
		int ctrlX = x + w - ctrlW - 10;
		int ctrlY = y + (h - 20) / 2;

		int textX = boxX + 36;
		int maxTextW = Math.max(40, ctrlX - textX - 10);
		g.text(this.font, title, textX, y + 9, COL_TEXT_PRIMARY);
		g.text(this.font, trimToWidth(subtitle, maxTextW), textX, y + 23, COL_TEXT_MUTED);

		drawStepperPills(g, ctrlX, ctrlY, 20, x + w - 10, valueLabel, mouseX, mouseY, inClip, onMinus, onPlus);
	}

	private void renderScrollbar(GuiGraphicsExtractor g) {
		if (this.maxScroll <= 0.5) {
			return;
		}
		int barX = this.panelX + this.panelW - 5;
		int trackTop = this.listTop;
		int trackH = this.listBottom - this.listTop;
		g.fill(barX, trackTop, barX + 3, trackTop + trackH, 0x5522252C);

		int thumbH = Math.max(20, (int) (trackH * (trackH / (trackH + this.maxScroll))));
		int thumbY = trackTop + (int) ((trackH - thumbH) * (this.scrollOffset / this.maxScroll));
		g.fill(barX, thumbY, barX + 3, thumbY + thumbH, 0xCC7B8292);
	}

	private void renderStatusBar(GuiGraphicsExtractor g, int barH) {
		int barY = this.panelY + this.panelH - barH;
		g.fill(this.panelX + 1, barY, this.panelX + this.panelW - 1, this.panelY + this.panelH - 1, 0xCC13161C);
		g.horizontalLine(this.panelX + 1, this.panelX + this.panelW - 2, barY, 0xFF2D313B);
		String trimmed = trimToWidth(this.statusMessage, this.panelW - 16);
		g.text(this.font, trimmed, this.panelX + 8, barY + 7, this.statusColor);
	}

	private void renderFooter(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		// Exact 3-button centered footer from Veinminer screenshot: [ Done ] [ HELP ] [ Reset ]
		int footerY = this.panelY + this.panelH + 10;
		int doneW = 98;
		int helpW = 54;
		int resetW = 98;
		int gap = 6;
		int totalW = doneW + helpW + resetW + gap * 2;
		int startX = (this.width - totalW) / 2;

		drawMcButton(g, startX, footerY, doneW, 20, "Done", COL_TEXT_PRIMARY, mouseX, mouseY, false, () -> {
			playClickSound();
			this.config.save();
			onClose();
		});

		drawMcButton(g, startX + doneW + gap, footerY, helpW, 20, "HELP", COL_GOLD, mouseX, mouseY, false, () -> {
			playClickSound();
			this.showHelpOverlay = !this.showHelpOverlay;
		});

		String resetLabel = this.activeTab == Tab.MODES ? "Reset" : "Defaults";
		int resetTextCol = this.activeTab == Tab.MODES ? this.selectedMode.accentColor() : COL_TEXT_PRIMARY;
		drawMcButton(g, startX + doneW + gap + helpW + gap, footerY, resetW, 20, resetLabel, resetTextCol, mouseX, mouseY, false, () -> {
			playClickSound();
			if (this.activeTab == Tab.MODES) {
				sendReset(this.selectedMode);
			} else {
				this.config.resetToDefaults();
				this.selectedMode = this.config.getSelectedMode();
				this.statusMessage = "Restored default client settings.";
				this.statusColor = COL_AMBER;
				requestScan();
			}
		});
	}

	private void renderHelpOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		g.fill(0, 0, this.width, this.height, 0xA8000000);
		int boxW = Math.min(430, this.width - 32);
		int boxH = 216;
		int bx = (this.width - boxW) / 2;
		int by = (this.height - boxH) / 2;

		g.fill(bx, by, bx + boxW, by + boxH, 0xF015181F);
		drawBorder(g, bx, by, boxW, boxH, COL_GOLD);

		g.centeredText(this.font, "Trial Chamber Reset — Quick Guide", bx + boxW / 2, by + 10, COL_GOLD);
		g.horizontalLine(bx + 10, bx + boxW - 10, by + 24, 0xFF3E424B);

		int tx = bx + 14;
		int ty = by + 32;
		int maxW = boxW - 28;
		String[] lines = {
				"• Entire Trial Chamber: Clears every 30-min spawner cooldown in the whole chamber.",
				"• Current Room: Resets only the specific Trial Chamber room you are standing in.",
				"• Nearest Trial Chamber: Finds the closest loaded Trial Chamber and resets it.",
				"• Nearest Spawner: Resets only the single closest Trial Spawner to you.",
				"• Custom Radius: Resets all spawners within 8–128 blocks around you.",
				"",
				"• Vaults Toggle: Optionally clears Vault loot history so players can re-open Vaults.",
				"• Keybinds: Press [R] to open this UI, or bind Quick Reset in Controls.",
				"• Commands: /trialreset [entire|room|nearest|spawner|radius|status]"
		};

		for (String line : lines) {
			if (!line.isEmpty()) {
				g.text(this.font, trimToWidth(line, maxW), tx, ty, COL_TEXT_PRIMARY);
			}
			ty += 15;
		}

		int closeW = 92;
		int closeX = bx + (boxW - closeW) / 2;
		int closeY = by + boxH - 28;
		drawMcButton(g, closeX, closeY, closeW, 20, "Close Help", COL_GOLD, mouseX, mouseY, true, () -> {
			playClickSound();
			this.showHelpOverlay = false;
		});
	}

	private void drawMcButton(
			GuiGraphicsExtractor g,
			int x,
			int y,
			int w,
			int h,
			String label,
			int textColor,
			int mouseX,
			int mouseY,
			boolean overlayLayer,
			Runnable action
	) {
		boolean activeLayer = overlayLayer == this.showHelpOverlay;
		boolean hovered = activeLayer && isHovered(mouseX, mouseY, x, y, w, h);

		g.fill(x, y, x + w, y + h, hovered ? COL_BTN_HOVER : COL_BTN_BG);
		// Classic crisp Minecraft-style subtle 3D bevel
		g.horizontalLine(x, x + w - 1, y, hovered ? 0xFF8A91A0 : COL_BTN_BORDER_LIGHT);
		g.verticalLine(x, y, y + h - 1, hovered ? 0xFF8A91A0 : COL_BTN_BORDER_LIGHT);
		g.horizontalLine(x, x + w - 1, y + h - 1, COL_BTN_BORDER_DARK);
		g.verticalLine(x + w - 1, y, y + h - 1, COL_BTN_BORDER_DARK);

		g.centeredText(this.font, label, x + w / 2, y + (h - 8) / 2, textColor);

		if (activeLayer) {
			this.clickZones.add(new ClickZone(x, y, w, h, action, false));
		}
	}

	private void drawInlinePill(
			GuiGraphicsExtractor g,
			int x,
			int y,
			int w,
			int h,
			String label,
			int textColor,
			int mouseX,
			int mouseY,
			boolean inClip,
			Runnable action
	) {
		boolean hovered = !this.showHelpOverlay && inClip && isHovered(mouseX, mouseY, x, y, w, h);
		g.fill(x, y, x + w, y + h, hovered ? 0xFF474C57 : COL_BTN_DARK);
		drawBorder(g, x, y, w, h, hovered ? 0xFF7C8393 : 0xFF464B55);
		g.centeredText(this.font, label, x + w / 2, y + (h - 8) / 2, textColor);

		if (!this.showHelpOverlay) {
			this.clickZones.add(new ClickZone(x, y, w, h, action, true));
		}
	}

	private void drawStepperPills(
			GuiGraphicsExtractor g,
			int x,
			int y,
			int h,
			int maxRight,
			String valueText,
			int mouseX,
			int mouseY,
			boolean inClip,
			Runnable onMinus,
			Runnable onPlus
	) {
		int stepW = 18;
		int valW = Math.max(46, this.font.width(valueText) + 12);
		int totalW = stepW + valW + stepW + 4;
		if (x + totalW > maxRight) {
			return;
		}
		drawInlinePill(g, x, y, stepW, h, "-", COL_TEXT_PRIMARY, mouseX, mouseY, inClip, () -> {
			playClickSound();
			onMinus.run();
		});
		int valX = x + stepW + 2;
		g.fill(valX, y, valX + valW, y + h, 0xCC16181E);
		drawBorder(g, valX, y, valW, h, 0xFF3A3F4A);
		g.centeredText(this.font, valueText, valX + valW / 2, y + (h - 8) / 2, COL_TEXT_PRIMARY);

		drawInlinePill(g, valX + valW + 2, y, stepW, h, "+", COL_TEXT_PRIMARY, mouseX, mouseY, inClip, () -> {
			playClickSound();
			onPlus.run();
		});
	}

	private String formatLiveBadge(ResetMode mode) {
		if (!this.hasScanData) {
			return "Scanning...";
		}
		ScanSummary s = this.scanSummary;
		return switch (mode) {
			case ENTIRE_CHAMBER -> {
				if (s.entireTotal() == 0) {
					yield "No chamber nearby";
				}
				String base = s.entireCooldown() > 0
						? s.entireCooldown() + " on cooldown / " + s.entireTotal() + " total"
						: "All " + s.entireTotal() + " ready";
				yield appendVaultSuffix(base, s.entireVaultsUsed());
			}
			case CURRENT_ROOM -> {
				if (s.roomTotal() == 0) {
					yield "No spawners in room";
				}
				String base = s.roomCooldown() > 0
						? s.roomCooldown() + " on cooldown / " + s.roomTotal() + " total"
						: "All " + s.roomTotal() + " ready";
				yield appendVaultSuffix(base, s.roomVaultsUsed());
			}
			case NEAREST_CHAMBER -> {
				if (s.nearestChamberDistance() < 0) {
					yield "None within " + this.config.searchChunkRadius + " chunks";
				}
				String dist = s.nearestChamberDistance() == 0 ? "Here" : s.nearestChamberDistance() + "m away";
				String count = s.nearestChamberCooldown() > 0
						? s.nearestChamberCooldown() + "/" + s.nearestChamberTotal() + " cooldown"
						: "All " + s.nearestChamberTotal() + " ready";
				yield appendVaultSuffix(dist + " • " + count, s.nearestChamberVaultsUsed());
			}
			case NEAREST_SPAWNER -> {
				if (s.nearestSpawnerDistance() < 0) {
					yield "No spawner nearby";
				}
				if (s.nearestSpawnerOnCooldown()) {
					yield formatTime(s.nearestSpawnerCooldownSeconds()) + " left • " + s.nearestSpawnerDistance() + "m";
				}
				yield "Ready • " + s.nearestSpawnerDistance() + "m away";
			}
			case CUSTOM_RADIUS -> {
				if (s.radiusTotal() == 0) {
					yield "0 spawners within " + this.config.customRadius + "m";
				}
				String base = s.radiusCooldown() > 0
						? s.radiusCooldown() + " on cooldown / " + s.radiusTotal() + " total"
						: "All " + s.radiusTotal() + " ready";
				yield appendVaultSuffix(base, s.radiusVaultsUsed());
			}
		};
	}

	private String appendVaultSuffix(String base, int usedVaults) {
		if (this.config.resetVaults && usedVaults > 0 && this.scanSummary.vaultResetAllowed()) {
			return base + " • " + usedVaults + (usedVaults == 1 ? " vault" : " vaults");
		}
		return base;
	}

	private int getLiveBadgeColor(ResetMode mode) {
		if (!this.hasScanData) {
			return COL_TEXT_MUTED;
		}
		ScanSummary s = this.scanSummary;
		return switch (mode) {
			case ENTIRE_CHAMBER -> s.entireCooldown() > 0 ? COL_AMBER : (s.entireTotal() > 0 ? COL_GREEN : COL_TEXT_MUTED);
			case CURRENT_ROOM -> s.roomCooldown() > 0 ? COL_AMBER : (s.roomTotal() > 0 ? COL_GREEN : COL_TEXT_MUTED);
			case NEAREST_CHAMBER -> s.nearestChamberCooldown() > 0
					? COL_AMBER
					: (s.nearestChamberDistance() >= 0 ? COL_GREEN : COL_TEXT_MUTED);
			case NEAREST_SPAWNER -> s.nearestSpawnerOnCooldown()
					? COL_AMBER
					: (s.nearestSpawnerDistance() >= 0 ? COL_GREEN : COL_TEXT_MUTED);
			case CUSTOM_RADIUS -> s.radiusCooldown() > 0 ? COL_AMBER : (s.radiusTotal() > 0 ? COL_GREEN : COL_TEXT_MUTED);
		};
	}

	private static ItemStack getIconForMode(ResetMode mode) {
		return switch (mode) {
			case ENTIRE_CHAMBER -> ICON_ENTIRE;
			case CURRENT_ROOM -> ICON_ROOM;
			case NEAREST_CHAMBER -> ICON_NEAREST;
			case NEAREST_SPAWNER -> ICON_SPAWNER;
			case CUSTOM_RADIUS -> ICON_RADIUS;
		};
	}

	private static String formatTime(int totalSeconds) {
		if (totalSeconds <= 0) {
			return "0s";
		}
		int mins = totalSeconds / 60;
		int secs = totalSeconds % 60;
		if (mins > 0) {
			return mins + "m " + String.format("%02ds", secs);
		}
		return secs + "s";
	}

	private String trimToWidth(String text, int maxWidth) {
		if (this.font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "...";
		int target = Math.max(0, maxWidth - this.font.width(ellipsis));
		return this.font.plainSubstrByWidth(text, target) + ellipsis;
	}

	private static void drawBorder(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.horizontalLine(x, x + w - 1, y, color);
		g.horizontalLine(x, x + w - 1, y + h - 1, color);
		g.verticalLine(x, y, y + h - 1, color);
		g.verticalLine(x + w - 1, y, y + h - 1, color);
	}

	private static boolean isHovered(int mouseX, int mouseY, int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	private void playClickSound() {
		if (this.minecraft != null) {
			this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 1.0F));
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.isLeftMouse()) {
			double mx = event.x();
			double my = event.y();
			for (ClickZone zone : this.clickZones) {
				if (zone.clippedToPanel() && (my < this.listTop || my > this.listBottom)) {
					continue;
				}
				if (zone.contains(mx, my)) {
					zone.action().run();
					return true;
				}
			}
			if (this.showHelpOverlay) {
				this.showHelpOverlay = false;
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!this.showHelpOverlay && this.maxScroll > 0.0) {
			this.scrollOffset = Math.clamp(this.scrollOffset - scrollY * 22.0, 0.0, this.maxScroll);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_ESCAPE && this.showHelpOverlay) {
			this.showHelpOverlay = false;
			return true;
		}
		if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
			if (!this.showHelpOverlay && this.activeTab == Tab.MODES) {
				playClickSound();
				sendReset(this.selectedMode);
				return true;
			}
		}
		return super.keyPressed(event);
	}
}
