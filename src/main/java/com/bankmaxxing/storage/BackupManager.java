package com.bankmaxxing.storage;

import static com.bankmaxxing.storage.BankTagWriter.BANK_TAGS_GROUP;
import static com.bankmaxxing.storage.BankTagWriter.BANK_TAG_LAYOUTS_GROUP;
import static com.bankmaxxing.storage.BankTagWriter.BRIDGE_GROUP;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.Value;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.Text;

public class BackupManager
{
	private static final String BACKUP_PREFIX = "backup-";
	private static final String BEFORE_RESTORE_PREFIX = "before-restore-";
	private static final DateTimeFormatter TS_FMT =
		DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter NAME_FMT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
	private static final DateTimeFormatter LABEL_FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm:ss", Locale.ENGLISH);
	/** Which RuneLite profile a backup is from. No dot, so it is never restored as a setting. */
	private static final String PROFILE_KEY = "profile";
	private static final TypeToken<Map<String, String>> MAP_TYPE = new TypeToken<Map<String, String>>() {};

	private final ConfigManager configManager;
	private final Gson gson;
	private final Filepath backupDir;

	public BackupManager(ConfigManager configManager, Gson gson, Filepath backupDir)
	{
		this.configManager = configManager;
		this.gson = gson;
		this.backupDir = backupDir;
	}

	@Value
	public static class Backup
	{
		Filepath file;
		/** When it was made, as shown to the player. */
		String label;
	}

	public Filepath createBackup() throws IOException
	{
		return writeSnapshot(BACKUP_PREFIX);
	}

	/** The backup made by the last apply. */
	public Optional<Backup> latestBackup() throws IOException
	{
		return find(1, BACKUP_PREFIX).stream().findFirst();
	}

	/** Newest first, with the ones made before a restore. */
	public List<Backup> recentBackups(int limit) throws IOException
	{
		return find(limit, BACKUP_PREFIX, BEFORE_RESTORE_PREFIX);
	}

	private List<Backup> find(int limit, String... prefixes) throws IOException
	{
		List<Filepath> files = new ArrayList<>();
		if (backupDir.exists())
		{
			try (Stream<Filepath> stream = backupDir.walk(1))
			{
				stream.filter(p -> p.isFile() && madeAt(p, prefixes) != null).forEach(files::add);
			}
		}
		files.sort(Comparator.comparing((Filepath p) -> madeAt(p, prefixes)).reversed());

		List<Backup> result = new ArrayList<>();
		for (Filepath file : files)
		{
			if (result.size() == limit)
			{
				break;
			}
			Map<String, String> snapshot = read(file);
			// Tag tabs belong to a RuneLite profile, so another profile's backup would not fit here
			if (snapshot != null && snapshot.getOrDefault(PROFILE_KEY, currentProfile()).equals(currentProfile()))
			{
				result.add(new Backup(file, label(file, snapshot, prefixes)));
			}
		}
		return result;
	}

	/** The time in a backup's file name, or null if it is not a backup. */
	private static String madeAt(Filepath file, String... prefixes)
	{
		String name = file.getFileName();
		for (String prefix : prefixes)
		{
			if (name.startsWith(prefix) && name.endsWith(".json"))
			{
				return name.substring(prefix.length(), name.length() - ".json".length());
			}
		}
		return null;
	}

	private static String label(Filepath file, Map<String, String> snapshot, String... prefixes)
	{
		String when = madeAt(file, prefixes);
		try
		{
			when = LABEL_FMT.format(NAME_FMT.parse(when.substring(0, Math.min(15, when.length()))));
		}
		catch (DateTimeException ignored)
		{
			// A renamed file shows its name
		}
		int tabs = Text.fromCSV(snapshot.getOrDefault(BANK_TAGS_GROUP + "." + BankTagWriter.TAG_TABS_KEY, "")).size();
		boolean beforeRestore = file.getFileName().startsWith(BEFORE_RESTORE_PREFIX);
		return when + " (" + tabs + (tabs == 1 ? " tab" : " tabs") + (beforeRestore ? ", before a restore)" : ")");
	}

	private Map<String, String> read(Filepath file) throws IOException
	{
		try (InputStream in = file.openInputStream())
		{
			return gson.fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), MAP_TYPE.getType());
		}
		catch (JsonParseException ex)
		{
			return null;
		}
	}

	private String currentProfile()
	{
		ConfigProfile profile = configManager.getProfile();
		return profile == null ? "" : String.valueOf(profile.getId());
	}

	/** Puts bank tags back to a backup. The state being replaced is saved first. */
	public void restore(Backup backup) throws IOException
	{
		Map<String, String> snapshot = read(backup.getFile());
		if (snapshot == null)
		{
			throw new IOException("The backup can't be read.");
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
	}

	private Filepath writeSnapshot(String filePrefix) throws IOException
	{
		backupDir.createDirectories();
		Map<String, String> snapshot = new LinkedHashMap<>();
		snapshot.put(PROFILE_KEY, currentProfile());

		collectGroup(BANK_TAGS_GROUP, "", snapshot);
		collectGroup(BANK_TAG_LAYOUTS_GROUP, BankTagWriter.LAYOUT_PREFIX, snapshot);
		collectKey(BANK_TAG_LAYOUTS_GROUP, "layoutEnabledByDefault", snapshot);
		collectKey(BANK_TAG_LAYOUTS_GROUP, "showLayoutPlaceholders", snapshot);
		collectGroup(BRIDGE_GROUP, BankTagWriter.ADDED_PREFIX, snapshot);

		Filepath out = backupDir.joinSegment(filePrefix + TS_FMT.format(Instant.now()) + ".json");
		out.write(gson.toJson(snapshot).getBytes(StandardCharsets.UTF_8));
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
