package com.bankmaxxing.ui;

import com.bankmaxxing.BankMaxxingBridgeConfig;
import com.bankmaxxing.BankMaxxingBridgePlugin;
import com.bankmaxxing.BridgeClient;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.LinkBrowser;

public class BankMaxxingBridgePanel extends PluginPanel
{
	private final BankMaxxingBridgePlugin plugin;
	private final BankMaxxingBridgeConfig config;

	private final JTextField pairCodeField = new JTextField();
	private final JLabel bankStatusLabel = new JLabel("Items: open your bank to read them");
	private final JButton syncButton = new JButton("1. Sync Bank to 07bank");
	private final JButton openStudioButton = new JButton("2. Open 07bank");
	private final JButton pullButton = new JButton("3. Pull & Apply Layouts");
	private final JButton restoreButton = new JButton("Restore");
	private final JButton copyTsvButton = new JButton("Copy bank");
	private final JTextArea statusArea = new JTextArea(4, 18);

	public BankMaxxingBridgePanel(BankMaxxingBridgePlugin plugin, BankMaxxingBridgeConfig config)
	{
		super(false);
		this.plugin = plugin;
		this.config = config;

		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);
		content.setBorder(new EmptyBorder(10, 10, 10, 10));

		// Title
		JLabel title = new JLabel("07bank Bridge");
		title.setForeground(new Color(255, 152, 31));
		title.setFont(title.getFont().deriveFont(Font.BOLD, 15f));
		title.setAlignmentX(Component.LEFT_ALIGNMENT);
		content.add(title);

		JLabel subtitle = new JLabel("Optional website sync bridge");
		subtitle.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		subtitle.setFont(subtitle.getFont().deriveFont(11f));
		subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
		content.add(subtitle);
		content.add(Box.createVerticalStrut(10));

		// Bank scan status badge
		bankStatusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		bankStatusLabel.setFont(bankStatusLabel.getFont().deriveFont(Font.BOLD, 11.5f));
		bankStatusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
		content.add(bankStatusLabel);
		content.add(Box.createVerticalStrut(10));

		// Pair Code input
		JLabel codeLabel = new JLabel("Pair code from 07bank (6 characters):");
		codeLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		codeLabel.setFont(codeLabel.getFont().deriveFont(11f));
		codeLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
		content.add(codeLabel);
		content.add(Box.createVerticalStrut(4));

		pairCodeField.setText(config.pairCode());
		pairCodeField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		pairCodeField.setAlignmentX(Component.LEFT_ALIGNMENT);
		pairCodeField.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
		content.add(pairCodeField);
		content.add(Box.createVerticalStrut(10));

		// Primary 3-step Bridge Workflow
		styleButton(syncButton, new Color(212, 140, 28), Color.BLACK);
		styleButton(openStudioButton, ColorScheme.DARKER_GRAY_COLOR, Color.WHITE);
		styleButton(pullButton, new Color(46, 133, 85), Color.WHITE);

		syncButton.addActionListener(e -> plugin.syncBankToStudio(getEnteredPairCode()));
		openStudioButton.addActionListener(e -> LinkBrowser.browse(BridgeClient.sanitizeBaseUrl(config.studioUrl())));
		pullButton.addActionListener(e -> plugin.pullAndApplyFromStudio(getEnteredPairCode()));

		content.add(syncButton);
		content.add(Box.createVerticalStrut(6));
		content.add(openStudioButton);
		content.add(Box.createVerticalStrut(6));
		content.add(pullButton);
		content.add(Box.createVerticalStrut(12));

		// Status readout
		statusArea.setEditable(false);
		statusArea.setLineWrap(true);
		statusArea.setWrapStyleWord(true);
		statusArea.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		statusArea.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		statusArea.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR),
			new EmptyBorder(6, 6, 6, 6)
		));
		statusArea.setAlignmentX(Component.LEFT_ALIGNMENT);
		statusArea.setText("Sync sends only the IDs, names & quantities of your bank, worn and carried items, plus your bank tag tabs. Never your RSN.");
		content.add(statusArea);
		content.add(Box.createVerticalStrut(10));

		// Secondary safety utilities
		JPanel utilRow = new JPanel(new GridLayout(1, 2, 6, 0));
		utilRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		utilRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		utilRow.setAlignmentX(Component.LEFT_ALIGNMENT);
		restoreButton.setToolTipText("Put your bank tags back to the last backup");
		copyTsvButton.setToolTipText("Copy your item list as TSV");
		restoreButton.addActionListener(e -> plugin.restoreLastBackup());
		copyTsvButton.addActionListener(e -> plugin.copyBankTsvToClipboard());
		utilRow.add(restoreButton);
		utilRow.add(copyTsvButton);
		content.add(utilRow);

		add(content, BorderLayout.NORTH);
	}

	private void styleButton(JButton btn, Color bg, Color fg)
	{
		btn.setBackground(bg);
		btn.setForeground(fg);
		btn.setFocusPainted(false);
		btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
		btn.setAlignmentX(Component.LEFT_ALIGNMENT);
	}

	public String getEnteredPairCode()
	{
		String entered = BridgeClient.normalizePairCode(pairCodeField.getText());
		if (!entered.isEmpty())
		{
			plugin.savePairCode(entered);
			return entered;
		}
		return BridgeClient.normalizePairCode(config.pairCode());
	}

	public void setPairCodeText(String code)
	{
		SwingUtilities.invokeLater(() -> pairCodeField.setText(code != null ? code : ""));
	}

	public void setBankCount(int count)
	{
		SwingUtilities.invokeLater(() ->
		{
			bankStatusLabel.setText("Items: " + count + " read from your bank");
			bankStatusLabel.setForeground(new Color(82, 214, 138));
		});
	}

	public void setBusy(boolean busy)
	{
		SwingUtilities.invokeLater(() ->
		{
			syncButton.setEnabled(!busy);
			pullButton.setEnabled(!busy);
			restoreButton.setEnabled(!busy);
		});
	}

	public void setStatus(String message, boolean error)
	{
		SwingUtilities.invokeLater(() ->
		{
			statusArea.setForeground(error ? new Color(255, 138, 138) : ColorScheme.LIGHT_GRAY_COLOR);
			statusArea.setText(message);
		});
	}
}
