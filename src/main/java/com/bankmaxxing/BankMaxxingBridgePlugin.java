package com.bankmaxxing;

import com.bankmaxxing.model.BankItem;
import com.bankmaxxing.model.LayoutTab;
import com.bankmaxxing.storage.BackupManager;
import com.bankmaxxing.storage.BankTagWriter;
import com.bankmaxxing.ui.BankMaxxingBridgePanel;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.inject.Inject;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import okhttp3.OkHttpClient;

@Slf4j
@PluginDescriptor(
	name = "BankMaxxing Bridge",
	description = "Optional bridge for BankMaxxing Web Studio: syncs your bank items on demand and applies bank tag tabs and layouts with automatic backup.",
	tags = {"bank", "tags", "layouts", "sync", "bridge"}
)
public class BankMaxxingBridgePlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ItemManager itemManager;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private PluginManager pluginManager;

	@Inject
	private OkHttpClient okHttpClient;

	@Inject
	private Gson gson;

	@Inject
	private BankMaxxingBridgeConfig config;

	private NavigationButton navButton;
	private BankMaxxingBridgePanel panel;
	private BridgeClient bridgeClient;
	private BackupManager backupManager;
	private BankTagWriter bankTagWriter;
	private ExecutorService executor;

	private volatile List<BankItem> cachedBank = Collections.emptyList();

	@Provides
	BankMaxxingBridgeConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(BankMaxxingBridgeConfig.class);
	}

	@Override
	protected void startUp()
	{
		bridgeClient = new BridgeClient(okHttpClient, gson);
		backupManager = new BackupManager(configManager, gson);
		bankTagWriter = new BankTagWriter(configManager);
		bankTagWriter.forgetRemovedTabs();
		executor = Executors.newSingleThreadExecutor(r ->
		{
			Thread t = new Thread(r, "bankmaxxing-bridge");
			t.setDaemon(true);
			return t;
		});

		panel = new BankMaxxingBridgePanel(this, config);
		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "/com/bankmaxxing/icon.png");
		navButton = NavigationButton.builder()
			.tooltip("BankMaxxing Bridge")
			.icon(icon)
			.priority(6)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
	}

	@Override
	protected void shutDown()
	{
		if (navButton != null)
		{
			clientToolbar.removeNavigation(navButton);
			navButton = null;
		}
		if (executor != null)
		{
			executor.shutdownNow();
			executor = null;
		}
		cachedBank = Collections.emptyList();
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() != InventoryID.BANK.getId())
		{
			return;
		}
		captureBankSnapshot(event.getItemContainer());
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (BankTagWriter.BANK_TAGS_GROUP.equals(event.getGroup()) && BankTagWriter.TAG_TABS_KEY.equals(event.getKey()))
		{
			bankTagWriter.forgetRemovedTabs();
		}
	}

	private void captureBankSnapshot(ItemContainer container)
	{
		if (container == null)
		{
			return;
		}
		Map<Integer, BankItem> unique = new LinkedHashMap<>();
		for (Item item : container.getItems())
		{
			int rawId = item.getId();
			int qty = item.getQuantity();
			if (rawId <= 0 || qty <= 0)
			{
				continue;
			}
			int canonicalId = itemManager.canonicalize(rawId);
			ItemComposition comp = itemManager.getItemComposition(canonicalId);
			String name = comp != null && comp.getName() != null ? comp.getName() : ("Item #" + canonicalId);
			if ("null".equalsIgnoreCase(name) || "Bank filler".equalsIgnoreCase(name))
			{
				continue;
			}
			BankItem prev = unique.get(canonicalId);
			if (prev != null)
			{
				unique.put(canonicalId, new BankItem(canonicalId, prev.getName(), prev.getQuantity() + qty));
			}
			else
			{
				unique.put(canonicalId, new BankItem(canonicalId, name, qty));
			}
		}
		cachedBank = Collections.unmodifiableList(new ArrayList<>(unique.values()));
		if (panel != null)
		{
			panel.setBankCount(cachedBank.size());
		}
	}

	public void savePairCode(String normalizedCode)
	{
		if (normalizedCode != null && !normalizedCode.equals(config.pairCode()))
		{
			configManager.setConfiguration(BankMaxxingBridgeConfig.GROUP, "pairCode", normalizedCode);
		}
	}

	public void syncBankToStudio(String pairCode)
	{
		List<BankItem> snapshot = cachedBank;
		if (snapshot.isEmpty())
		{
			clientThread.invokeLater(() ->
			{
				ItemContainer bank = client.getItemContainer(InventoryID.BANK);
				if (bank != null)
				{
					captureBankSnapshot(bank);
					runSyncAsync(pairCode, cachedBank);
				}
				else
				{
					panel.setStatus("Open your bank in-game first so the bridge can read your items.", true);
				}
			});
			return;
		}
		runSyncAsync(pairCode, snapshot);
	}

	private void runSyncAsync(String pairCode, List<BankItem> items)
	{
		if (items.isEmpty())
		{
			panel.setStatus("No bank items found. Open your bank in-game first.", true);
			return;
		}
		panel.setBusy(true);
		panel.setStatus("Syncing " + items.size() + " items to BankMaxxing Studio...", false);

		executor.submit(() ->
		{
			try
			{
				int synced = bridgeClient.syncBank(config.studioUrl(), pairCode, items);
				panel.setStatus("Synced " + synced + " items! Switch to BankMaxxing Web Studio to edit with Banker AI.", false);
			}
			catch (Exception ex)
			{
				log.warn("BankMaxxing sync failed", ex);
				panel.setStatus("Sync failed: " + ex.getMessage(), true);
			}
			finally
			{
				panel.setBusy(false);
			}
		});
	}

	public void pullAndApplyFromStudio(String pairCode)
	{
		panel.setBusy(true);
		panel.setStatus("Checking BankMaxxing Studio for pushed layouts...", false);

		executor.submit(() ->
		{
			try
			{
				BridgeClient.PulledLayout pulled = bridgeClient.pullLayout(config.studioUrl(), pairCode);
				if (!pulled.isHasPendingLayout() || pulled.getTabs().isEmpty())
				{
					panel.setStatus("No pushed layouts found for this Pair Code yet. Click 'Push to RuneLite' in Web Studio first.", false);
					return;
				}

				SwingUtilities.invokeLater(() -> confirmAndApply(pulled));
			}
			catch (Exception ex)
			{
				log.warn("BankMaxxing pull failed", ex);
				panel.setStatus("Pull failed: " + ex.getMessage(), true);
			}
			finally
			{
				panel.setBusy(false);
			}
		});
	}

	private void confirmAndApply(BridgeClient.PulledLayout pulled)
	{
		boolean replace = config.replaceExistingTabs();
		List<LayoutTab> tabs = pulled.getTabs();
		List<String> names = bankTagWriter.targetNames(tabs, replace);

		StringBuilder summary = new StringBuilder();
		summary.append("Plan: ").append(pulled.getPlanTitle()).append('\n');
		summary.append("Tabs to apply (").append(tabs.size()).append("):\n");
		int renamed = 0;
		for (int i = 0; i < tabs.size(); i++)
		{
			LayoutTab tab = tabs.get(i);
			boolean isRenamed = !names.get(i).equals(tab.getId());
			if (isRenamed)
			{
				renamed++;
			}
			if (i < 12)
			{
				summary.append("  • ").append(tab.getTitle())
					.append(" (").append(tab.getSlotToItemId().size()).append(" slots)");
				if (isRenamed)
				{
					summary.append(" as \"").append(names.get(i)).append('"');
				}
				summary.append('\n');
			}
		}
		if (tabs.size() > 12)
		{
			summary.append("  ... and ").append(tabs.size() - 12).append(" more tabs\n");
		}
		summary.append('\n');
		if (renamed > 0)
		{
			summary.append(renamed).append(" tab(s) get a new name so your own tabs stay as they are.\n");
		}
		summary.append(replace
			? "Mode: Replace your existing tag tabs (automatic backup saved first)."
			: "Mode: Keep your own tag tabs (automatic backup saved first).");

		int choice = JOptionPane.showConfirmDialog(
			panel,
			summary.toString(),
			"Apply BankMaxxing Layouts?",
			JOptionPane.OK_CANCEL_OPTION,
			JOptionPane.QUESTION_MESSAGE
		);

		if (choice != JOptionPane.OK_OPTION)
		{
			panel.setStatus("Apply canceled.", false);
			return;
		}

		clientThread.invokeLater(() -> apply(tabs, replace));
	}

	private void apply(List<LayoutTab> tabs, boolean replace)
	{
		if (isBankOpen())
		{
			panel.setStatus("Close your bank, then click Pull & Apply again. Nothing was changed.", true);
			return;
		}
		try
		{
			Path backup = backupManager.createBackup();
			bankTagWriter.applyTabs(tabs, replace);
			String next = isBankTagsEnabled()
				? "Open your bank to view."
				: "Turn on RuneLite's Bank Tags plugin to see them.";
			panel.setStatus("Applied " + tabs.size() + " tabs! Backup saved: " + backup.getFileName() + ". " + next, false);
		}
		catch (Exception ex)
		{
			log.warn("Failed to apply BankMaxxing layouts", ex);
			panel.setStatus("Apply failed: " + ex.getMessage(), true);
		}
	}

	public void restoreLastBackup()
	{
		try
		{
			Optional<Path> latest = backupManager.latestBackup();
			if (latest.isEmpty())
			{
				panel.setStatus("No BankMaxxing backups found yet.", true);
				return;
			}
			int choice = JOptionPane.showConfirmDialog(
				panel,
				"Put your bank tags back to " + latest.get().getFileName() + "?\n"
					+ "Tag changes made since that backup will be undone.",
				"Restore BankMaxxing Backup?",
				JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.WARNING_MESSAGE
			);
			if (choice == JOptionPane.OK_OPTION)
			{
				clientThread.invokeLater(this::restore);
			}
		}
		catch (Exception ex)
		{
			log.warn("Restore failed", ex);
			panel.setStatus("Restore failed: " + ex.getMessage(), true);
		}
	}

	private void restore()
	{
		if (isBankOpen())
		{
			panel.setStatus("Close your bank, then click Restore Backup again. Nothing was changed.", true);
			return;
		}
		try
		{
			Optional<Path> restored = backupManager.restoreLatestBackup();
			if (restored.isPresent())
			{
				panel.setStatus("Restored backup: " + restored.get().getFileName() + ". Open your bank to view.", false);
			}
			else
			{
				panel.setStatus("No BankMaxxing backups found yet.", true);
			}
		}
		catch (Exception ex)
		{
			log.warn("Restore failed", ex);
			panel.setStatus("Restore failed: " + ex.getMessage(), true);
		}
	}

	/** Bank Tags keeps the open bank's tabs and layout in memory and would save over our changes. */
	private boolean isBankOpen()
	{
		Widget bank = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
		return bank != null && !bank.isHidden();
	}

	private boolean isBankTagsEnabled()
	{
		return pluginManager.getPlugins().stream()
			.filter(BankTagsPlugin.class::isInstance)
			.allMatch(pluginManager::isPluginEnabled);
	}

	public void copyBankTsvToClipboard()
	{
		List<BankItem> snapshot = cachedBank;
		if (snapshot.isEmpty())
		{
			panel.setStatus("Open your bank in-game first so the bridge can read your items.", true);
			return;
		}
		StringBuilder sb = new StringBuilder("Item id\tItem name\tItem quantity\n");
		for (BankItem item : snapshot)
		{
			sb.append(item.getId()).append('\t')
				.append(item.getName()).append('\t')
				.append(item.getQuantity()).append('\n');
		}
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(sb.toString()), null);
		panel.setStatus("Copied " + snapshot.size() + " bank items (TSV) to clipboard.", false);
	}
}
