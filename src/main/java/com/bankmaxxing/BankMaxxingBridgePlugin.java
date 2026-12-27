package com.bankmaxxing;

import com.bankmaxxing.model.BankItem;
import com.bankmaxxing.model.LayoutTab;
import com.bankmaxxing.model.TabChanges;
import com.bankmaxxing.storage.BackupManager;
import com.bankmaxxing.storage.BankTagWriter;
import com.bankmaxxing.ui.BankMaxxingBridgePanel;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.InventoryID;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.LinkBrowser;
import okhttp3.OkHttpClient;

@Slf4j
@PluginDescriptor(
	name = "07bank Bridge",
	description = "Optional bridge for 07bank: syncs your bank, worn and carried items on demand and applies bank tag tabs and layouts with automatic backup.",
	tags = {"bank", "tags", "layouts", "sync", "bridge"},
	internalName = "07bank-bridge",
	legacyDataDirectory = "07bank-backups"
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

	/** Longest list in a dialog, and how many backups are offered. */
	private static final int MAX_LISTED = 10;

	private NavigationButton navButton;
	private BankMaxxingBridgePanel panel;
	private BridgeClient bridgeClient;
	private BackupManager backupManager;
	private BankTagWriter bankTagWriter;
	private ExecutorService executor;

	private volatile List<BankItem> cachedBank = Collections.emptyList();
	/** RuneLite's key for the account {@link #cachedBank} belongs to. */
	private String cachedBankOwner;

	@Value
	private static class Account
	{
		/** Random, made by this plugin. */
		String id;
		/** Bank, worn and carried items. Empty until the bank has been opened. */
		List<BankItem> items;

		List<Integer> itemIds()
		{
			return items.stream().map(BankItem::getId).collect(Collectors.toList());
		}
	}

	@Provides
	BankMaxxingBridgeConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(BankMaxxingBridgeConfig.class);
	}

	@Override
	protected void startUp() throws IOException
	{
		bridgeClient = new BridgeClient(okHttpClient, gson);
		backupManager = new BackupManager(configManager, gson, getPluginDirectory());
		bankTagWriter = new BankTagWriter(configManager);
		executor = Executors.newSingleThreadExecutor(r ->
		{
			Thread t = new Thread(r, "07bank-bridge");
			t.setDaemon(true);
			return t;
		});

		panel = new BankMaxxingBridgePanel(this, config);
		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "/com/bankmaxxing/icon.png");
		navButton = NavigationButton.builder()
			.tooltip("07bank Bridge")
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
		forgetBank();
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
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		forgetBank();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (BankMaxxingBridgeConfig.GROUP.equals(event.getGroup()) && "pairCode".equals(event.getKey()) && panel != null)
		{
			panel.setCode(config.pairCode());
		}
	}

	private void captureBankSnapshot(ItemContainer container)
	{
		if (container == null)
		{
			return;
		}
		cachedBank = BankSnapshot.add(itemManager, Collections.emptyList(), container);
		cachedBankOwner = configManager.getRSProfileKey();
		if (panel != null)
		{
			panel.setBankCount(cachedBank.size());
		}
	}

	/** One account's bank must never be sent as another's. */
	private void forgetBank()
	{
		cachedBank = Collections.emptyList();
		cachedBankOwner = null;
		if (panel != null)
		{
			panel.setBankCount(0);
		}
	}

	/**
	 * The account that is logged in, with the bank plus what is worn and carried right now.
	 * Null when no one is logged in. Client thread only.
	 */
	private Account currentAccount()
	{
		String profileKey = configManager.getRSProfileKey();
		if (client.getGameState() != GameState.LOGGED_IN || profileKey == null)
		{
			return null;
		}
		if (!cachedBank.isEmpty() && !profileKey.equals(cachedBankOwner))
		{
			forgetBank();
		}
		if (cachedBank.isEmpty() && isBankOpen())
		{
			captureBankSnapshot(client.getItemContainer(InventoryID.BANK));
		}
		String id = configManager.getRSProfileConfiguration(BankMaxxingBridgeConfig.GROUP, "accountId");
		if (id == null)
		{
			id = UUID.randomUUID().toString().replace("-", "");
			configManager.setRSProfileConfiguration(BankMaxxingBridgeConfig.GROUP, "accountId", id);
		}
		List<BankItem> items = cachedBank.isEmpty() ? cachedBank : BankSnapshot.add(itemManager, cachedBank,
			client.getItemContainer(InventoryID.INVENTORY),
			client.getItemContainer(InventoryID.EQUIPMENT));
		return new Account(id, items);
	}

	private interface Work
	{
		void run(Account account) throws Exception;
	}

	/** Runs work that talks to 07bank for the logged-in account, off the client thread. */
	private void start(String status, Work work)
	{
		panel.setBusy(true);
		clientThread.invokeLater(() ->
		{
			Account account = currentAccount();
			if (account == null)
			{
				panel.setStatus("Log in to the game first.", true);
				panel.setBusy(false);
				return;
			}
			panel.setStatus(status, false);
			executor.submit(() ->
			{
				try
				{
					work.run(account);
				}
				catch (Exception ex)
				{
					log.warn("07bank request failed", ex);
					panel.setStatus("That didn't work. " + ex.getMessage(), true);
				}
				finally
				{
					panel.setBusy(false);
				}
			});
		});
	}

	public void syncAndOpen()
	{
		start("Syncing to 07bank...", account ->
		{
			List<LayoutTab> tabs = readTabs(account);
			if (account.getItems().isEmpty() && (tabs == null || tabs.isEmpty()))
			{
				panel.setStatus("Nothing to sync yet. Open your bank in game, then click Sync again.", true);
				return;
			}
			BridgeClient.SyncResult result;
			try
			{
				result = send(account, tabs, null);
			}
			catch (BridgeClient.UnknownCodeException ex)
			{
				configManager.setConfiguration(BankMaxxingBridgeConfig.GROUP, "pairCode", bridgeClient.createCode(config.studioUrl()));
				result = send(account, tabs, null);
			}

			String status = tabs == null
				? "Synced " + result.getItems() + " items. Your tag tabs could not be read, so they were not sent."
				: "Synced " + tabs.size() + " tag tabs and " + result.getItems() + " items.";
			if (account.getItems().isEmpty())
			{
				status = "Synced " + tabs.size() + " tag tabs. To send your items too, open your bank and sync again.";
			}
			if (!result.isPageOpen())
			{
				LinkBrowser.browse(BridgeClient.connectUrl(config.studioUrl(), config.pairCode()));
			}
			panel.setStatus(status + (result.isPageOpen() ? " 07bank is open in your browser." : " Opening 07bank..."), tabs == null);
		});
	}

	/** Null when they can't be read, so 07bank keeps those of the last sync. */
	private List<LayoutTab> readTabs(Account account)
	{
		try
		{
			return bankTagWriter.readCurrentTabs(account.itemIds());
		}
		catch (RuntimeException ex)
		{
			log.warn("Could not read existing bank tags for sync", ex);
			return null;
		}
	}

	private BridgeClient.SyncResult send(Account account, List<LayoutTab> tabs, BridgeClient.Applied applied) throws IOException
	{
		String code = BridgeClient.normalizePairCode(config.pairCode());
		if (!BridgeClient.isPairCode(code))
		{
			throw new BridgeClient.UnknownCodeException("Not connected yet.");
		}
		BridgeClient.SyncResult result = bridgeClient.syncBank(config.studioUrl(), code, account.getId(), account.getItems(), tabs, applied);
		if (tabs != null)
		{
			bankTagWriter.markSynced(tabs);
		}
		return result;
	}

	public void fetchChanges()
	{
		String code = BridgeClient.normalizePairCode(config.pairCode());
		if (!BridgeClient.isPairCode(code))
		{
			panel.setStatus("Not connected yet. Click Sync and open 07bank first.", true);
			return;
		}
		start("Checking 07bank for changes...", account ->
		{
			BridgeClient.PullResult pulled;
			try
			{
				pulled = bridgeClient.pullChanges(config.studioUrl(), code, account.getId());
			}
			catch (BridgeClient.UnknownCodeException ex)
			{
				panel.setStatus("The connection to 07bank has expired. Click Sync and open 07bank to connect again.", true);
				return;
			}
			TabChanges changes = pulled.getChanges();
			if (changes == null)
			{
				panel.setStatus(pulled.isOtherAccount()
					? "The changes waiting on 07bank are for another account. Log in to that one to apply them."
					: "No changes are waiting. Click Send on 07bank first.", pulled.isOtherAccount());
				return;
			}
			BankTagWriter.Outcome preview = bankTagWriter.preview(changes, account.itemIds());
			SwingUtilities.invokeLater(() -> confirm(account.getId(), changes, preview));
		});
	}

	private void confirm(String accountId, TabChanges changes, BankTagWriter.Outcome preview)
	{
		if (preview.isEmpty())
		{
			panel.setStatus(preview.getSkipped().isEmpty()
				? "Your tag tabs already match 07bank. Click Sync to refresh it."
				: "Nothing was applied. " + skippedNote(preview), !preview.getSkipped().isEmpty());
			return;
		}
		StringBuilder text = new StringBuilder();
		appendNames(text, "Updated", preview.getUpdated());
		appendNames(text, "Added", preview.getAdded());
		appendNames(text, "Removed", preview.getRemoved());
		if (preview.isReordered())
		{
			text.append("New tab order\n\n");
		}
		if (!preview.getSkipped().isEmpty())
		{
			text.append(skippedNote(preview)).append("\n\n");
		}
		text.append("A backup is saved first.");
		if (ask(text.toString(), "Apply changes from 07bank?"))
		{
			clientThread.invokeLater(() -> apply(accountId, changes));
		}
		else
		{
			panel.setStatus("Canceled. The changes are still waiting.", false);
		}
	}

	private static void appendNames(StringBuilder text, String title, List<String> names)
	{
		if (names.isEmpty())
		{
			return;
		}
		text.append(title).append(" (").append(names.size()).append(")\n");
		names.stream().limit(MAX_LISTED).forEach(name -> text.append("  \u2022 ").append(name).append('\n'));
		if (names.size() > MAX_LISTED)
		{
			text.append("  and ").append(names.size() - MAX_LISTED).append(" more\n");
		}
		text.append('\n');
	}

	private static String skippedNote(BankTagWriter.Outcome outcome)
	{
		return "Skipped, because they changed in game since your last sync: " + String.join(", ", outcome.getSkipped())
			+ ".\nClick Sync to see both versions on 07bank.";
	}

	/** Client thread only. */
	private void apply(String accountId, TabChanges changes)
	{
		Account account = currentAccount();
		if (account == null || !account.getId().equals(accountId))
		{
			panel.setStatus("The account changed, so nothing was applied.", true);
			return;
		}
		if (isBankOpen())
		{
			panel.setStatus("Close your bank, then click Apply again. Nothing was changed.", true);
			return;
		}
		BankTagWriter.Outcome outcome;
		try
		{
			backupManager.createBackup();
			outcome = bankTagWriter.apply(changes, account.itemIds());
		}
		catch (Exception ex)
		{
			log.warn("Failed to apply 07bank changes", ex);
			panel.setStatus("Apply failed. " + ex.getMessage() + " Click Undo last apply if your tabs look wrong.", true);
			return;
		}

		String done = "Applied. " + (isBankTagsEnabled()
			? "Open your bank to see it."
			: "Turn on RuneLite's Bank Tags plugin to see it.")
			+ (outcome.getSkipped().isEmpty() ? "" : "\n" + skippedNote(outcome));
		panel.setStatus(done, false);
		// Part of the same click: tells 07bank what is in game now, so it stops showing the changes as waiting
		executor.submit(() ->
		{
			try
			{
				send(account, readTabs(account), new BridgeClient.Applied(changes.getStagedAt(), outcome.writtenTabs()));
			}
			catch (Exception ex)
			{
				log.warn("Could not report the apply to 07bank", ex);
				panel.setStatus(done + "\n07bank could not be told. Click Sync later.", false);
			}
		});
	}

	public void undoLastApply()
	{
		try
		{
			Optional<BackupManager.Backup> latest = backupManager.latestBackup();
			if (latest.isEmpty())
			{
				panel.setStatus("There is no apply to undo yet.", true);
			}
			else if (ask("Put your bank tags back to how they were before the last apply?\n"
				+ latest.get().getLabel() + "\n\nTag changes you made in game since then are undone too.", "Undo last apply?"))
			{
				clientThread.invokeLater(() -> restore(latest.get()));
			}
		}
		catch (IOException ex)
		{
			log.warn("Could not list backups", ex);
			panel.setStatus("Your backups could not be read. " + ex.getMessage(), true);
		}
	}

	public void chooseBackup()
	{
		try
		{
			List<BackupManager.Backup> backups = backupManager.recentBackups(MAX_LISTED);
			if (backups.isEmpty())
			{
				panel.setStatus("No backups yet. One is saved each time you apply changes.", false);
				return;
			}
			JComboBox<String> list = new JComboBox<>(backups.stream().map(BackupManager.Backup::getLabel).toArray(String[]::new));
			int choice = JOptionPane.showConfirmDialog(panel,
				new Object[]{"Put your bank tags back to:", list, "Your current tabs are saved to this list first."},
				"Backups", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
			if (choice == JOptionPane.OK_OPTION)
			{
				BackupManager.Backup backup = backups.get(list.getSelectedIndex());
				clientThread.invokeLater(() -> restore(backup));
			}
		}
		catch (IOException ex)
		{
			log.warn("Could not list backups", ex);
			panel.setStatus("Your backups could not be read. " + ex.getMessage(), true);
		}
	}

	private void restore(BackupManager.Backup backup)
	{
		if (isBankOpen())
		{
			panel.setStatus("Close your bank, then try again. Nothing was changed.", true);
			return;
		}
		try
		{
			backupManager.restore(backup);
			panel.setStatus("Your tabs are back to " + backup.getLabel() + ". Click Sync to update 07bank.", false);
		}
		catch (Exception ex)
		{
			log.warn("Restore failed", ex);
			panel.setStatus("Restore failed. " + ex.getMessage(), true);
		}
	}

	private boolean ask(String text, String title)
	{
		return JOptionPane.showConfirmDialog(panel, text, title,
			JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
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
		clientThread.invokeLater(() ->
		{
			Account account = currentAccount();
			List<BankItem> items = account == null ? Collections.emptyList() : account.getItems();
			if (items.isEmpty())
			{
				panel.setStatus("Open your bank in-game first so the bridge can read your items.", true);
				return;
			}
			StringBuilder sb = new StringBuilder("Item id\tItem name\tItem quantity\n");
			for (BankItem item : items)
			{
				sb.append(item.getId()).append('\t')
					.append(item.getName()).append('\t')
					.append(item.getQuantity()).append('\n');
			}
			SwingUtilities.invokeLater(() ->
			{
				Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(sb.toString()), null);
				panel.setStatus("Copied " + items.size() + " items (bank, worn and carried) to clipboard.", false);
			});
		});
	}
}
