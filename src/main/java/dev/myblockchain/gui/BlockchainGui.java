package dev.myblockchain.gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigInteger;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollBar;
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
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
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
 * Giao diện đồ họa Java Swing theo hệ thống thiết kế UI/UX Pro Max
 * (Minimalism & Swiss Style — Dark Slate + Trust Gold + Tech Violet).
 *
 * Đặc điểm chính:
 * - Hệ màu chuẩn độ tương phản cao (>= 4.5:1), không dùng emoji mà dùng vector icon vẽ bằng Graphics2D.
 * - Tách toàn bộ truy vấn lõi & mạng sang luồng nền (SwingWorker) để giao diện không bao giờ bị treo khi đào PoW.
 * - Kiểm tra form tức thì ngay dưới ô nhập liệu (inline validation) và thanh thông báo không chặn thao tác (toast).
 * - Tách biệt hoàn toàn với tầng Core và Network: chỉ giao tiếp qua Facade BlockchainNode.
 */
public class BlockchainGui extends JFrame {

    private static final int MAX_LOG_LINES = 500;
    private static final int DEFAULT_MINE_BATCH = 10;

    // UI/UX Pro Max Design System Tokens (Claude Light Theme — Warm Parchment & Terracotta)
    private static final Color APP_BG = new Color(250, 249, 245);        // #FAF9F5 Claude Warm Parchment
    private static final Color HEADER_BG = new Color(255, 255, 255);     // #FFFFFF Warm White
    private static final Color CARD_BG = new Color(255, 255, 255);       // #FFFFFF Elevated Card
    private static final Color CARD_MUTED = new Color(240, 238, 230);    // #F0EEE6 Warm Sand
    private static final Color BORDER_SUBTLE = new Color(229, 226, 217); // #E5E2D9 Warm Stone
    private static final Color BORDER_STRONG = new Color(209, 204, 192); // #D1CCC0 Stone Strong
    private static final Color INPUT_BG = new Color(255, 255, 255);      // #FFFFFF Input
    private static final Color TEXT_PRIMARY = new Color(26, 25, 21);     // #1A1915 Claude Charcoal Ink
    private static final Color TEXT_SECONDARY = new Color(74, 71, 65);   // #4A4741 Warm Charcoal
    private static final Color TEXT_MUTED = new Color(115, 112, 103);    // #737067 Warm Muted Stone

    private static final Color PRIMARY_GOLD = new Color(201, 100, 66);   // #C96442 Claude Terracotta
    private static final Color PRIMARY_GOLD_HOVER = new Color(179, 84, 53); // #B35435 Terracotta Hover
    private static final Color PRIMARY_GOLD_TEXT = new Color(179, 84, 53);  // #B35435 Terracotta Text
    private static final Color ON_PRIMARY = new Color(255, 255, 255);    // #FFFFFF White on Terracotta
    private static final Color ACCENT_VIOLET = new Color(45, 43, 40);    // #2D2B28 Claude Charcoal CTA
    private static final Color ACCENT_VIOLET_HOVER = new Color(26, 25, 21); // #1A1915 Deep Ink Hover
    private static final Color ON_ACCENT = new Color(255, 255, 255);     // #FFFFFF
    private static final Color SUCCESS_EMERALD = new Color(46, 125, 91); // #2E7D5B Warm Sage Green
    private static final Color SUCCESS_BG = new Color(237, 247, 242);    // #EDF7F2 Soft Sage
    private static final Color INFO_SKY = new Color(59, 110, 165);       // #3B6EA5 Editorial Blue
    private static final Color INFO_BG = new Color(240, 245, 250);       // #F0F5FA Soft Blue
    private static final Color WARN_BG = new Color(253, 243, 238);       // #FDF3EE Soft Terracotta
    private static final Color DANGER_RED = new Color(194, 65, 59);      // #C2413B Warm Crimson
    private static final Color DANGER_BG = new Color(253, 242, 242);     // #FDF2F2 Soft Red

    private static final Color TABLE_ROW_ALT = new Color(250, 249, 245); // #FAF9F5 Warm Cream Zebra
    private static final Color TABLE_SELECT_BG = new Color(248, 232, 224); // #F8E8E0 Terracotta Blush
    private static final Color TERMINAL_BG = new Color(244, 242, 234);   // #F4F2EA Warm Paper Console
    private static final Color TERMINAL_FG = new Color(26, 25, 21);      // #1A1915 Crisp Charcoal Mono

    private static final Font FONT_BRAND = new Font(Font.SANS_SERIF, Font.BOLD, 16);
    private static final Font FONT_SECTION = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private static final Font FONT_LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 12);
    private static final Font FONT_BODY = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    private static final Font FONT_SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
    private static final Font FONT_KPI_LABEL = new Font(Font.SANS_SERIF, Font.BOLD, 10);
    private static final Font FONT_KPI_VALUE = new Font(Font.MONOSPACED, Font.BOLD, 15);
    private static final Font FONT_BALANCE = new Font(Font.SANS_SERIF, Font.BOLD, 22);
    private static final Font FONT_MONO = new Font(Font.MONOSPACED, Font.PLAIN, 12);
    private static final Font FONT_MONO_BOLD = new Font(Font.MONOSPACED, Font.BOLD, 12);

    private final BlockchainNode node;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    private final AtomicBoolean refreshInFlight = new AtomicBoolean(false);
    private volatile boolean disposed = false;
    private volatile boolean miningActive = false;

    // Cached snapshot state for smart diffing
    private List<Block> cachedChain = List.of();
    private String lastChainHeadHash = "";
    private int lastChainSize = -1;
    private long lastKnownAvailableBalance = 0L;

    // Header components
    private GuiIcons.AnimatedBrandLogo animatedLogo;
    private JLabel lblLiveBadge;
    private JLabel lblChainHeight;
    private JLabel lblDifficulty;
    private JLabel lblChainwork;
    private JLabel lblPeerCount;
    private JLabel lblMempoolCount;

    // Toast notification banner
    private JPanel toastBanner;
    private JLabel lblToastText;
    private Timer toastHideTimer;

    // Wallet panel
    private JTextField txtWalletAddress;
    private JLabel lblBalance;
    private JLabel lblBalanceMeta;
    private RoundedButton btnCopyAddress;
    private RoundedButton btnNewWallet;

    // Mining panel
    private RoundedButton btnMine;
    private RoundedButton btnVerifyChain;
    private JProgressBar progressMining;
    private JLabel lblMiningStatus;
    private Timer miningElapsedTimer;
    private long miningStartTimeMs;

    // Transfer panel
    private JTextField txtRecipient;
    private JLabel lblRecipientError;
    private JTextField txtAmount;
    private JLabel lblAmountError;
    private RoundedButton btnMaxAmount;
    private RoundedButton btnSend;

    // Data tabs & tables
    private JTabbedPane dataTabs;
    private DefaultTableModel modelBlocks;
    private JTable tableBlocks;
    private JTextArea txtBlockDetails;

    private DefaultTableModel modelMempool;
    private JTable tableMempool;

    private DefaultTableModel modelPeers;
    private JTable tablePeers;
    private JTextField txtPeerHost;
    private JTextField txtPeerPort;
    private RoundedButton btnConnectPeer;

    private JTextArea txtActivityLog;
    private JCheckBox chkAutoScroll;
    private int logLineCount = 0;

    private Timer refreshTimer;

    public BlockchainGui(BlockchainNode node) {
        this.node = node;
        initUI();
        hookLogListener();
        startAutoRefresh();
    }

    private void hookLogListener() {
        node.addLogListener(line -> SwingUtilities.invokeLater(() -> {
            if (disposed || txtActivityLog == null) {
                return;
            }
            txtActivityLog.append(line + "\n");
            logLineCount++;
            if (logLineCount > MAX_LOG_LINES) {
                try {
                    int endOffset = txtActivityLog.getLineEndOffset(logLineCount - MAX_LOG_LINES - 1);
                    txtActivityLog.replaceRange("", 0, endOffset);
                    logLineCount = MAX_LOG_LINES;
                } catch (Exception ignored) {
                    // Safe fallback if document offsets shift
                }
            }
            if (chkAutoScroll == null || chkAutoScroll.isSelected()) {
                txtActivityLog.setCaretPosition(txtActivityLog.getDocument().getLength());
            }
        }));
    }

    private void initUI() {
        setTitle("My Blockchain Node - [" + node.getNodeId() + ":" + node.getActualPort() + "]");
        setIconImage(GuiIcons.brandLogoImage(64));
        setSize(1280, 820);
        setMinimumSize(new Dimension(1024, 660));
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLocationRelativeTo(null);
        getContentPane().setBackground(APP_BG);
        setLayout(new BorderLayout(0, 0));

        // Top wrapper: Header + Toast notification banner
        JPanel topWrapper = new JPanel(new BorderLayout(0, 0));
        topWrapper.setBackground(APP_BG);
        topWrapper.add(createStatusHeaderPanel(), BorderLayout.NORTH);
        topWrapper.add(createToastBanner(), BorderLayout.SOUTH);
        add(topWrapper, BorderLayout.NORTH);

        // Main content: Split Pane (Left Controls + Right Explorer Workspace)
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setDividerLocation(420);
        splitPane.setDividerSize(6);
        splitPane.setContinuousLayout(true);
        splitPane.setBackground(APP_BG);
        splitPane.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));

        JScrollPane leftScroll = createDarkScrollPane(createControlPanel());
        leftScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        leftScroll.setBorder(null);
        leftScroll.getViewport().setBackground(APP_BG);

        splitPane.setLeftComponent(leftScroll);
        splitPane.setRightComponent(createDataTabsPanel());

        add(splitPane, BorderLayout.CENTER);
    }

    // ==================== HEADER & TOAST ====================

    private JPanel createStatusHeaderPanel() {
        JPanel header = new JPanel(new BorderLayout(18, 0));
        header.setBackground(HEADER_BG);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_SUBTLE),
                BorderFactory.createEmptyBorder(12, 18, 12, 18)
        ));

        // Brand + Live Status Pill
        JPanel brandPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 2));
        brandPanel.setOpaque(false);

        animatedLogo = new GuiIcons.AnimatedBrandLogo(38);
        animatedLogo.setToolTipText("My Blockchain Node (xoay 3D khi đào khối hoặc rê chuột)");

        JPanel titleStack = new JPanel();
        titleStack.setLayout(new BoxLayout(titleStack, BoxLayout.Y_AXIS));
        titleStack.setOpaque(false);

        JLabel lblBrand = new JLabel("MY BLOCKCHAIN");
        lblBrand.setFont(FONT_BRAND);
        lblBrand.setForeground(TEXT_PRIMARY);

        JLabel lblNodeSub = new JLabel(node.getNodeId() + "  •  Port " + node.getActualPort());
        lblNodeSub.setFont(FONT_MONO);
        lblNodeSub.setForeground(TEXT_MUTED);

        titleStack.add(lblBrand);
        titleStack.add(lblNodeSub);

        lblLiveBadge = new JLabel("ONLINE", GuiIcons.dot(8, SUCCESS_EMERALD), SwingConstants.LEFT);
        lblLiveBadge.setIconTextGap(6);
        lblLiveBadge.setOpaque(true);
        lblLiveBadge.setBackground(SUCCESS_BG);
        lblLiveBadge.setForeground(SUCCESS_EMERALD);
        lblLiveBadge.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        lblLiveBadge.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(16, 185, 129, 90), 1, true),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)
        ));

        brandPanel.add(animatedLogo);
        brandPanel.add(titleStack);
        brandPanel.add(Box.createHorizontalStrut(4));
        brandPanel.add(lblLiveBadge);

        // 5 Swiss KPI Metric Cards
        JPanel metricsGrid = new JPanel(new GridLayout(1, 5, 10, 0));
        metricsGrid.setOpaque(false);

        lblChainHeight = createKpiValue("0", INFO_SKY);
        lblDifficulty = createKpiValue("0", ACCENT_VIOLET);
        lblChainwork = createKpiValue("0", PRIMARY_GOLD_TEXT);
        lblPeerCount = createKpiValue("0", SUCCESS_EMERALD);
        lblMempoolCount = createKpiValue("0", TEXT_PRIMARY);

        metricsGrid.add(createKpiCard("CHIỀU CAO", lblChainHeight, INFO_SKY));
        metricsGrid.add(createKpiCard("ĐỘ KHÓ DAA", lblDifficulty, ACCENT_VIOLET));
        metricsGrid.add(createKpiCard("CHAINWORK", lblChainwork, PRIMARY_GOLD));
        metricsGrid.add(createKpiCard("PEERS", lblPeerCount, SUCCESS_EMERALD));
        metricsGrid.add(createKpiCard("MEMPOOL", lblMempoolCount, TEXT_SECONDARY));

        header.add(brandPanel, BorderLayout.WEST);
        header.add(metricsGrid, BorderLayout.CENTER);
        return header;
    }

    private JLabel createKpiValue(String text, Color fg) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(FONT_KPI_VALUE);
        lbl.setForeground(fg);
        return lbl;
    }

    private JPanel createKpiCard(String title, JLabel valueLabel, Color accentColor) {
        RoundedPanel card = new RoundedPanel(10, CARD_BG, BORDER_SUBTLE);
        card.setLayout(new BorderLayout(0, 0));

        JPanel topStripe = new JPanel();
        topStripe.setPreferredSize(new Dimension(0, 2));
        topStripe.setBackground(accentColor);
        card.add(topStripe, BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(7, 11, 7, 11));

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(FONT_KPI_LABEL);
        titleLbl.setForeground(TEXT_MUTED);

        body.add(titleLbl);
        body.add(Box.createVerticalStrut(3));
        body.add(valueLabel);

        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private JPanel createToastBanner() {
        toastBanner = new JPanel(new BorderLayout(10, 0));
        toastBanner.setBackground(SUCCESS_BG);
        toastBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, SUCCESS_EMERALD),
                BorderFactory.createEmptyBorder(8, 18, 8, 14)
        ));
        toastBanner.setVisible(false);

        lblToastText = new JLabel("");
        lblToastText.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        lblToastText.setForeground(TEXT_PRIMARY);

        JButton btnDismiss = new JButton("Đóng");
        btnDismiss.setFont(FONT_SMALL);
        btnDismiss.setForeground(TEXT_SECONDARY);
        btnDismiss.setContentAreaFilled(false);
        btnDismiss.setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
        btnDismiss.setFocusPainted(false);
        btnDismiss.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btnDismiss.addActionListener(e -> toastBanner.setVisible(false));

        toastBanner.add(lblToastText, BorderLayout.CENTER);
        toastBanner.add(btnDismiss, BorderLayout.EAST);
        return toastBanner;
    }

    private enum ToastKind { SUCCESS, INFO, ERROR }

    private void showToast(String message, ToastKind kind) {
        if (disposed) {
            return;
        }
        Color bg;
        Color border;
        switch (kind) {
            case ERROR -> {
                bg = DANGER_BG;
                border = DANGER_RED;
            }
            case INFO -> {
                bg = INFO_BG;
                border = INFO_SKY;
            }
            default -> {
                bg = SUCCESS_BG;
                border = SUCCESS_EMERALD;
            }
        }
        toastBanner.setBackground(bg);
        toastBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, border),
                BorderFactory.createEmptyBorder(8, 18, 8, 14)
        ));
        lblToastText.setText(message);
        toastBanner.setVisible(true);

        if (toastHideTimer != null && toastHideTimer.isRunning()) {
            toastHideTimer.stop();
        }
        toastHideTimer = new Timer(4500, e -> toastBanner.setVisible(false));
        toastHideTimer.setRepeats(false);
        toastHideTimer.start();
    }

    // ==================== LEFT CONTROL COLUMN ====================

    private JPanel createControlPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(APP_BG);
        panel.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 10));

        panel.add(createWalletCard());
        panel.add(Box.createVerticalStrut(8));
        panel.add(createMiningCard());
        panel.add(Box.createVerticalStrut(8));
        panel.add(createTransferCard());
        panel.add(Box.createVerticalGlue());

        return panel;
    }

    private JPanel createCardContainer(String title, Icon icon, Color iconAccent) {
        RoundedPanel card = new RoundedPanel(12, CARD_BG, BORDER_SUBTLE);
        card.setLayout(new BorderLayout(0, 7));
        card.setBorder(BorderFactory.createEmptyBorder(10, 14, 11, 14));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_SUBTLE));

        JLabel lblTitle = new JLabel(title, icon, SwingConstants.LEFT);
        lblTitle.setIconTextGap(8);
        lblTitle.setFont(FONT_SECTION);
        lblTitle.setForeground(TEXT_PRIMARY);
        lblTitle.setBorder(BorderFactory.createEmptyBorder(0, 0, 5, 0));
        header.add(lblTitle);

        card.add(header, BorderLayout.NORTH);
        return card;
    }

    private JPanel createWalletCard() {
        JPanel card = createCardContainer("Ví Điện Tử Của Node", GuiIcons.wallet(16, PRIMARY_GOLD), PRIMARY_GOLD);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);

        JLabel lblBalCaption = new JLabel("SỐ DƯ KHẢ DỤNG");
        lblBalCaption.setFont(FONT_KPI_LABEL);
        lblBalCaption.setForeground(TEXT_MUTED);
        lblBalCaption.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblBalance = new JLabel("0 coin");
        lblBalance.setFont(FONT_BALANCE);
        lblBalance.setForeground(SUCCESS_EMERALD);
        lblBalance.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblBalanceMeta = new JLabel("Trên chuỗi: 0 coin  •  Đang chờ: 0 coin");
        lblBalanceMeta.setFont(FONT_SMALL);
        lblBalanceMeta.setForeground(TEXT_MUTED);
        lblBalanceMeta.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel lblAddrCaption = new JLabel("Địa chỉ ví công khai");
        lblAddrCaption.setFont(FONT_LABEL);
        lblAddrCaption.setForeground(TEXT_SECONDARY);
        lblAddrCaption.setAlignmentX(Component.LEFT_ALIGNMENT);

        txtWalletAddress = createStyledTextField(node.getActiveWallet().getAddress(), true);
        txtWalletAddress.setEditable(false);
        txtWalletAddress.setAlignmentX(Component.LEFT_ALIGNMENT);
        txtWalletAddress.setMaximumSize(new Dimension(Integer.MAX_VALUE, 31));

        JPanel btnRow = new JPanel(new GridLayout(1, 2, 8, 0));
        btnRow.setOpaque(false);
        btnRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));

        btnCopyAddress = new RoundedButton("Sao chép địa chỉ", GuiIcons.copy(14, TEXT_PRIMARY),
                CARD_MUTED, BORDER_SUBTLE, TEXT_PRIMARY);
        btnCopyAddress.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(
                    new StringSelection(txtWalletAddress.getText()), null);
            btnCopyAddress.setText("Đã sao chép");
            showToast("Đã sao chép địa chỉ ví vào Clipboard.", ToastKind.INFO);
            Timer resetBtn = new Timer(1800, ev -> btnCopyAddress.setText("Sao chép địa chỉ"));
            resetBtn.setRepeats(false);
            resetBtn.start();
        });

        btnNewWallet = new RoundedButton("Sinh ví mới", GuiIcons.key(14, TEXT_PRIMARY),
                CARD_MUTED, BORDER_SUBTLE, TEXT_PRIMARY);
        btnNewWallet.addActionListener(e -> {
            if (miningActive) {
                showToast("Không thể đổi ví trong lúc đang đào khối.", ToastKind.ERROR);
                return;
            }
            int confirm = JOptionPane.showConfirmDialog(this,
                    "Tạo ví mới sẽ thay thế ví hiện tại và không thể khôi phục khóa cũ.\nBạn có chắc chắn muốn tiếp tục?",
                    "Xác nhận tạo ví mới", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm == JOptionPane.YES_OPTION) {
                Wallet newW = node.createNewWallet();
                txtWalletAddress.setText(newW.getAddress());
                node.log("[WALLET] Đã tạo ví mới: " + newW.getAddress().substring(0, 16) + "...");
                showToast("Đã tạo ví mới thành công.", ToastKind.SUCCESS);
                refreshDataAsync();
            }
        });

        btnRow.add(btnCopyAddress);
        btnRow.add(btnNewWallet);

        body.add(lblBalCaption);
        body.add(Box.createVerticalStrut(1));
        body.add(lblBalance);
        body.add(Box.createVerticalStrut(1));
        body.add(lblBalanceMeta);
        body.add(Box.createVerticalStrut(7));
        body.add(lblAddrCaption);
        body.add(Box.createVerticalStrut(3));
        body.add(txtWalletAddress);
        body.add(Box.createVerticalStrut(7));
        body.add(btnRow);

        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private JPanel createMiningCard() {
        JPanel card = createCardContainer("Khai Thác Khối (Proof of Work)", GuiIcons.mine(16, PRIMARY_GOLD), PRIMARY_GOLD);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);

        btnMine = new RoundedButton(
                "BẮT ĐẦU ĐÀO KHỐI (+" + Blockchain.MINING_REWARD + " COIN)",
                GuiIcons.mine(15, ON_PRIMARY),
                PRIMARY_GOLD, PRIMARY_GOLD_HOVER, ON_PRIMARY);
        btnMine.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        btnMine.setPreferredSize(new Dimension(0, 36));
        btnMine.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        btnMine.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnMine.addActionListener(e -> executeMining());

        progressMining = new JProgressBar();
        progressMining.setPreferredSize(new Dimension(0, 6));
        progressMining.setMaximumSize(new Dimension(Integer.MAX_VALUE, 6));
        progressMining.setForeground(PRIMARY_GOLD);
        progressMining.setBackground(CARD_MUTED);
        progressMining.setBorderPainted(false);
        progressMining.setIndeterminate(false);
        progressMining.setVisible(false);
        progressMining.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblMiningStatus = new JLabel("Sẵn sàng gom tối đa " + DEFAULT_MINE_BATCH + " giao dịch từ Mempool");
        lblMiningStatus.setFont(FONT_SMALL);
        lblMiningStatus.setForeground(TEXT_MUTED);
        lblMiningStatus.setAlignmentX(Component.LEFT_ALIGNMENT);

        btnVerifyChain = new RoundedButton(
                "Kiểm tra toàn vẹn chuỗi",
                GuiIcons.shield(14, SUCCESS_EMERALD),
                CARD_MUTED, BORDER_SUBTLE, TEXT_SECONDARY);
        btnVerifyChain.setPreferredSize(new Dimension(0, 30));
        btnVerifyChain.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        btnVerifyChain.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnVerifyChain.addActionListener(e -> verifyChainIntegrityAsync());

        body.add(btnMine);
        body.add(Box.createVerticalStrut(6));
        body.add(progressMining);
        body.add(Box.createVerticalStrut(4));
        body.add(lblMiningStatus);
        body.add(Box.createVerticalStrut(6));
        body.add(btnVerifyChain);

        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private void executeMining() {
        if (miningActive) {
            return;
        }
        miningActive = true;
        if (animatedLogo != null) {
            animatedLogo.setMining(true);
        }
        btnMine.setEnabled(false);
        btnNewWallet.setEnabled(false);
        btnVerifyChain.setEnabled(false);
        progressMining.setVisible(true);
        progressMining.setIndeterminate(true);
        miningStartTimeMs = System.currentTimeMillis();
        lblMiningStatus.setForeground(PRIMARY_GOLD_TEXT);
        lblMiningStatus.setText("Đang chạy PoW SHA-256 tìm Nonce... (00:00)");

        miningElapsedTimer = new Timer(500, e -> {
            long sec = (System.currentTimeMillis() - miningStartTimeMs) / 1000L;
            lblMiningStatus.setText(String.format("Đang chạy PoW SHA-256 tìm Nonce... (%02d:%02d)", sec / 60, sec % 60));
        });
        miningElapsedTimer.start();

        SwingWorker<Block, Void> worker = new SwingWorker<>() {
            @Override
            protected Block doInBackground() {
                return node.mineBlock(DEFAULT_MINE_BATCH);
            }

            @Override
            protected void done() {
                miningActive = false;
                if (animatedLogo != null) {
                    animatedLogo.setMining(false);
                }
                if (miningElapsedTimer != null) {
                    miningElapsedTimer.stop();
                }
                progressMining.setIndeterminate(false);
                progressMining.setVisible(false);
                btnMine.setEnabled(true);
                btnNewWallet.setEnabled(true);
                btnVerifyChain.setEnabled(true);

                try {
                    Block block = get();
                    lblMiningStatus.setForeground(TEXT_MUTED);
                    lblMiningStatus.setText("Sẵn sàng gom tối đa " + DEFAULT_MINE_BATCH + " giao dịch từ Mempool");
                    if (block != null) {
                        String shortHash = block.getHash().length() > 16
                                ? block.getHash().substring(0, 16) + "..."
                                : block.getHash();
                        showToast("Đào thành công Block #" + block.getIndex() + " (Hash: " + shortHash
                                + " | Nonce: " + block.getNonce() + " | +" + Blockchain.MINING_REWARD + " coin)", ToastKind.SUCCESS);
                        refreshDataAsync();
                    }
                } catch (Exception ex) {
                    Throwable cause = (ex instanceof ExecutionException && ex.getCause() != null) ? ex.getCause() : ex;
                    lblMiningStatus.setForeground(DANGER_RED);
                    lblMiningStatus.setText("Lỗi đào khối: " + cause.getMessage());
                    showToast("Lỗi đào khối: " + cause.getMessage(), ToastKind.ERROR);
                }
            }
        };
        worker.execute();
    }

    private void verifyChainIntegrityAsync() {
        btnVerifyChain.setEnabled(false);
        SwingWorker<Boolean, Void> worker = new SwingWorker<>() {
            @Override
            protected Boolean doInBackground() {
                return node.getBlockchain().isChainValid();
            }

            @Override
            protected void done() {
                btnVerifyChain.setEnabled(true);
                try {
                    boolean valid = get();
                    if (valid) {
                        showToast("Chuỗi khối hoàn toàn hợp lệ (đã xác minh Hash, PoW, Merkle Root và chữ ký ECDSA).", ToastKind.SUCCESS);
                    } else {
                        showToast("CẢNH BÁO: Phát hiện sai lệch dữ liệu trong chuỗi khối!", ToastKind.ERROR);
                    }
                } catch (Exception ex) {
                    showToast("Không thể kiểm tra chuỗi: " + ex.getMessage(), ToastKind.ERROR);
                }
            }
        };
        worker.execute();
    }

    private JPanel createTransferCard() {
        JPanel card = createCardContainer("Chuyển Coin & Phát Tán Mạng", GuiIcons.send(15, ACCENT_VIOLET), ACCENT_VIOLET);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);

        // Recipient field + inline validation
        JLabel lblRec = new JLabel("Địa chỉ người nhận");
        lblRec.setFont(FONT_LABEL);
        lblRec.setForeground(TEXT_SECONDARY);
        lblRec.setAlignmentX(Component.LEFT_ALIGNMENT);

        txtRecipient = createStyledTextField("", true);
        txtRecipient.setToolTipText("Dán địa chỉ ví 64 ký tự hex của người nhận");
        txtRecipient.setAlignmentX(Component.LEFT_ALIGNMENT);
        txtRecipient.setMaximumSize(new Dimension(Integer.MAX_VALUE, 31));

        lblRecipientError = createInlineErrorLabel();

        // Amount field + MAX button + inline validation
        JLabel lblAmt = new JLabel("Số lượng coin");
        lblAmt.setFont(FONT_LABEL);
        lblAmt.setForeground(TEXT_SECONDARY);
        lblAmt.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel amtRow = new JPanel(new BorderLayout(8, 0));
        amtRow.setOpaque(false);
        amtRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        amtRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 31));

        txtAmount = createStyledTextField("", false);
        txtAmount.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        txtAmount.setToolTipText("Nhập số nguyên dương (không vượt quá số dư khả dụng)");

        btnMaxAmount = new RoundedButton("TỐI ĐA", null, CARD_MUTED, BORDER_SUBTLE, PRIMARY_GOLD_TEXT);
        btnMaxAmount.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        btnMaxAmount.setPreferredSize(new Dimension(70, 31));
        btnMaxAmount.addActionListener(e -> {
            if (lastKnownAvailableBalance > 0) {
                txtAmount.setText(String.valueOf(lastKnownAvailableBalance));
                validateAmountField(false);
            } else {
                showToast("Số dư khả dụng hiện bằng 0 coin.", ToastKind.INFO);
            }
        });

        amtRow.add(txtAmount, BorderLayout.CENTER);
        amtRow.add(btnMaxAmount, BorderLayout.EAST);

        lblAmountError = createInlineErrorLabel();

        // Inline validation listeners (on typing & blur)
        DocumentListener recDocListener = simpleDocListener(() -> {
            if (!lblRecipientError.getText().isEmpty()) {
                validateRecipientField(false);
            }
        });
        txtRecipient.getDocument().addDocumentListener(recDocListener);
        txtRecipient.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                if (!txtRecipient.getText().trim().isEmpty()) {
                    validateRecipientField(false);
                }
            }
        });

        DocumentListener amtDocListener = simpleDocListener(() -> {
            if (!lblAmountError.getText().isEmpty()) {
                validateAmountField(false);
            }
        });
        txtAmount.getDocument().addDocumentListener(amtDocListener);
        txtAmount.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                if (!txtAmount.getText().trim().isEmpty()) {
                    validateAmountField(false);
                }
            }
        });

        btnSend = new RoundedButton("Ký Số & Broadcast Giao Dịch", GuiIcons.send(14, ON_ACCENT),
                ACCENT_VIOLET, ACCENT_VIOLET_HOVER, ON_ACCENT);
        btnSend.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        btnSend.setPreferredSize(new Dimension(0, 36));
        btnSend.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        btnSend.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnSend.addActionListener(e -> executeSendTransaction());

        body.add(lblRec);
        body.add(Box.createVerticalStrut(3));
        body.add(txtRecipient);
        body.add(lblRecipientError);
        body.add(Box.createVerticalStrut(7));
        body.add(lblAmt);
        body.add(Box.createVerticalStrut(3));
        body.add(amtRow);
        body.add(lblAmountError);
        body.add(Box.createVerticalStrut(9));
        body.add(btnSend);

        card.add(body, BorderLayout.CENTER);
        return card;
    }

    private boolean validateRecipientField(boolean required) {
        String recipient = txtRecipient.getText().trim();
        if (recipient.isEmpty()) {
            if (required) {
                setFieldError(txtRecipient, lblRecipientError, "Vui lòng nhập địa chỉ ví người nhận.");
                return false;
            }
            clearFieldError(txtRecipient, lblRecipientError);
            return true;
        }
        if (recipient.length() < 16) {
            setFieldError(txtRecipient, lblRecipientError, "Địa chỉ ví quá ngắn (cần tối thiểu 16 ký tự, chuẩn 64 ký tự hex).");
            return false;
        }
        if (recipient.equals(node.getActiveWallet().getAddress())) {
            setFieldError(txtRecipient, lblRecipientError, "Không nên tự chuyển tiền cho chính địa chỉ ví của mình.");
            return false;
        }
        clearFieldError(txtRecipient, lblRecipientError);
        return true;
    }

    private boolean validateAmountField(boolean required) {
        String amountStr = txtAmount.getText().trim();
        if (amountStr.isEmpty()) {
            if (required) {
                setFieldError(txtAmount, lblAmountError, "Vui lòng nhập số lượng coin cần chuyển.");
                return false;
            }
            clearFieldError(txtAmount, lblAmountError);
            return true;
        }
        try {
            long amount = Long.parseLong(amountStr);
            if (amount <= 0) {
                setFieldError(txtAmount, lblAmountError, "Số lượng coin phải là số nguyên dương lớn hơn 0.");
                return false;
            }
            if (amount > lastKnownAvailableBalance) {
                setFieldError(txtAmount, lblAmountError, "Vượt quá số dư khả dụng hiện tại (" + lastKnownAvailableBalance + " coin).");
                return false;
            }
        } catch (NumberFormatException ex) {
            setFieldError(txtAmount, lblAmountError, "Chỉ nhập số nguyên hợp lệ.");
            return false;
        }
        clearFieldError(txtAmount, lblAmountError);
        return true;
    }

    private void executeSendTransaction() {
        boolean recOk = validateRecipientField(true);
        boolean amtOk = validateAmountField(true);
        if (!recOk) {
            txtRecipient.requestFocusInWindow();
            return;
        }
        if (!amtOk) {
            txtAmount.requestFocusInWindow();
            return;
        }

        String recipient = txtRecipient.getText().trim();
        long amount = Long.parseLong(txtAmount.getText().trim());

        btnSend.setEnabled(false);
        btnSend.setText("Đang ký & phát tán...");

        SwingWorker<Transaction, Void> worker = new SwingWorker<>() {
            @Override
            protected Transaction doInBackground() {
                return node.sendTransaction(recipient, amount);
            }

            @Override
            protected void done() {
                btnSend.setEnabled(true);
                btnSend.setText("Ký Số & Broadcast Giao Dịch");
                try {
                    Transaction tx = get();
                    String shortTx = tx.getTxId().length() > 16 ? tx.getTxId().substring(0, 16) + "..." : tx.getTxId();
                    txtRecipient.setText("");
                    txtAmount.setText("");
                    clearFieldError(txtRecipient, lblRecipientError);
                    clearFieldError(txtAmount, lblAmountError);
                    showToast("Đã ký và phát tán giao dịch " + shortTx + " (" + amount + " coin).", ToastKind.SUCCESS);
                    refreshDataAsync();
                } catch (Exception ex) {
                    Throwable cause = (ex instanceof ExecutionException && ex.getCause() != null) ? ex.getCause() : ex;
                    showToast("Không thể chuyển coin: " + cause.getMessage(), ToastKind.ERROR);
                }
            }
        };
        worker.execute();
    }

    // ==================== RIGHT DATA WORKSPACE ====================

    private JTabbedPane createDataTabsPanel() {
        dataTabs = new JTabbedPane();
        dataTabs.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        dataTabs.setBackground(APP_BG);
        dataTabs.setForeground(TEXT_PRIMARY);
        dataTabs.setUI(new DarkTabbedPaneUI());

        dataTabs.addTab("Chuỗi Khối (0)", GuiIcons.blocks(15, INFO_SKY), createBlockchainExplorerPanel());
        dataTabs.addTab("Mempool (0)", GuiIcons.mempool(15, PRIMARY_GOLD_TEXT), createMempoolPanel());
        dataTabs.addTab("Mạng Peers (0)", GuiIcons.peers(15, SUCCESS_EMERALD), createPeersPanel());
        dataTabs.addTab("Nhật Ký Hoạt Động", GuiIcons.terminal(15, TEXT_SECONDARY), createActivityLogPanel());

        return dataTabs;
    }

    private JPanel createBlockchainExplorerPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBackground(APP_BG);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

        String[] columns = {"Khối", "Thời gian", "Mã băm (Hash)", "Độ khó", "Nonce", "Số TX"};
        modelBlocks = createReadOnlyTableModel(columns);
        tableBlocks = createStyledTable(modelBlocks);
        tableBlocks.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tableBlocks.getColumnModel().getColumn(0).setPreferredWidth(64);
        tableBlocks.getColumnModel().getColumn(1).setPreferredWidth(155);
        tableBlocks.getColumnModel().getColumn(2).setPreferredWidth(280);
        tableBlocks.getColumnModel().getColumn(3).setPreferredWidth(68);
        tableBlocks.getColumnModel().getColumn(4).setPreferredWidth(95);
        tableBlocks.getColumnModel().getColumn(5).setPreferredWidth(64);

        txtBlockDetails = new JTextArea();
        txtBlockDetails.setEditable(false);
        txtBlockDetails.setFont(FONT_MONO);
        txtBlockDetails.setMargin(new Insets(12, 14, 12, 14));
        txtBlockDetails.setBackground(TERMINAL_BG);
        txtBlockDetails.setForeground(TEXT_SECONDARY);
        txtBlockDetails.setCaretColor(TEXT_PRIMARY);
        txtBlockDetails.setText("Chọn một khối ở bảng trên để xem thông tin chi tiết và trạng thái xác thực chữ ký.");

        tableBlocks.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = tableBlocks.getSelectedRow();
                if (row >= 0 && row < cachedChain.size()) {
                    displayBlockDetails(cachedChain.get(row));
                }
            }
        });

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        split.setBackground(APP_BG);
        split.setBorder(null);
        split.setDividerSize(6);
        split.setTopComponent(createDarkScrollPane(tableBlocks));
        split.setBottomComponent(createDarkScrollPane(txtBlockDetails));
        split.setDividerLocation(310);

        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private void displayBlockDetails(Block b) {
        StringBuilder sb = new StringBuilder();
        sb.append("CHI TIẾT KHỐI #").append(b.getIndex()).append("\n");
        sb.append("────────────────────────────────────────────────────────────────────\n");
        sb.append("Hash          : ").append(b.getHash()).append("\n");
        sb.append("Previous Hash : ").append(b.getPreviousHash()).append("\n");
        sb.append("Merkle Root   : ").append(b.getMerkleRoot() != null ? b.getMerkleRoot() : "(Trống)").append("\n");
        sb.append("Thời gian     : ").append(dateFormat.format(new Date(b.getTimestamp()))).append("\n");
        sb.append("Độ khó (PoW)  : ").append(b.getDifficulty()).append("   |   Nonce: ").append(b.getNonce()).append("\n");
        sb.append("Danh sách giao dịch (").append(b.getTransactions().size()).append("):\n");

        List<Transaction> txs = b.getTransactions();
        if (txs.isEmpty()) {
            sb.append("  (Khối gốc không chứa giao dịch)\n");
        } else {
            for (int i = 0; i < txs.size(); i++) {
                Transaction tx = txs.get(i);
                String typeTag = tx.isCoinbase() ? "[COINBASE]" : "[TRANSFER]";
                String sigStatus;
                if (tx.isCoinbase()) {
                    sigStatus = "Phần thưởng hệ thống (Coinbase)";
                } else {
                    sigStatus = tx.isSignatureValid() ? "HỢP LỆ (Đã xác minh ECDSA)" : "KHÔNG HỢP LỆ (Chữ ký sai)";
                }
                sb.append(String.format("\n  %d. %s  TxID: %s\n", i + 1, typeTag, tx.getTxId()));
                sb.append(String.format("     Từ      : %s\n", tx.getFrom()));
                sb.append(String.format("     Đến     : %s\n", tx.getTo()));
                sb.append(String.format("     Số coin : %d coin\n", tx.getAmount()));
                sb.append(String.format("     Chữ ký  : %s\n", sigStatus));
            }
        }
        txtBlockDetails.setText(sb.toString());
        txtBlockDetails.setCaretPosition(0);
    }

    private JPanel createMempoolPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBackground(APP_BG);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

        String[] columns = {"TxID", "Người gửi", "Người nhận", "Số lượng", "Thời gian"};
        modelMempool = createReadOnlyTableModel(columns);
        tableMempool = createStyledTable(modelMempool);
        panel.add(createDarkScrollPane(tableMempool), BorderLayout.CENTER);
        return panel;
    }

    private JPanel createPeersPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(APP_BG);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

        // Manual Connect Peer Toolbar
        RoundedPanel connectBar = new RoundedPanel(10, CARD_BG, BORDER_SUBTLE);
        connectBar.setLayout(new FlowLayout(FlowLayout.LEFT, 10, 8));

        JLabel lblAdd = new JLabel("Kết nối Peer thủ công:");
        lblAdd.setFont(FONT_LABEL);
        lblAdd.setForeground(TEXT_SECONDARY);

        txtPeerHost = createStyledTextField("127.0.0.1", true);
        txtPeerHost.setPreferredSize(new Dimension(160, 32));

        JLabel lblPort = new JLabel("Cổng:");
        lblPort.setFont(FONT_LABEL);
        lblPort.setForeground(TEXT_MUTED);

        txtPeerPort = createStyledTextField("8000", true);
        txtPeerPort.setPreferredSize(new Dimension(80, 32));

        btnConnectPeer = new RoundedButton("Kết nối", GuiIcons.plug(14, ON_PRIMARY),
                PRIMARY_GOLD, PRIMARY_GOLD_HOVER, ON_PRIMARY);
        btnConnectPeer.setPreferredSize(new Dimension(108, 32));
        btnConnectPeer.addActionListener(e -> executeConnectPeer());

        connectBar.add(lblAdd);
        connectBar.add(txtPeerHost);
        connectBar.add(lblPort);
        connectBar.add(txtPeerPort);
        connectBar.add(btnConnectPeer);

        String[] columns = {"Node ID", "Địa chỉ Remote", "Chiều cao chuỗi", "Trạng thái", "Hoạt động gần nhất"};
        modelPeers = createReadOnlyTableModel(columns);
        tablePeers = createStyledTable(modelPeers);

        panel.add(connectBar, BorderLayout.NORTH);
        panel.add(createDarkScrollPane(tablePeers), BorderLayout.CENTER);
        return panel;
    }

    private void executeConnectPeer() {
        String host = txtPeerHost.getText().trim();
        String portStr = txtPeerPort.getText().trim();
        if (host.isEmpty()) {
            showToast("Vui lòng nhập địa chỉ IP/Host của peer.", ToastKind.ERROR);
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portStr);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            showToast("Cổng kết nối phải nằm trong khoảng 1 – 65535.", ToastKind.ERROR);
            return;
        }

        btnConnectPeer.setEnabled(false);
        btnConnectPeer.setText("Đang nối...");
        SwingWorker<Void, Void> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() throws Exception {
                node.connectPeer(host, port);
                return null;
            }

            @Override
            protected void done() {
                btnConnectPeer.setEnabled(true);
                btnConnectPeer.setText("Kết nối");
                try {
                    get();
                    showToast("Đã gửi yêu cầu bắt tay tới " + host + ":" + port + ".", ToastKind.SUCCESS);
                    refreshDataAsync();
                } catch (Exception ex) {
                    Throwable cause = (ex instanceof ExecutionException && ex.getCause() != null) ? ex.getCause() : ex;
                    showToast("Kết nối tới " + host + ":" + port + " thất bại: " + cause.getMessage(), ToastKind.ERROR);
                }
            }
        };
        worker.execute();
    }

    private JPanel createActivityLogPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 0));
        panel.setBackground(TERMINAL_BG);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

        txtActivityLog = new JTextArea();
        txtActivityLog.setEditable(false);
        txtActivityLog.setBackground(TERMINAL_BG);
        txtActivityLog.setForeground(TERMINAL_FG);
        txtActivityLog.setFont(FONT_MONO);
        txtActivityLog.setMargin(new Insets(12, 14, 12, 14));

        JPanel bottomBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 8));
        bottomBar.setBackground(HEADER_BG);
        bottomBar.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, BORDER_SUBTLE));

        chkAutoScroll = new JCheckBox("Tự cuộn xuống cuối", true);
        chkAutoScroll.setOpaque(false);
        chkAutoScroll.setForeground(TEXT_SECONDARY);
        chkAutoScroll.setFont(FONT_SMALL);
        chkAutoScroll.setFocusPainted(false);
        chkAutoScroll.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        RoundedButton btnClear = new RoundedButton("Xóa nhật ký", null, CARD_MUTED, BORDER_STRONG, TEXT_PRIMARY);
        btnClear.setPreferredSize(new Dimension(112, 30));
        btnClear.addActionListener(e -> {
            txtActivityLog.setText("");
            logLineCount = 0;
        });

        bottomBar.add(chkAutoScroll);
        bottomBar.add(btnClear);

        panel.add(createDarkScrollPane(txtActivityLog), BorderLayout.CENTER);
        panel.add(bottomBar, BorderLayout.SOUTH);
        return panel;
    }

    // ==================== NON-BLOCKING AUTO REFRESH ====================

    private record NodeSnapshot(
            boolean running,
            int chainSize,
            int nextDifficulty,
            BigInteger chainwork,
            long onChainBalance,
            long pendingOutgoing,
            List<Block> chain,
            List<Transaction> mempoolTxs,
            Map<String, PeerRow> peers
    ) {}

    private record PeerRow(String nodeId, String remoteAddress, String heightText, String state, long lastSeen) {}

    private void startAutoRefresh() {
        refreshDataAsync();
        refreshTimer = new Timer(1200, e -> refreshDataAsync());
        refreshTimer.start();
    }

    /**
     * Lấy bản chụp trạng thái trên luồng nền để không bao giờ chặn Swing EDT khi Blockchain đang bận đào PoW.
     */
    private void refreshDataAsync() {
        if (disposed || !refreshInFlight.compareAndSet(false, true)) {
            return;
        }
        SwingWorker<NodeSnapshot, Void> worker = new SwingWorker<>() {
            @Override
            protected NodeSnapshot doInBackground() {
                boolean running = node.isRunning();
                List<Block> chain = new ArrayList<>(node.getChain());
                int chainSize = chain.size();
                int nextDiff = node.getNextDifficulty();
                BigInteger chainwork = Blockchain.calculateChainwork(chain);

                String addr = node.getActiveWallet().getAddress();
                long onChain = node.getBalance(addr);
                long pending = node.getPendingOutgoing(addr);

                List<Transaction> mempoolTxs = new ArrayList<>(node.getMempool().getAll());
                Map<String, PeerRow> peerRows = new LinkedHashMap<>();
                for (Map.Entry<String, PeerConnection> entry : node.getActivePeers().entrySet()) {
                    PeerConnection conn = entry.getValue();
                    HandshakePayload info = conn.getRemotePeerInfo();
                    String heightStr = (info != null && info.chainHeight() >= 0)
                            ? (info.chainHeight() + " khối")
                            : "Đang đồng bộ";
                    peerRows.put(entry.getKey(), new PeerRow(
                            entry.getKey(),
                            conn.getRemoteAddress(),
                            heightStr,
                            String.valueOf(conn.getState()),
                            conn.getLastSeen()
                    ));
                }
                return new NodeSnapshot(running, chainSize, nextDiff, chainwork, onChain, pending, chain, mempoolTxs, peerRows);
            }

            @Override
            protected void done() {
                try {
                    if (!disposed) {
                        applySnapshot(get());
                    }
                } catch (Exception ignored) {
                    // Tránh ngắt vòng lặp refresh nếu node đang tắt
                } finally {
                    refreshInFlight.set(false);
                }
            }
        };
        worker.execute();
    }

    private void applySnapshot(NodeSnapshot snap) {
        updateLiveBadge(snap.running(), snap.peers().size());

        // 1. KPI cards
        lblChainHeight.setText(String.valueOf(snap.chainSize()));
        lblDifficulty.setText(String.valueOf(snap.nextDifficulty()));
        lblChainwork.setText(formatCompactNumber(snap.chainwork()));
        lblChainwork.setToolTipText("Tổng chainwork: " + snap.chainwork());
        lblPeerCount.setText(String.valueOf(snap.peers().size()));
        lblMempoolCount.setText(String.valueOf(snap.mempoolTxs().size()));

        // 2. Wallet balance
        long available = Math.max(0L, snap.onChainBalance() - snap.pendingOutgoing());
        lastKnownAvailableBalance = available;
        lblBalance.setText(available + " coin");
        lblBalance.setForeground(available > 0 ? SUCCESS_EMERALD : TEXT_PRIMARY);
        lblBalanceMeta.setText("Trên chuỗi: " + snap.onChainBalance() + " coin  •  Đang chờ: " + snap.pendingOutgoing() + " coin");

        // 3. Blocks table (phát hiện cả trường hợp fork đổi nhánh cùng chiều cao)
        String headHash = snap.chain().isEmpty() ? "" : snap.chain().get(snap.chain().size() - 1).getHash();
        if (snap.chainSize() != lastChainSize || !headHash.equals(lastChainHeadHash)) {
            cachedChain = snap.chain();
            lastChainSize = snap.chainSize();
            lastChainHeadHash = headHash;

            int selectedRow = tableBlocks.getSelectedRow();
            modelBlocks.setRowCount(0);
            for (Block b : cachedChain) {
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
                displayBlockDetails(cachedChain.get(selectedRow));
            } else if (modelBlocks.getRowCount() > 0) {
                int lastRow = modelBlocks.getRowCount() - 1;
                tableBlocks.setRowSelectionInterval(lastRow, lastRow);
                displayBlockDetails(cachedChain.get(lastRow));
            }
        }

        // 4. Mempool table (giữ nguyên dòng đang chọn theo TxID)
        String selectedTxId = getSelectedKey(tableMempool, 0);
        modelMempool.setRowCount(0);
        int restoreMempoolRow = -1;
        for (int i = 0; i < snap.mempoolTxs().size(); i++) {
            Transaction tx = snap.mempoolTxs().get(i);
            modelMempool.addRow(new Object[]{
                    tx.getTxId(),
                    tx.getFrom(),
                    tx.getTo(),
                    tx.getAmount() + " coin",
                    dateFormat.format(new Date(tx.getTimestamp()))
            });
            if (tx.getTxId().equals(selectedTxId)) {
                restoreMempoolRow = i;
            }
        }
        if (restoreMempoolRow >= 0) {
            tableMempool.setRowSelectionInterval(restoreMempoolRow, restoreMempoolRow);
        }

        // 5. Peers table (giữ nguyên dòng đang chọn theo Node ID)
        String selectedPeerId = getSelectedKey(tablePeers, 0);
        modelPeers.setRowCount(0);
        int restorePeerRow = -1;
        int idx = 0;
        for (PeerRow p : snap.peers().values()) {
            modelPeers.addRow(new Object[]{
                    p.nodeId(),
                    p.remoteAddress(),
                    p.heightText(),
                    p.state(),
                    dateFormat.format(new Date(p.lastSeen()))
            });
            if (p.nodeId().equals(selectedPeerId)) {
                restorePeerRow = idx;
            }
            idx++;
        }
        if (restorePeerRow >= 0) {
            tablePeers.setRowSelectionInterval(restorePeerRow, restorePeerRow);
        }

        // 6. Tab counts
        if (dataTabs != null) {
            dataTabs.setTitleAt(0, "Chuỗi Khối (" + snap.chainSize() + ")");
            dataTabs.setTitleAt(1, "Mempool (" + snap.mempoolTxs().size() + ")");
            dataTabs.setTitleAt(2, "Mạng Peers (" + snap.peers().size() + ")");
        }

        if (!snap.running() && refreshTimer != null) {
            refreshTimer.stop();
        }
    }

    private void updateLiveBadge(boolean running, int peerCount) {
        if (!running) {
            lblLiveBadge.setText("OFFLINE");
            lblLiveBadge.setIcon(GuiIcons.dot(8, DANGER_RED));
            lblLiveBadge.setBackground(DANGER_BG);
            lblLiveBadge.setForeground(DANGER_RED);
        } else if (peerCount == 0) {
            lblLiveBadge.setText("CHỜ PEERS");
            lblLiveBadge.setIcon(GuiIcons.dot(8, PRIMARY_GOLD_TEXT));
            lblLiveBadge.setBackground(WARN_BG);
            lblLiveBadge.setForeground(PRIMARY_GOLD_TEXT);
        } else {
            lblLiveBadge.setText("ONLINE • " + peerCount + " PEERS");
            lblLiveBadge.setIcon(GuiIcons.dot(8, SUCCESS_EMERALD));
            lblLiveBadge.setBackground(SUCCESS_BG);
            lblLiveBadge.setForeground(SUCCESS_EMERALD);
        }
    }

    private static String getSelectedKey(JTable table, int col) {
        int row = table.getSelectedRow();
        if (row >= 0 && row < table.getRowCount()) {
            Object v = table.getValueAt(row, col);
            return v != null ? v.toString() : null;
        }
        return null;
    }

    private static String formatCompactNumber(BigInteger value) {
        if (value == null) return "0";
        String s = value.toString();
        if (s.length() <= 7) return s;
        if (s.length() <= 10) return String.format("%.1fM", value.doubleValue() / 1_000_000.0);
        if (s.length() <= 13) return String.format("%.1fB", value.doubleValue() / 1_000_000_000.0);
        return String.format("%.2e", value.doubleValue());
    }

    // ==================== STYLED SWING PRIMITIVES ====================

    private DefaultTableModel createReadOnlyTableModel(String[] columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private JTable createStyledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setBackground(CARD_BG);
        table.setForeground(TEXT_PRIMARY);
        table.setGridColor(BORDER_SUBTLE);
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setRowHeight(32);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFont(FONT_BODY);
        table.setSelectionBackground(TABLE_SELECT_BG);
        table.setSelectionForeground(TEXT_PRIMARY);
        table.setFillsViewportHeight(true);

        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setBackground(HEADER_BG);
        table.getTableHeader().setForeground(TEXT_MUTED);
        table.getTableHeader().setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        table.getTableHeader().setPreferredSize(new Dimension(0, 34));
        table.getTableHeader().setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_SUBTLE));

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object value, boolean isSelected, boolean hasFocus, int row, int col) {
                Component c = super.getTableCellRendererComponent(tbl, value, isSelected, hasFocus, row, col);
                if (!isSelected) {
                    c.setBackground(row % 2 == 0 ? CARD_BG : TABLE_ROW_ALT);
                    c.setForeground(TEXT_PRIMARY);
                }
                setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                if (value != null && value.toString().length() >= 32) {
                    c.setFont(FONT_MONO);
                } else {
                    c.setFont(FONT_BODY);
                }
                return c;
            }
        });
        return table;
    }

    private JTextField createStyledTextField(String initialText, boolean monospace) {
        JTextField field = new JTextField(initialText);
        field.setFont(monospace ? FONT_MONO : FONT_BODY);
        field.setBackground(INPUT_BG);
        field.setForeground(TEXT_PRIMARY);
        field.setCaretColor(PRIMARY_GOLD);
        field.setBorder(createInputBorder(BORDER_STRONG));
        field.setPreferredSize(new Dimension(0, 31));
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                if (field.isEditable()) {
                    field.setBorder(createInputBorder(PRIMARY_GOLD));
                }
            }

            @Override
            public void focusLost(FocusEvent e) {
                if (field.isEditable()) {
                    field.setBorder(createInputBorder(BORDER_STRONG));
                }
            }
        });
        return field;
    }

    private static Border createInputBorder(Color borderColor) {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(borderColor, 1, true),
                BorderFactory.createEmptyBorder(4, 9, 4, 9)
        );
    }

    private JLabel createInlineErrorLabel() {
        JLabel lbl = new JLabel("");
        lbl.setFont(FONT_SMALL);
        lbl.setForeground(DANGER_RED);
        lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        lbl.setBorder(BorderFactory.createEmptyBorder(2, 2, 0, 0));
        lbl.setVisible(false);
        return lbl;
    }

    private void setFieldError(JTextField field, JLabel errorLabel, String message) {
        field.setBorder(createInputBorder(DANGER_RED));
        errorLabel.setText(message);
        errorLabel.setVisible(true);
    }

    private void clearFieldError(JTextField field, JLabel errorLabel) {
        field.setBorder(createInputBorder(field.hasFocus() ? PRIMARY_GOLD : BORDER_STRONG));
        errorLabel.setText("");
        errorLabel.setVisible(false);
    }

    private static DocumentListener simpleDocListener(Runnable onChange) {
        return new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { onChange.run(); }
            @Override public void removeUpdate(DocumentEvent e) { onChange.run(); }
            @Override public void changedUpdate(DocumentEvent e) { onChange.run(); }
        };
    }

    private JScrollPane createDarkScrollPane(Component view) {
        JScrollPane scroll = new JScrollPane(view);
        scroll.setBackground(APP_BG);
        scroll.getViewport().setBackground(view.getBackground());
        scroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE, 1));
        styleScrollBar(scroll.getVerticalScrollBar());
        styleScrollBar(scroll.getHorizontalScrollBar());
        return scroll;
    }

    private void styleScrollBar(JScrollBar bar) {
        bar.setPreferredSize(new Dimension(10, 10));
        bar.setBackground(APP_BG);
        bar.setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                thumbColor = BORDER_STRONG;
                trackColor = HEADER_BG;
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return zeroButton();
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return zeroButton();
            }

            private JButton zeroButton() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                return b;
            }
        });
    }

    private static final class RoundedPanel extends JPanel {
        private final int radius;
        private final Color fillColor;
        private final Color borderColor;

        RoundedPanel(int radius, Color fillColor, Color borderColor) {
            this.radius = radius;
            this.fillColor = fillColor;
            this.borderColor = borderColor;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(fillColor);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
                if (borderColor != null) {
                    g2.setColor(borderColor);
                    g2.setStroke(new BasicStroke(1f));
                    g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
                }
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    private static final class RoundedButton extends JButton {
        private final Color normalBg;
        private final Color hoverBg;
        private boolean hovered = false;

        RoundedButton(String text, Icon icon, Color normalBg, Color hoverBg, Color fg) {
            super(text, icon);
            this.normalBg = normalBg;
            this.hoverBg = hoverBg;
            setForeground(fg);
            setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            setIconTextGap(8);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(6, 12, 6, 12));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hovered = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color bg = !isEnabled()
                        ? new Color(normalBg.getRed(), normalBg.getGreen(), normalBg.getBlue(), 95)
                        : (hovered ? hoverBg : normalBg);
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                if (isFocusOwner()) {
                    g2.setColor(PRIMARY_GOLD);
                    g2.setStroke(new BasicStroke(1.8f));
                    g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
                }
            } finally {
                g2.dispose();
            }
            super.paintComponent(g);
        }
    }

    private final class DarkTabbedPaneUI extends BasicTabbedPaneUI {
        @Override
        protected void installDefaults() {
            super.installDefaults();
            tabAreaInsets = new Insets(4, 4, 0, 4);
            tabInsets = new Insets(9, 14, 9, 14);
            contentBorderInsets = new Insets(0, 0, 0, 0);
        }

        @Override
        protected void paintTabBackground(Graphics g, int tabPlacement, int tabIndex, int x, int y, int w, int h, boolean isSelected) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isSelected ? CARD_BG : CARD_MUTED);
                g2.fillRoundRect(x + 2, y + 2, w - 4, h - 2, 8, 8);
                if (isSelected) {
                    g2.setColor(PRIMARY_GOLD);
                    g2.fillRect(x + 8, y + h - 3, w - 16, 3);
                }
            } finally {
                g2.dispose();
            }
        }

        @Override
        protected void paintTabBorder(Graphics g, int tabPlacement, int tabIndex, int x, int y, int w, int h, boolean isSelected) {
            // Borderless Swiss tab bar with gold active indicator
        }

        @Override
        protected void paintContentBorder(Graphics g, int tabPlacement, int selectedIndex) {
            g.setColor(BORDER_SUBTLE);
            g.drawLine(0, calculateTabAreaHeight(tabPlacement, runCount, maxTabHeight), tabPane.getWidth(),
                    calculateTabAreaHeight(tabPlacement, runCount, maxTabHeight));
        }

        @Override
        protected void paintFocusIndicator(Graphics g, int tabPlacement, java.awt.Rectangle[] rects, int tabIndex,
                                           java.awt.Rectangle iconRect, java.awt.Rectangle textRect, boolean isSelected) {
            // Handled cleanly by active gold underline
        }
    }

    @Override
    public void dispose() {
        disposed = true;
        if (refreshTimer != null) {
            refreshTimer.stop();
        }
        if (toastHideTimer != null) {
            toastHideTimer.stop();
        }
        if (miningElapsedTimer != null) {
            miningElapsedTimer.stop();
        }
        if (animatedLogo != null) {
            animatedLogo.stop();
        }
        if (node != null) {
            node.close();
        }
        super.dispose();
    }

    /**
     * Khởi động giao diện trên Event Dispatch Thread (EDT) với khử răng cưa chữ bật sẵn.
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
