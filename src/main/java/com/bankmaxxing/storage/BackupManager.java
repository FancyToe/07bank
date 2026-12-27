package com.bankmaxxing.storage;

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
	private static final String BANK_TAGS_GROUP = "banktags";
	private static final String BANK_TAG_LAYOUTS_GROUP = "banktaglayouts";
	private static final DateTimeFormatter TS_FMT =
		DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneId.systemDefault());
	private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {}.getType();

	private final ConfigManager configManager;
	private final Gson gson;
	private final Path backupDir;

	public BackupManager(ConfigManager configManager, Gson gson)
	{
		this(configManager, gson, Paths.get(RuneLite.RUNELITE_DIR.getPath(), "bankmaxxing-backups"));
	}

	public BackupManager(ConfigManager configManager, Gson gson, Path backupDir)
	{
		this.configManager = configManager;
		this.gson = gson;
		this.backupDir = backupDir;
	}

	public Path createBackup() throws IOException
	{
		Files.createDirectories(backupDir);
		Map<String, String> snapshot = new LinkedHashMap<>();

		collectGroup(BANK_TAGS_GROUP, "", snapshot);
		collectGroup(BANK_TAG_LAYOUTS_GROUP, "layout_", snapshot);
		collectKey(BANK_TAG_LAYOUTS_GROUP, "layoutEnabledByDefault", snapshot);
		collectKey(BANK_TAG_LAYOUTS_GROUP, "showLayoutPlaceholders", snapshot);

		String filename = "backup-" + TS_FMT.format(Instant.now()) + ".json";
		Path out = backupDir.resolve(filename);
		Files.write(out, gson.toJson(snapshot).getBytes(StandardCharsets.UTF_8));
		return out;
	}

	public Optional<Path> restoreLatestBackup() throws IOException
	{
		if (!Files.exists(backupDir))
		{
			return Optional.empty();
		}

		Optional<Path> latest;
		try (Stream<Path> stream = Files.list(backupDir))
		{
			latest = stream
				.filter(p -> p.getFileName().toString().startsWith("backup-") && p.getFileName().toString().endsWith(".json"))
				.max(Comparator.comparing(p -> p.getFileName().toString()));
		}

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

	public void clearCurrentTagData()
	{
		clearGroup(BANK_TAGS_GROUP, "item_");
		clearGroup(BANK_TAGS_GROUP, "icon_");
		configManager.unsetConfiguration(BANK_TAGS_GROUP, "tagtabs");
		clearGroup(BANK_TAG_LAYOUTS_GROUP, "layout_");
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
