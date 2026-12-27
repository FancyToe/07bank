package com.banktagarchitect.ui;

import com.banktagarchitect.model.ArchitectPlan;
import com.banktagarchitect.model.LayoutTab;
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
import javax.swing.JOptionPane;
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
		void onGenerate(List<String> selectedActivities, String customPrompt);
		void onApplyPlan(ArchitectPlan plan);
		void onBackup();
		void onRestore();
		void onCopyLastImportStrings();
		void onCopyBankTsv();
		void onOpenWebStudio();
	}

	private static final Map<String, String> DEFAULT_ACTIVITIES = new LinkedHashMap<>();
	static
	{
		DEFAULT_ACTIVITIES.put("toa", "ToA (Tombs of Amascut)");
		DEFAULT_ACTIVITIES.put("cox", "CoX (Chambers of Xeric)");
		DEFAULT_ACTIVITIES.put("doom", "Doom of Mokhaiotl");
		DEFAULT_ACTIVITIES.put("araxxor", "Araxxor");
		DEFAULT_ACTIVITIES.put("maggot", "The Maggot King");
		DEFAULT_ACTIVITIES.put("slayer", "Slayer / TDs / Demonics");
		DEFAULT_ACTIVITIES.put("farming", "Farming & Seaweed Runs");
		DEFAULT_ACTIVITIES.put("rumours", "Hunter Rumours");
		DEFAULT_ACTIVITIES.put("clue", "Clue Scrolls");
		DEFAULT_ACTIVITIES.put("blast", "Blast Furnace");
		DEFAULT_ACTIVITIES.put("sailing", "Sailing Trip Loadout");
		DEFAULT_ACTIVITIES.put("sepulchre", "Hallowed Sepulchre");
		DEFAULT_ACTIVITIES.put("gotr", "Guardians of the Rift");
		DEFAULT_ACTIVITIES.put("mahogany", "Mahogany Homes");
	}

	private final Actions actions;
	private final JLabel bankStatusLabel = new JLabel("Open your bank in-game to scan items");
	private final JLabel statusLabel = new JLabel("Ready");
	private final JTextArea promptArea = new JTextArea(4, 18);
	private final JButton generateButton = new JButton("Generate & Preview Layouts");
	private final JButton copyButton = new JButton("Copy Import Strings");
	private final JButton copyBankButton = new JButton("Copy Bank TSV");
	private final JButton webStudioButton = new JButton("Open Web Studio");
	private final JButton backupButton = new JButton("Backup");
	private final JButton restoreButton = new JButton("Restore");
	private final Map<String, JCheckBox> activityBoxes = new LinkedHashMap<>();

	public BankTagArchitectPanel(Actions actions)
	{
		super(false);
		this.actions = actions;
		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);
		content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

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

		for (Map.Entry<String, String> entry : DEFAULT_ACTIVITIES.entrySet())
		{
			JCheckBox cb = new JCheckBox(entry.getValue(), true);
			cb.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			cb.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			cb.setFont(FontManager.getRunescapeSmallFont());
			activityBoxes.put(entry.getKey(), cb);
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

		// Primary built-in button
		generateButton.setAlignmentX(LEFT_ALIGNMENT);
		generateButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
		generateButton.setBackground(ColorScheme.BRAND_ORANGE);
		generateButton.setForeground(Color.BLACK);
		generateButton.addActionListener(e -> actions.onGenerate(getSelectedActivityIds(), promptArea.getText()));
		content.add(generateButton);
		content.add(Box.createVerticalStrut(6));

		copyButton.setAlignmentX(LEFT_ALIGNMENT);
		copyButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		copyButton.setEnabled(false);
		copyButton.addActionListener(e -> actions.onCopyLastImportStrings());
		content.add(copyButton);
		content.add(Box.createVerticalStrut(8));

		// Web Studio Bridge Row
		JLabel bridgeHeader = new JLabel("Web Studio Bridge:");
		bridgeHeader.setFont(FontManager.getRunescapeSmallFont());
		bridgeHeader.setForeground(Color.WHITE);
		bridgeHeader.setAlignmentX(LEFT_ALIGNMENT);
		content.add(bridgeHeader);
		content.add(Box.createVerticalStrut(4));

		JPanel webRow = new JPanel(new GridLayout(1, 2, 6, 0));
		webRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		webRow.setAlignmentX(LEFT_ALIGNMENT);
		webRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		copyBankButton.addActionListener(e -> actions.onCopyBankTsv());
		webStudioButton.addActionListener(e -> actions.onOpenWebStudio());
		webRow.add(copyBankButton);
		webRow.add(webStudioButton);
		content.add(webRow);
		content.add(Box.createVerticalStrut(8));

		// Backup / Restore Row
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

		statusLabel.setFont(FontManager.getRunescapeSmallFont());
		statusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		statusLabel.setAlignmentX(LEFT_ALIGNMENT);
		content.add(statusLabel);

		JScrollPane outerScroll = new JScrollPane(content);
		outerScroll.setBorder(null);
		outerScroll.getVerticalScrollBar().setUnitIncrement(16);
		add(outerScroll, BorderLayout.CENTER);
	}

	private List<String> getSelectedActivityIds()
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

	public void promptPreviewAndApply(ArchitectPlan plan, boolean replaceExisting)
	{
		SwingUtilities.invokeLater(() ->
		{
			generateButton.setEnabled(true);
			backupButton.setEnabled(true);
			restoreButton.setEnabled(true);
			copyButton.setEnabled(true);

			StringBuilder summary = new StringBuilder();
			summary.append("Generated ").append(plan.getTabs().size()).append(" tabs covering ")
				.append(plan.getCoveredUniqueItems()).append(" / ").append(plan.getTotalBankItems())
				.append(" bank items.\n");
			summary.append(replaceExisting
				? "Mode: Replace existing tag tabs (automatic backup will be saved first).\n\n"
				: "Mode: Merge with existing tag tabs (automatic backup will be saved first).\n\n");

			for (LayoutTab tab : plan.getTabs())
			{
				summary.append("• ").append(tab.getTitle())
					.append(" (").append(tab.getId()).append(") — ")
					.append(tab.getSlotToItemId().size()).append(" items\n");
			}
			if (!plan.getWarnings().isEmpty())
			{
				summary.append("\nValidator notes (").append(plan.getWarnings().size()).append("): ")
					.append(plan.getWarnings().get(0));
			}

			JTextArea previewText = new JTextArea(summary.toString(), 14, 36);
			previewText.setEditable(false);
			previewText.setLineWrap(true);
			previewText.setWrapStyleWord(true);
			JScrollPane scroll = new JScrollPane(previewText);

			int choice = JOptionPane.showConfirmDialog(
				this,
				scroll,
				"Preview Bank Tag Layouts",
				JOptionPane.OK_CANCEL_OPTION,
				JOptionPane.PLAIN_MESSAGE
			);

			if (choice == JOptionPane.OK_OPTION)
			{
				actions.onApplyPlan(plan);
			}
			else
			{
				statusLabel.setText("<html><body style='width:185px'>Preview cancelled. You can still copy import strings.</body></html>");
				statusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			}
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
				+ plan.getCoveredUniqueItems() + "/" + plan.getTotalBankItems() + " items covered).";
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
