package com.bankmaxxing.storage;

import static com.bankmaxxing.storage.BankTagWriter.BANK_TAGS_GROUP;
import static com.bankmaxxing.storage.BankTagWriter.BANK_TAG_LAYOUTS_GROUP;
import static com.bankmaxxing.storage.BankTagWriter.BRIDGE_GROUP;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.runelite.client.RuneLite;
import net.runelite.client.config.ConfigManager;

public class BackupManager
{
	private static final String BACKUP_PREFIX = "backup-";
	private static final String BEFORE_RESTORE_PREFIX = "before-restore-";
	private static final DateTimeFormatter TS_FMT =
		DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneId.systemDefault());
	private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {}.getType();

	private final ConfigManager configManager;
	private final Gson gson;
	private final Path backupDir;
	private final List<Path> backupDirs = new ArrayList<>();

	public BackupManager(ConfigManager configManager, Gson gson)
	{
		// Backups made under the old name stay where they are and are still found
		this(configManager, gson,
			Paths.get(RuneLite.RUNELITE_DIR.getPath(), "07bank-backups"),
			Paths.get(RuneLite.RUNELITE_DIR.getPath(), "bankmaxxing-backups"));
	}

	/**
	 * @param backupDir where new backups are written
	 * @param olderDirs folders that are only searched for existing backups
	 */
	public BackupManager(ConfigManager configManager, Gson gson, Path backupDir, Path... olderDirs)
	{
		backupDirs.add(backupDir);
		backupDirs.addAll(Arrays.asList(olderDirs));
		this.configManager = configManager;
		this.gson = gson;
		this.backupDir = backupDir;
	}

	public Path createBackup() throws IOException
	{
		return writeSnapshot(BACKUP_PREFIX);
	}

	public Optional<Path> latestBackup() throws IOException
	{
		List<Path> backups = new ArrayList<>();
		for (Path dir : backupDirs)
		{
			if (!Files.exists(dir))
			{
				continue;
			}
			try (Stream<Path> stream = Files.list(dir))
			{
				stream
					.filter(p -> p.getFileName().toString().startsWith(BACKUP_PREFIX) && p.getFileName().toString().endsWith(".json"))
					.forEach(backups::add);
			}
		}
		// File names carry the time, so the newest sorts last whichever folder it is in
		return backups.stream().max(Comparator.comparing(p -> p.getFileName().toString()));
	}

	/**
	 * Puts bank tags back to the latest backup. The state being replaced is saved first
	 * under a separate name, so it can be recovered by hand.
	 */
	public Optional<Path> restoreLatestBackup() throws IOException
	{
		Optional<Path> latest = latestBackup();
		if (latest.isEmpty())
		{
			return Optional.empty();
		}

		String json = new String(Files.readAllBytes(latest.get()), StandardCharsets.UTF_8);
		Map<String, String> snapshot = gson.fromJson(json, MAP_TYPE);
		if (snapshot == null)
		{
			return Optional.empty();
		}

		writeSnapshot(BEFORE_RESTORE_PREFIX);
		clearCurrentTagData();
		for (Map.Entry<String, String> entry : snapshot.entrySet())
		{
			String fullKey = entry.getKey();
			int dot = fullKey.indexOf('.');
			if (dot <= 0)
			{
				continue;
			}
			configManager.setConfiguration(fullKey.substring(0, dot), fullKey.substring(dot + 1), entry.getValue());
		}

		return latest;
	}

	private Path writeSnapshot(String filePrefix) throws IOException
	{
		Files.createDirectories(backupDir);
		Map<String, String> snapshot = new LinkedHashMap<>();

		collectGroup(BANK_TAGS_GROUP, "", snapshot);
		collectGroup(BANK_TAG_LAYOUTS_GROUP, BankTagWriter.LAYOUT_PREFIX, snapshot);
		collectKey(BANK_TAG_LAYOUTS_GROUP, "layoutEnabledByDefault", snapshot);
		collectKey(BANK_TAG_LAYOUTS_GROUP, "showLayoutPlaceholders", snapshot);
		collectGroup(BRIDGE_GROUP, BankTagWriter.OWNED_PREFIX, snapshot);
		collectGroup(BRIDGE_GROUP, BankTagWriter.ADDED_PREFIX, snapshot);

		Path out = backupDir.resolve(filePrefix + TS_FMT.format(Instant.now()) + ".json");
		Files.write(out, gson.toJson(snapshot).getBytes(StandardCharsets.UTF_8));
		return out;
	}

	private void clearCurrentTagData()
	{
		configManager.unsetConfiguration(BANK_TAGS_GROUP, BankTagWriter.TAG_TABS_KEY);
		clearGroup(BANK_TAGS_GROUP, BankTagWriter.ITEM_PREFIX);
		clearGroup(BANK_TAGS_GROUP, BankTagWriter.ICON_PREFIX);
		clearGroup(BANK_TAGS_GROUP, BankTagWriter.LAYOUT_PREFIX);
		clearGroup(BANK_TAGS_GROUP, BankTagWriter.HIDDEN_PREFIX);
		clearGroup(BANK_TAG_LAYOUTS_GROUP, BankTagWriter.LAYOUT_PREFIX);
		clearGroup(BRIDGE_GROUP, BankTagWriter.OWNED_PREFIX);
		clearGroup(BRIDGE_GROUP, BankTagWriter.ADDED_PREFIX);
	}

	private void collectGroup(String group, String keyPrefix, Map<String, String> out)
	{
		List<String> keys = configManager.getConfigurationKeys(group + "." + keyPrefix);
		for (String fullKey : keys)
		{
			int dot = fullKey.indexOf('.');
			if (dot <= 0)
			{
				continue;
			}
			String key = fullKey.substring(dot + 1);
			String value = configManager.getConfiguration(group, key);
			if (value != null)
			{
				out.put(group + "." + key, value);
			}
		}
	}

	private void collectKey(String group, String key, Map<String, String> out)
	{
		String value = configManager.getConfiguration(group, key);
		if (value != null)
		{
			out.put(group + "." + key, value);
		}
	}

	private void clearGroup(String group, String keyPrefix)
	{
		List<String> keys = configManager.getConfigurationKeys(group + "." + keyPrefix);
		for (String fullKey : keys)
		{
			int dot = fullKey.indexOf('.');
			if (dot > 0)
			{
				configManager.unsetConfiguration(group, fullKey.substring(dot + 1));
			}
		}
	}
}
