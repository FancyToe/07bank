package com.banktagarchitect.ui;

import com.banktagarchitect.model.ArchitectPlan;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

public class BankTagArchitectPanel extends PluginPanel
{
	public interface Actions
	{
		void onGenerateAndApply(List<String> selectedActivities, String customPrompt);
		void onBackup();
		void onRestore();
		void onCopyLastImportStrings();
	}

	private static final String[] DEFAULT_ACTIVITIES = {
		"ToA (Tombs of Amascut)",
		"CoX (Chambers of Xeric)",
		"Doom of Mokhaiotl",
		"Araxxor",
		"The Maggot King",
		"Slayer / TDs / Demonics",
		"Farming & Seaweed Runs",
		"Hunter Rumours",
		"Clue Scrolls",
		"Blast Furnace",
		"Sailing Trip Loadout",
		"Hallowed Sepulchre",
		"Guardians of the Rift",
		"Mahogany Homes"
	};

	private final JLabel bankStatusLabel = new JLabel("Open your bank in-game to scan items");
	private final JLabel statusLabel = new JLabel("Ready");
	private final JTextArea promptArea = new JTextArea(4, 18);
	private final JButton generateButton = new JButton("Generate & Apply Layouts");
	private final JButton copyButton = new JButton("Copy Import Strings");
	private final JButton backupButton = new JButton("Backup");
	private final JButton restoreButton = new JButton("Restore");
	private final Map<String, JCheckBox> activityBoxes = new LinkedHashMap<>();

	public BankTagArchitectPanel(Actions actions)
	{
		super(false);
		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);
		content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		// Header
		JLabel title = new JLabel("Bank Tag Architect");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);
		title.setAlignmentX(LEFT_ALIGNMENT);
		content.add(title);

		bankStatusLabel.setFont(FontManager.getRunescapeSmallFont());
		bankStatusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		bankStatusLabel.setAlignmentX(LEFT_ALIGNMENT);
		content.add(Box.createVerticalStrut(4));
		content.add(bankStatusLabel);
		content.add(Box.createVerticalStrut(10));

		// Boss & Activity Checkboxes
		JLabel actHeader = new JLabel("Boss & Activity Loadouts:");
		actHeader.setFont(FontManager.getRunescapeSmallFont());
		actHeader.setForeground(Color.WHITE);
		actHeader.setAlignmentX(LEFT_ALIGNMENT);
		content.add(actHeader);
		content.add(Box.createVerticalStrut(4));

		JPanel checkPanel = new JPanel(new GridLayout(0, 1, 2, 2));
		checkPanel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		checkPanel.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		checkPanel.setAlignmentX(LEFT_ALIGNMENT);

		for (String act : DEFAULT_ACTIVITIES)
		{
			JCheckBox cb = new JCheckBox(act, true);
			cb.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			cb.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			cb.setFont(FontManager.getRunescapeSmallFont());
			activityBoxes.put(act, cb);
			checkPanel.add(cb);
		}
		content.add(checkPanel);
		content.add(Box.createVerticalStrut(10));

		// Custom Gameflow Prompt
		JLabel promptHeader = new JLabel("Custom Gameflow Instructions:");
		promptHeader.setFont(FontManager.getRunescapeSmallFont());
		promptHeader.setForeground(Color.WHITE);
		promptHeader.setAlignmentX(LEFT_ALIGNMENT);
		content.add(promptHeader);
		content.add(Box.createVerticalStrut(4));

		promptArea.setLineWrap(true);
		promptArea.setWrapStyleWord(true);
		promptArea.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		promptArea.setForeground(Color.WHITE);
		promptArea.setCaretColor(Color.WHITE);
		promptArea.setFont(FontManager.getRunescapeSmallFont());
		promptArea.setText("Combine TDs, Demonics, and general Slayer into one hub tab. Keep Rune Pouch and teleports 1 click away.");
		JScrollPane promptScroll = new JScrollPane(promptArea);
		promptScroll.setAlignmentX(LEFT_ALIGNMENT);
		promptScroll.setPreferredSize(new Dimension(210, 80));
		promptScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
		content.add(promptScroll);
		content.add(Box.createVerticalStrut(10));

		// Action Buttons
		generateButton.setAlignmentX(LEFT_ALIGNMENT);
		generateButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
		generateButton.setBackground(ColorScheme.BRAND_ORANGE);
		generateButton.setForeground(Color.BLACK);
		generateButton.addActionListener(e -> actions.onGenerateAndApply(getSelectedActivities(), promptArea.getText()));
		content.add(generateButton);
		content.add(Box.createVerticalStrut(6));

		copyButton.setAlignmentX(LEFT_ALIGNMENT);
		copyButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		copyButton.setEnabled(false);
		copyButton.addActionListener(e -> actions.onCopyLastImportStrings());
		content.add(copyButton);
		content.add(Box.createVerticalStrut(6));

		JPanel backupRow = new JPanel(new GridLayout(1, 2, 6, 0));
		backupRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		backupRow.setAlignmentX(LEFT_ALIGNMENT);
		backupRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		backupButton.addActionListener(e -> actions.onBackup());
		restoreButton.addActionListener(e -> actions.onRestore());
		backupRow.add(backupButton);
		backupRow.add(restoreButton);
		content.add(backupRow);
		content.add(Box.createVerticalStrut(10));

		// Status readout
		statusLabel.setFont(FontManager.getRunescapeSmallFont());
		statusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		statusLabel.setAlignmentX(LEFT_ALIGNMENT);
		content.add(statusLabel);

		JScrollPane outerScroll = new JScrollPane(content);
		outerScroll.setBorder(null);
		outerScroll.getVerticalScrollBar().setUnitIncrement(16);
		add(outerScroll, BorderLayout.CENTER);
	}

	private List<String> getSelectedActivities()
	{
		List<String> selected = new ArrayList<>();
		for (Map.Entry<String, JCheckBox> entry : activityBoxes.entrySet())
		{
			if (entry.getValue().isSelected())
			{
				selected.add(entry.getKey());
			}
		}
		return selected;
	}

	public void updateBankCount(int count)
	{
		SwingUtilities.invokeLater(() ->
		{
			bankStatusLabel.setText("Bank scanned: " + count + " unique items");
			bankStatusLabel.setForeground(ColorScheme.PROGRESS_COMPLETE_COLOR);
		});
	}

	public void setBusy(boolean busy, String statusMessage)
	{
		SwingUtilities.invokeLater(() ->
		{
			generateButton.setEnabled(!busy);
			backupButton.setEnabled(!busy);
			restoreButton.setEnabled(!busy);
			statusLabel.setText("<html><body style='width:185px'>" + statusMessage + "</body></html>");
			statusLabel.setForeground(busy ? ColorScheme.BRAND_ORANGE : ColorScheme.LIGHT_GRAY_COLOR);
		});
	}

	public void showSuccess(ArchitectPlan plan)
	{
		SwingUtilities.invokeLater(() ->
		{
			generateButton.setEnabled(true);
			backupButton.setEnabled(true);
			restoreButton.setEnabled(true);
			copyButton.setEnabled(true);
			String msg = "Applied " + plan.getTabs().size() + " tabs ("
				+ plan.getCoveredUniqueItems() + "/" + plan.getTotalBankItems() + " items covered)."
				+ (plan.getWarnings().isEmpty() ? "" : " " + plan.getWarnings().size() + " note(s).");
			statusLabel.setText("<html><body style='width:185px'>" + msg + "</body></html>");
			statusLabel.setForeground(ColorScheme.PROGRESS_COMPLETE_COLOR);
		});
	}

	public void showError(String error)
	{
		SwingUtilities.invokeLater(() ->
		{
			generateButton.setEnabled(true);
			backupButton.setEnabled(true);
			restoreButton.setEnabled(true);
			statusLabel.setText("<html><body style='width:185px'>" + error + "</body></html>");
			statusLabel.setForeground(ColorScheme.PROGRESS_ERROR_COLOR);
		});
	}
}
