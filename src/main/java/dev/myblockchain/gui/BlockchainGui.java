package dev.myblockchain.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.UIManager;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import dev.myblockchain.cli.BlockchainNode;
import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.core.Wallet;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.payload.HandshakePayload;

/**
 * Giao diện đồ họa Java Swing phong cách Web3 Pro Dark Dashboard (Slate/Emerald/Amber).
 * Tối ưu hóa độ tương phản cao, phông chữ lớn và chống răng cưa cho môi trường Linux / HiDPI.
 * Tách biệt hoàn toàn với tầng Core và Network: chỉ tương tác thông qua Facade BlockchainNode.
 */
public class BlockchainGui extends JFrame {

    private final BlockchainNode node;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    // UI/UX Pro Max - Design System Tokens (Dark Slate Web3 Theme)
    private static final Color APP_BG = new Color(15, 23, 42);          // Slate 900
    private static final Color HEADER_BG = new Color(9, 13, 24);        // Deep Slate Black
    private static final Color CARD_BG = new Color(30, 41, 59);         // Slate 800 Surface
    private static final Color CARD_BORDER = new Color(51, 65, 85);     // Slate 700 Border
    private static final Color INPUT_BG = new Color(15, 23, 42);        // Slate 900 Input Field
    private static final Color INPUT_BORDER = new Color(71, 85, 105);   // Slate 600
    private static final Color TEXT_MAIN = new Color(248, 250, 252);    // Slate 50 (High Contrast)
    private static final Color TEXT_MUTED = new Color(148, 163, 184);   // Slate 400
    private static final Color TABLE_HEADER_BG = new Color(15, 23, 42); // Slate 900 Header
    private static final Color TABLE_ROW_ALT = new Color(24, 34, 52);   // Zebra row
    private static final Color TABLE_GRID = new Color(51, 65, 85);      // Slate 700 Grid
    private static final Color ACCENT_EMERALD = new Color(16, 185, 129);// Emerald 500
    private static final Color ACCENT_BLUE = new Color(59, 130, 246);   // Blue 500
    private static final Color ACCENT_PURPLE = new Color(168, 85, 247); // Purple 500
    private static final Color ACCENT_AMBER = new Color(245, 158, 11);  // Amber 500
    private static final Color ACCENT_CYAN = new Color(56, 189, 248);   // Sky 400
    private static final Color ACCENT_RED = new Color(239, 68, 68);     // Red 500
    private static final Color TERMINAL_BG = new Color(9, 13, 24);
    private static final Color TERMINAL_FG = new Color(52, 211, 153);   // Mint Green

    // Header labels
    private JLabel lblNodeId;
    private JLabel lblChainHeight;
    private JLabel lblDifficulty;
    private JLabel lblChainwork;
    private JLabel lblPeerCount;
    private JLabel lblMempoolCount;

    // Wallet panel
    private JTextField txtWalletAddress;
    private JLabel lblBalance;
    private JButton btnCopyAddress;
    private JButton btnNewWallet;

    // Mining panel
    private JButton btnMine;
    private JProgressBar progressMining;
    private JLabel lblMiningStatus;

    // Send transaction panel
    private JTextField txtRecipient;
    private JTextField txtAmount;
    private JButton btnSend;

    // Tables & Tabs
    private DefaultTableModel modelBlocks;
    private JTable tableBlocks;
    private JTextArea txtBlockDetails;

    private DefaultTableModel modelMempool;
    private JTable tableMempool;

    private DefaultTableModel modelPeers;
    private JTable tablePeers;

    private JTextArea txtActivityLog;
    private JTabbedPane dataTabs;
    private Timer refreshTimer;

    public BlockchainGui(BlockchainNode node) {
        this.node = node;
        initUI();
        hookLogListener();
        startAutoRefresh();
    }

    private void hookLogListener() {
        node.addLogListener(line -> SwingUtilities.invokeLater(() -> {
            if (txtActivityLog != null) {
                txtActivityLog.append(line + "\n");
                txtActivityLog.setCaretPosition(txtActivityLog.getDocument().getLength());
            }
        }));
    }

    private void initUI() {
        setTitle("My Blockchain Node - [" + node.getNodeId() + ":" + node.getActualPort() + "]");
        setSize(1220, 800);
        setMinimumSize(new Dimension(960, 620));
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(APP_BG);

        setLayout(new BorderLayout(8, 8));

        // 1. Top Panel: Status Header (Sleek Crypto Metric Cards)
        add(createStatusHeaderPanel(), BorderLayout.NORTH);

        // 2. Center Panel: Split Pane (Left: Controls, Right: Data Tabs)
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setDividerLocation(420);
        splitPane.setContinuousLayout(true);
        splitPane.setBackground(APP_BG);
        splitPane.setBorder(null);

        splitPane.setLeftComponent(createControlPanel());
        splitPane.setRightComponent(createDataTabsPanel());

        add(splitPane, BorderLayout.CENTER);
    }

    private JPanel createStatusHeaderPanel() {
        JPanel header = new JPanel(new BorderLayout(14, 0));
        header.setBackground(HEADER_BG);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, CARD_BORDER),
                BorderFactory.createEmptyBorder(12, 18, 12, 18)
        ));

        // Left Branding & Live Badge
        JPanel leftBrand = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        leftBrand.setOpaque(false);

        JLabel lblLogo = new JLabel("⛓️ MY BLOCKCHAIN NODE");
        lblLogo.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        lblLogo.setForeground(TEXT_MAIN);

        JLabel lblLiveBadge = new JLabel(" ● P2P ONLINE ");
        lblLiveBadge.setOpaque(true);
        lblLiveBadge.setBackground(new Color(6, 78, 59));
        lblLiveBadge.setForeground(ACCENT_EMERALD);
        lblLiveBadge.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        lblLiveBadge.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));

        leftBrand.add(lblLogo);
        leftBrand.add(lblLiveBadge);

        // Metrics Grid
        JPanel metricsPanel = new JPanel(new GridLayout(1, 6, 10, 0));
        metricsPanel.setOpaque(false);

        lblNodeId = createMetricValueLabel(node.getNodeId() + ":" + node.getActualPort(), TEXT_MAIN);
        lblChainHeight = createMetricValueLabel(String.valueOf(node.getChainSize()), ACCENT_CYAN);
        lblDifficulty = createMetricValueLabel(String.valueOf(node.getNextDifficulty()), ACCENT_PURPLE);
        lblChainwork = createMetricValueLabel(String.valueOf(Blockchain.calculateChainwork(node.getChain())), ACCENT_AMBER);
        lblPeerCount = createMetricValueLabel(String.valueOf(node.getActivePeers().size()), ACCENT_EMERALD);
        lblMempoolCount = createMetricValueLabel(String.valueOf(node.getMempool().size()), Color.CYAN);

        metricsPanel.add(createMetricCard("NODE & PORT", lblNodeId));
        metricsPanel.add(createMetricCard("CHIỀU CAO", lblChainHeight));
        metricsPanel.add(createMetricCard("ĐỘ KHÓ DAA", lblDifficulty));
        metricsPanel.add(createMetricCard("CHAINWORK", lblChainwork));
        metricsPanel.add(createMetricCard("PEERS KẾT NỐI", lblPeerCount));
        metricsPanel.add(createMetricCard("MEMPOOL CHỜ", lblMempoolCount));

        header.add(leftBrand, BorderLayout.WEST);
        header.add(metricsPanel, BorderLayout.CENTER);

        return header;
    }

    private JLabel createMetricValueLabel(String text, Color fg) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font(Font.MONOSPACED, Font.BOLD, 15));
        lbl.setForeground(fg);
        return lbl;
    }

    private JPanel createMetricCard(String title, JLabel valueLabel) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setOpaque(true);
        card.setBackground(new Color(24, 34, 52));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1, true),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)
        ));

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        titleLbl.setForeground(TEXT_MUTED);

        card.add(titleLbl);
        card.add(Box.createVerticalStrut(4));
        card.add(valueLabel);
        return card;
    }

    private JPanel createControlPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // 1. Wallet Card
        panel.add(createWalletCard());
        panel.add(Box.createVerticalStrut(14));

        // 2. Mining Card
        panel.add(createMiningCard());
        panel.add(Box.createVerticalStrut(14));

        // 3. Transfer Card
        panel.add(createTransferCard());
        panel.add(Box.createVerticalGlue());

        return panel;
    }

    private JPanel createWalletCard() {
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(CARD_BG);
        card.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1, true), "💳 Ví Điện Tử Của Node",
                TitledBorder.LEFT, TitledBorder.TOP, new Font(Font.SANS_SERIF, Font.BOLD, 14), TEXT_MAIN));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Balance Display
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 1;
        JLabel lblBalText = new JLabel("Số dư khả dụng:");
        lblBalText.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        lblBalText.setForeground(TEXT_MUTED);
        card.add(lblBalText, gbc);

        lblBalance = new JLabel(formatBalanceText(
                node.getBalance(node.getActiveWallet().getAddress()),
                node.getMempool().getPendingOutgoing(node.getActiveWallet().getAddress())));
        lblBalance.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
        lblBalance.setForeground(ACCENT_EMERALD);
        gbc.gridx = 1;
        gbc.gridwidth = 2;
        card.add(lblBalance, gbc);

        // Address Display
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.gridwidth = 1;
        JLabel lblAddrText = new JLabel("Địa chỉ ví:");
        lblAddrText.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        lblAddrText.setForeground(TEXT_MUTED);
        card.add(lblAddrText, gbc);

        txtWalletAddress = new JTextField(node.getActiveWallet().getAddress());
        txtWalletAddress.setEditable(false);
        txtWalletAddress.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        txtWalletAddress.setBackground(INPUT_BG);
        txtWalletAddress.setForeground(TEXT_MAIN);
        txtWalletAddress.setCaretColor(Color.WHITE);
        txtWalletAddress.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1, true),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));
        txtWalletAddress.setPreferredSize(new Dimension(0, 34));
        gbc.gridx = 1;
        gbc.gridwidth = 2;
        card.add(txtWalletAddress, gbc);

        // Buttons
        gbc.gridx = 1;
        gbc.gridy = 2;
        gbc.gridwidth = 1;
        btnCopyAddress = new JButton("📋 Copy Địa Chỉ");
        btnCopyAddress.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        btnCopyAddress.setBackground(new Color(51, 65, 85));
        btnCopyAddress.setForeground(TEXT_MAIN);
        btnCopyAddress.setFocusPainted(false);
        btnCopyAddress.setMargin(new Insets(6, 12, 6, 12));
        btnCopyAddress.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnCopyAddress.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                    new StringSelection(txtWalletAddress.getText()), null);
            JOptionPane.showMessageDialog(this, "Đã sao chép địa chỉ ví vào Clipboard!", "Thông báo", JOptionPane.INFORMATION_MESSAGE);
        });
        card.add(btnCopyAddress, gbc);

        gbc.gridx = 2;
        btnNewWallet = new JButton("🔑 Sinh Ví Mới");
        btnNewWallet.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        btnNewWallet.setBackground(new Color(51, 65, 85));
        btnNewWallet.setForeground(TEXT_MAIN);
        btnNewWallet.setFocusPainted(false);
        btnNewWallet.setMargin(new Insets(6, 12, 6, 12));
        btnNewWallet.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnNewWallet.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Bạn có muốn tạo ví mới cho Node không? Ví hiện tại sẽ được thay thế làm ví active.",
                    "Xác nhận tạo ví", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                Wallet newW = node.createNewWallet();
                txtWalletAddress.setText(newW.getAddress());
                refreshData();
                node.log("[WALLET] Đã tạo ví mới: " + newW.getAddress().substring(0, 16) + "...");
            }
        });
        card.add(btnNewWallet, gbc);

        return card;
    }

    private JPanel createMiningCard() {
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(CARD_BG);
        card.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1, true), "⛏️ Đào Khối (Proof of Work)",
                TitledBorder.LEFT, TitledBorder.TOP, new Font(Font.SANS_SERIF, Font.BOLD, 14), TEXT_MAIN));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        btnMine = new JButton("⛏️ BẮT ĐẦU ĐÀO KHỐI (+50 COIN THƯỞNG)");
        btnMine.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        btnMine.setPreferredSize(new Dimension(0, 44));
        btnMine.setBackground(ACCENT_BLUE);
        btnMine.setForeground(Color.WHITE);
        btnMine.setFocusPainted(false);
        btnMine.setCursor(new Cursor(Cursor.HAND_CURSOR));

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        card.add(btnMine, gbc);

        progressMining = new JProgressBar();
        progressMining.setPreferredSize(new Dimension(0, 10));
        progressMining.setForeground(ACCENT_CYAN);
        progressMining.setBackground(INPUT_BG);
        progressMining.setIndeterminate(false);
        progressMining.setVisible(false);
        gbc.gridy = 1;
        card.add(progressMining, gbc);

        lblMiningStatus = new JLabel("Trạng thái: Sẵn sàng đào khối", SwingConstants.CENTER);
        lblMiningStatus.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        lblMiningStatus.setForeground(TEXT_MUTED);
        gbc.gridy = 2;
        card.add(lblMiningStatus, gbc);

        btnMine.addActionListener(e -> executeMining());

        return card;
    }

    private void executeMining() {
        btnMine.setEnabled(false);
        progressMining.setVisible(true);
        progressMining.setIndeterminate(true);
        lblMiningStatus.setText("Đang chạy PoW SHA-256 tìm Nonce...");

        SwingWorker<Block, Void> worker = new SwingWorker<>() {
            @Override
            protected Block doInBackground() {
                return node.mineBlock(10);
            }

            @Override
            protected void done() {
                try {
                    Block block = get();
                    progressMining.setVisible(false);
                    progressMining.setIndeterminate(false);
                    btnMine.setEnabled(true);
                    lblMiningStatus.setText("Trạng thái: Sẵn sàng đào khối");

                    if (block != null) {
                        JOptionPane.showMessageDialog(BlockchainGui.this,
                                "Chúc mừng! Đào thành công Block #" + block.getIndex() + "!\n" +
                                "Hash: " + block.getHash() + "\n" +
                                "Nonce: " + block.getNonce() + "\n" +
                                "Phần thưởng 50 coin đã được cộng vào ví của bạn.",
                                "Khai thác thành công", JOptionPane.INFORMATION_MESSAGE);
                        refreshData();
                    }
                } catch (Exception ex) {
                    progressMining.setVisible(false);
                    btnMine.setEnabled(true);
                    lblMiningStatus.setText("Lỗi khi đào khối: " + ex.getMessage());
                    JOptionPane.showMessageDialog(BlockchainGui.this, "Lỗi đào khối: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        worker.execute();
    }

    private JPanel createTransferCard() {
        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(CARD_BG);
        card.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1, true), "💸 Chuyển Coin & Broadcast Mạng",
                TitledBorder.LEFT, TitledBorder.TOP, new Font(Font.SANS_SERIF, Font.BOLD, 14), TEXT_MAIN));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 8, 6, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0;
        gbc.gridy = 0;
        JLabel lblRec = new JLabel("Địa chỉ nhận:");
        lblRec.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        lblRec.setForeground(TEXT_MUTED);
        card.add(lblRec, gbc);

        txtRecipient = new JTextField();
        txtRecipient.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        txtRecipient.setBackground(INPUT_BG);
        txtRecipient.setForeground(TEXT_MAIN);
        txtRecipient.setCaretColor(Color.WHITE);
        txtRecipient.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(INPUT_BORDER, 1, true),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));
        txtRecipient.setPreferredSize(new Dimension(0, 34));
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        card.add(txtRecipient, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0.0;
        JLabel lblAmt = new JLabel("Số lượng:");
        lblAmt.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        lblAmt.setForeground(TEXT_MUTED);
        card.add(lblAmt, gbc);

        txtAmount = new JTextField();
        txtAmount.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        txtAmount.setBackground(INPUT_BG);
        txtAmount.setForeground(TEXT_MAIN);
        txtAmount.setCaretColor(Color.WHITE);
        txtAmount.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(INPUT_BORDER, 1, true),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));
        txtAmount.setPreferredSize(new Dimension(0, 34));
        gbc.gridx = 1;
        card.add(txtAmount, gbc);

        btnSend = new JButton("🚀 Ký Số & Broadcast Giao Dịch");
        btnSend.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        btnSend.setPreferredSize(new Dimension(0, 44));
        btnSend.setBackground(new Color(13, 148, 136));
        btnSend.setForeground(Color.WHITE);
        btnSend.setFocusPainted(false);
        btnSend.setCursor(new Cursor(Cursor.HAND_CURSOR));

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        card.add(btnSend, gbc);

        btnSend.addActionListener(e -> {
            String recipient = txtRecipient.getText().trim();
            String amountStr = txtAmount.getText().trim();

            if (recipient.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Vui lòng nhập địa chỉ người nhận!", "Lỗi", JOptionPane.ERROR_MESSAGE);
                return;
            }
            long amount;
            try {
                amount = Long.parseLong(amountStr);
                if (amount <= 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Số lượng coin phải là số nguyên dương!", "Lỗi", JOptionPane.ERROR_MESSAGE);
                return;
            }

            try {
                Transaction tx = node.sendTransaction(recipient, amount);
                JOptionPane.showMessageDialog(this,
                        "Đã tạo & ký giao dịch thành công!\nTxID: " + tx.getTxId() + "\nGiao dịch đã được đưa vào Mempool & broadcast.",
                        "Gửi thành công", JOptionPane.INFORMATION_MESSAGE);
                txtRecipient.setText("");
                txtAmount.setText("");
                refreshData();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Không thể chuyển coin: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });

        return card;
    }

    private JTabbedPane createDataTabsPanel() {
        dataTabs = new JTabbedPane();
        dataTabs.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        dataTabs.setBackground(APP_BG);
        dataTabs.setForeground(TEXT_MAIN);

        dataTabs.addTab("📦 Chuỗi Khối (Block Explorer)", createBlockchainExplorerPanel());
        dataTabs.addTab("⏳ Mempool (" + node.getMempool().size() + ")", createMempoolPanel());
        dataTabs.addTab("🌐 Mạng Peers (" + node.getActivePeers().size() + ")", createPeersPanel());
        dataTabs.addTab("💻 Nhật Ký Trực Tiếp (Activity Console)", createActivityLogPanel());

        return dataTabs;
    }

    private JPanel createBlockchainExplorerPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.setBackground(APP_BG);

        String[] columns = {"Index", "Thời gian", "Hash", "Độ khó", "Nonce", "Số TXs"};
        modelBlocks = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tableBlocks = createStyledTable(modelBlocks);
        tableBlocks.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        txtBlockDetails = new JTextArea();
        txtBlockDetails.setEditable(false);
        txtBlockDetails.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        txtBlockDetails.setMargin(new Insets(10, 10, 10, 10));
        txtBlockDetails.setBackground(INPUT_BG);
        txtBlockDetails.setForeground(ACCENT_CYAN);
        txtBlockDetails.setCaretColor(Color.WHITE);

        tableBlocks.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = tableBlocks.getSelectedRow();
                if (row >= 0 && row < node.getChain().size()) {
                    displayBlockDetails(node.getChain().get(row));
                }
            }
        });

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        split.setBackground(APP_BG);
        split.setBorder(null);
        split.setTopComponent(new JScrollPane(tableBlocks));
        split.setBottomComponent(new JScrollPane(txtBlockDetails));
        split.setDividerLocation(260);

        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private void displayBlockDetails(Block b) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== CHI TIẾT BLOCK #").append(b.getIndex()).append(" ===\n");
        sb.append("Hash          : ").append(b.getHash()).append("\n");
        sb.append("Previous Hash : ").append(b.getPreviousHash()).append("\n");
        sb.append("Merkle Root   : ").append(b.getMerkleRoot()).append("\n");
        sb.append("Thời gian     : ").append(dateFormat.format(new Date(b.getTimestamp()))).append("\n");
        sb.append("Độ khó (PoW)  : ").append(b.getDifficulty()).append("\n");
        sb.append("Nonce         : ").append(b.getNonce()).append("\n");
        sb.append("Giao dịch (").append(b.getTransactions().size()).append("):\n");

        List<Transaction> txs = b.getTransactions();
        if (txs.isEmpty()) {
            sb.append("  (Khối không chứa giao dịch nào)\n");
        } else {
            for (int i = 0; i < txs.size(); i++) {
                Transaction tx = txs.get(i);
                String label = tx.isCoinbase() ? "[COINBASE REWARD]" : "[TRANSFER]";
                sb.append(String.format("  %d. %s TxID: %s\n", i + 1, label, tx.getTxId()));
                sb.append(String.format("     Từ       : %s\n", tx.getFrom()));
                sb.append(String.format("     Đến      : %s\n", tx.getTo()));
                sb.append(String.format("     Số coin  : %d\n", tx.getAmount()));
                sb.append(String.format("     Chữ ký   : %s\n", tx.getSignature() != null ? "HỢP LỆ (ECDSA)" : "None (Coinbase)"));
            }
        }
        txtBlockDetails.setText(sb.toString());
        txtBlockDetails.setCaretPosition(0);
    }

    private JPanel createMempoolPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.setBackground(APP_BG);

        String[] columns = {"TxID", "Người gửi", "Người nhận", "Số lượng", "Thời gian"};
        modelMempool = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tableMempool = createStyledTable(modelMempool);
        panel.add(new JScrollPane(tableMempool), BorderLayout.CENTER);

        return panel;
    }

    private JPanel createPeersPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.setBackground(APP_BG);

        String[] columns = {"Node ID", "Địa chỉ Remote", "Chiều cao chuỗi", "Trạng thái", "Lần cuối kết nối"};
        modelPeers = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tablePeers = createStyledTable(modelPeers);
        panel.add(new JScrollPane(tablePeers), BorderLayout.CENTER);

        return panel;
    }

    private JTable createStyledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setBackground(CARD_BG);
        table.setForeground(TEXT_MAIN);
        table.setGridColor(TABLE_GRID);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setRowHeight(30);
        table.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        table.setSelectionBackground(new Color(30, 58, 138));
        table.setSelectionForeground(Color.WHITE);

        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setBackground(TABLE_HEADER_BG);
        table.getTableHeader().setForeground(TEXT_MUTED);
        table.getTableHeader().setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        table.getTableHeader().setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, CARD_BORDER));

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int row, int col) {
                Component c = super.getTableCellRendererComponent(tbl, value, isSelected, hasFocus, row, col);
                if (!isSelected) {
                    c.setBackground(row % 2 == 0 ? CARD_BG : TABLE_ROW_ALT);
                    c.setForeground(TEXT_MAIN);
                }
                setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                return c;
            }
        });

        return table;
    }

    private JPanel createActivityLogPanel() {
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.setBackground(TERMINAL_BG);

        txtActivityLog = new JTextArea();
        txtActivityLog.setEditable(false);
        txtActivityLog.setBackground(TERMINAL_BG);
        txtActivityLog.setForeground(TERMINAL_FG);
        txtActivityLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        txtActivityLog.setMargin(new Insets(10, 10, 10, 10));

        JScrollPane scroll = new JScrollPane(txtActivityLog);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        panel.add(scroll, BorderLayout.CENTER);

        JPanel bottomBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        bottomBar.setBackground(HEADER_BG);

        JButton btnClear = new JButton("Xóa Log");
        btnClear.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        btnClear.setBackground(new Color(51, 65, 85));
        btnClear.setForeground(TEXT_MAIN);
        btnClear.setFocusPainted(false);
        btnClear.setCursor(new Cursor(Cursor.HAND_CURSOR));
        btnClear.addActionListener(e -> txtActivityLog.setText(""));
        bottomBar.add(btnClear);

        panel.add(bottomBar, BorderLayout.SOUTH);
        return panel;
    }

    /**
     * Tự động làm mới dữ liệu giao diện mỗi 1.2 giây.
     */
    private void startAutoRefresh() {
        refreshData();
        refreshTimer = new Timer(1200, e -> refreshData());
        refreshTimer.start();
    }

    private void refreshData() {
        if (!node.isRunning()) {
            if (refreshTimer != null) refreshTimer.stop();
            return;
        }

        // 1. Cập nhật header & số dư
        lblChainHeight.setText(String.valueOf(node.getChainSize()));
        lblDifficulty.setText(String.valueOf(node.getNextDifficulty()));
        lblChainwork.setText(String.valueOf(Blockchain.calculateChainwork(node.getChain())));
        lblPeerCount.setText(String.valueOf(node.getActivePeers().size()));
        lblMempoolCount.setText(String.valueOf(node.getMempool().size()));

        long onChain = node.getBalance(node.getActiveWallet().getAddress());
        long pending = node.getMempool().getPendingOutgoing(node.getActiveWallet().getAddress());
        long available = onChain - pending;
        lblBalance.setText(formatBalanceText(onChain, pending));
        if (available < 0) {
            lblBalance.setForeground(ACCENT_RED);
        } else {
            lblBalance.setForeground(ACCENT_EMERALD);
        }

        // 2. Cập nhật bảng Blocks
        List<Block> chain = node.getChain();
        if (modelBlocks.getRowCount() != chain.size()) {
            int selectedRow = tableBlocks.getSelectedRow();
            modelBlocks.setRowCount(0);
            for (Block b : chain) {
                modelBlocks.addRow(new Object[]{
                        "#" + b.getIndex(),
                        dateFormat.format(new Date(b.getTimestamp())),
                        b.getHash(),
                        b.getDifficulty(),
                        b.getNonce(),
                        b.getTransactions().size()
                });
            }
            if (selectedRow >= 0 && selectedRow < modelBlocks.getRowCount()) {
                tableBlocks.setRowSelectionInterval(selectedRow, selectedRow);
            } else if (modelBlocks.getRowCount() > 0) {
                int lastRow = modelBlocks.getRowCount() - 1;
                tableBlocks.setRowSelectionInterval(lastRow, lastRow);
            }
        }

        // 3. Cập nhật Mempool
        List<Transaction> mempoolTxs = node.getMempool().getAll();
        modelMempool.setRowCount(0);
        for (Transaction tx : mempoolTxs) {
            modelMempool.addRow(new Object[]{
                    tx.getTxId(),
                    tx.getFrom(),
                    tx.getTo(),
                    tx.getAmount(),
                    dateFormat.format(new Date(tx.getTimestamp()))
            });
        }

        // 4. Cập nhật Peers
        Map<String, PeerConnection> peers = node.getActivePeers();
        modelPeers.setRowCount(0);
        for (Map.Entry<String, PeerConnection> entry : peers.entrySet()) {
            HandshakePayload info = entry.getValue().getRemotePeerInfo();
            String heightStr = (info != null && info.chainHeight() >= 0) ? (info.chainHeight() + " blocks") : "Đang sync";
            modelPeers.addRow(new Object[]{
                    entry.getKey(),
                    entry.getValue().getRemoteAddress(),
                    heightStr,
                    entry.getValue().getState(),
                    dateFormat.format(new Date(entry.getValue().getLastSeen()))
            });
        }

        // 5. Cập nhật tiêu đề các tab
        if (dataTabs != null) {
            dataTabs.setTitleAt(0, "📦 Chuỗi Khối (" + chain.size() + ")");
            dataTabs.setTitleAt(1, "⏳ Mempool (" + mempoolTxs.size() + ")");
            dataTabs.setTitleAt(2, "🌐 Mạng Peers (" + peers.size() + ")");
        }
    }

    private static String formatBalanceText(long onChain, long pending) {
        long available = onChain - pending;
        if (pending > 0) {
            return available + " coin (Chờ: " + pending + ")";
        }
        return available + " coin";
    }

    @Override
    public void dispose() {
        if (refreshTimer != null) {
            refreshTimer.stop();
        }
        super.dispose();
    }

    /**
     * Phương thức tiện ích để khởi động GUI trên Event Dispatch Thread (EDT) với Anti-Aliasing bật sẵn.
     */
    public static void launch(BlockchainNode node) {
        System.setProperty("awt.useSystemAAFontSettings", "lcd");
        System.setProperty("swing.aatext", "true");
        SwingUtilities.invokeLater(() -> {
            BlockchainGui gui = new BlockchainGui(node);
            gui.setVisible(true);
        });
    }
}
