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
import java.awt.Insets;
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

	private final JLabel bankStatusLabel = new JLabel();
	private final JButton syncButton = new JButton("Sync and open 07bank");
	private final JButton applyButton = new JButton("Apply changes from 07bank");
	private final JButton undoButton = new JButton("Undo last apply");
	private final JButton backupsButton = new JButton("Backups...");
	private final JButton openButton = new JButton("Open 07bank");
	private final JButton copyButton = new JButton("Copy bank");
	private final JTextField codeField = new JTextField();
	private final JPanel codeRow = new JPanel(new BorderLayout(6, 0));
	private final JTextArea statusArea = new JTextArea(5, 18);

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
		content.add(Box.createVerticalStrut(8));

		// Bank scan status badge
		bankStatusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		bankStatusLabel.setFont(bankStatusLabel.getFont().deriveFont(Font.BOLD, 11.5f));
		bankStatusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
		content.add(bankStatusLabel);
		content.add(Box.createVerticalStrut(10));

		styleButton(syncButton, new Color(212, 140, 28), Color.BLACK);
		styleButton(applyButton, new Color(46, 133, 85), Color.WHITE);
		syncButton.setToolTipText("Sends your items and tag tabs, and opens 07bank connected to this client");
		applyButton.setToolTipText("Shows what will change first. Close your bank before applying.");
		syncButton.addActionListener(e -> plugin.syncAndOpen());
		applyButton.addActionListener(e -> plugin.fetchChanges());
		content.add(syncButton);
		content.add(Box.createVerticalStrut(6));
		content.add(applyButton);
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
		statusArea.setText("Sync sends your bank, worn and carried items, your bank tag tabs, and a random ID that tells your accounts apart. Never your character name.");
		content.add(statusArea);
		content.add(Box.createVerticalStrut(10));

		JPanel tools = new JPanel(new GridLayout(2, 2, 6, 6));
		tools.setBackground(ColorScheme.DARK_GRAY_COLOR);
		tools.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
		tools.setAlignmentX(Component.LEFT_ALIGNMENT);
		undoButton.setToolTipText("Put your bank tags back to how they were before the last apply");
		backupsButton.setToolTipText("Go back to one of your last 10 backups");
		openButton.setToolTipText("Open 07bank without syncing");
		copyButton.setToolTipText("Copy your item list as text");
		undoButton.addActionListener(e -> plugin.undoLastApply());
		backupsButton.addActionListener(e -> plugin.chooseBackup());
		openButton.addActionListener(e -> LinkBrowser.browse(config.pairCode().isEmpty()
			? BridgeClient.sanitizeBaseUrl(config.studioUrl())
			: BridgeClient.connectUrl(config.studioUrl(), config.pairCode())));
		copyButton.addActionListener(e -> plugin.copyBankTsvToClipboard());
		for (JButton button : new JButton[]{undoButton, backupsButton, openButton, copyButton})
		{
			button.setMargin(new Insets(2, 2, 2, 2));
			button.setFont(button.getFont().deriveFont(11f));
			button.setFocusPainted(false);
			tools.add(button);
		}
		content.add(tools);
		content.add(Box.createVerticalStrut(10));

		JLabel codeLabel = new JLabel("Code for another device:");
		codeLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		codeLabel.setFont(codeLabel.getFont().deriveFont(11f));
		codeField.setEditable(false);
		codeField.setHorizontalAlignment(JTextField.CENTER);
		codeField.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
		codeRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		codeRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
		codeRow.setAlignmentX(Component.LEFT_ALIGNMENT);
		codeRow.setToolTipText("Enter it on 07bank on another computer or phone. Anyone with it can see this bank.");
		codeRow.add(codeLabel, BorderLayout.WEST);
		codeRow.add(codeField, BorderLayout.CENTER);
		content.add(codeRow);
		setCode(config.pairCode());
		setBankCount(0);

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

	public void setCode(String raw)
	{
		String code = BridgeClient.normalizePairCode(raw);
		SwingUtilities.invokeLater(() ->
		{
			codeField.setText(code.length() == 6 ? code.substring(0, 3) + "-" + code.substring(3) : "");
			codeRow.setVisible(code.length() == 6);
		});
	}

	/** @param count 0 when the bank has not been read */
	public void setBankCount(int count)
	{
		SwingUtilities.invokeLater(() ->
		{
			bankStatusLabel.setText(count > 0 ? "Bank read: " + count + " items" : "Open your bank once to read it");
			bankStatusLabel.setForeground(count > 0 ? new Color(82, 214, 138) : ColorScheme.LIGHT_GRAY_COLOR);
		});
	}

	public void setBusy(boolean busy)
	{
		SwingUtilities.invokeLater(() ->
		{
			for (JButton button : new JButton[]{syncButton, applyButton, undoButton, backupsButton})
			{
				button.setEnabled(!busy);
			}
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
