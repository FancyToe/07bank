package com.banktagarchitect;

import com.banktagarchitect.llm.LayoutValidator;
import com.banktagarchitect.llm.LlmClient;
import com.banktagarchitect.llm.PromptBuilder;
import com.banktagarchitect.model.ArchitectPlan;
import com.banktagarchitect.model.BankItem;
import com.banktagarchitect.storage.BackupManager;
import com.banktagarchitect.storage.BankTagWriter;
import com.banktagarchitect.ui.BankTagArchitectPanel;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ScheduledExecutorService;
import java.util.stream.Collectors;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import okhttp3.OkHttpClient;

@Slf4j
@PluginDescriptor(
	name = "Bank Tag Architect",
	description = "AI-powered Bank Tag Layout generator that scans your bank and builds optimal boss, activity, and storage tabs",
	tags = {"bank", "tags", "layouts", "ai", "llm", "sort"}
)
public class BankTagArchitectPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ItemManager itemManager;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private OkHttpClient okHttpClient;

	@Inject
	private Gson gson;

	@Inject
	private ScheduledExecutorService executor;

	@Inject
	private BankTagArchitectConfig config;

	private BankTagArchitectPanel panel;
	private NavigationButton navButton;

	private PromptBuilder promptBuilder;
	private LlmClient llmClient;
	private LayoutValidator layoutValidator;
	private BackupManager backupManager;
	private BankTagWriter bankTagWriter;

	private volatile List<BankItem> lastScannedBank = Collections.emptyList();
	private volatile ArchitectPlan lastPlan;

	@Override
	protected void startUp()
	{
		promptBuilder = new PromptBuilder();
		llmClient = new LlmClient(okHttpClient, gson);
		layoutValidator = new LayoutValidator(gson);
		backupManager = new BackupManager(configManager, gson);
		bankTagWriter = new BankTagWriter(configManager, backupManager);

		panel = new BankTagArchitectPanel(new BankTagArchitectPanel.Actions()
		{
			@Override
			public void onGenerateAndApply(List<String> selectedActivities, String customPrompt)
			{
				generateAndApplyAsync(selectedActivities, customPrompt);
			}

			@Override
			public void onBackup()
			{
				runBackupAsync();
			}

			@Override
			public void onRestore()
			{
				runRestoreAsync();
			}

			@Override
			public void onCopyLastImportStrings()
			{
				copyLastImportStrings();
			}
		});

		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "icon.png");
		navButton = NavigationButton.builder()
			.tooltip("Bank Tag Architect")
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
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() != InventoryID.BANK.getId())
		{
			return;
		}

		ItemContainer bank = event.getItemContainer();
		if (bank == null)
		{
			return;
		}

		List<BankItem> items = new ArrayList<>();
		for (Item item : bank.getItems())
		{
			if (item == null || item.getId() <= 0 || item.getQuantity() <= 0)
			{
				continue;
			}
			ItemComposition comp = itemManager.getItemComposition(item.getId());
			if (comp.getPlaceholderTemplateId() != -1)
			{
				continue; // skip empty bank placeholders
			}
			items.add(new BankItem(item.getId(), comp.getName(), item.getQuantity()));
		}

		lastScannedBank = Collections.unmodifiableList(items);
		panel.updateBankCount(items.size());
	}

	private void generateAndApplyAsync(List<String> selectedActivities, String customPrompt)
	{
		List<BankItem> snapshot = lastScannedBank;
		if (snapshot.isEmpty())
		{
			panel.showError("Open your bank in-game first so I can scan your items.");
			return;
		}

		panel.setBusy(true, "Backing up tags & contacting " + config.provider().getDisplayName() + "...");

		executor.submit(() ->
		{
			try
			{
				backupManager.createBackup();
				String systemPrompt = promptBuilder.buildSystemPrompt(config);
				String userPrompt = promptBuilder.buildUserPrompt(
					snapshot,
					selectedActivities,
					customPrompt,
					bankTagWriter.getExistingTabNames()
				);

				String rawJson = llmClient.generateRawJson(config, systemPrompt, userPrompt);
				ArchitectPlan plan = layoutValidator.parseAndValidate(rawJson, snapshot);
				bankTagWriter.applyPlan(plan, config.replaceExistingTabs());

				lastPlan = plan;
				panel.showSuccess(plan);
			}
			catch (Exception ex)
			{
				log.warn("Bank Tag Architect failed", ex);
				panel.showError(ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
			}
		});
	}

	private void runBackupAsync()
	{
		panel.setBusy(true, "Saving backup...");
		executor.submit(() ->
		{
			try
			{
				Path file = backupManager.createBackup();
				panel.setBusy(false, "Backup saved: " + file.getFileName());
			}
			catch (Exception ex)
			{
				panel.showError("Backup failed: " + ex.getMessage());
			}
		});
	}

	private void runRestoreAsync()
	{
		panel.setBusy(true, "Restoring latest backup...");
		executor.submit(() ->
		{
			try
			{
				Optional<Path> restored = backupManager.restoreLatestBackup();
				if (restored.isPresent())
				{
					panel.setBusy(false, "Restored: " + restored.get().getFileName());
				}
				else
				{
					panel.showError("No backup found yet.");
				}
			}
			catch (Exception ex)
			{
				panel.showError("Restore failed: " + ex.getMessage());
			}
		});
	}

	private void copyLastImportStrings()
	{
		ArchitectPlan plan = lastPlan;
		if (plan == null)
		{
			return;
		}
		String all = plan.getTabs().stream()
			.map(BankTagWriter::formatImportString)
			.collect(Collectors.joining("\n\n"));
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(all), null);
		panel.setBusy(false, "Copied " + plan.getTabs().size() + " import strings to clipboard!");
	}

	@Provides
	BankTagArchitectConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(BankTagArchitectConfig.class);
	}
}
