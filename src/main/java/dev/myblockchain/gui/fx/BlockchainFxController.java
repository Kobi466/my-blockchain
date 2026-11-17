package dev.myblockchain.gui.fx;

import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.util.Duration;

import dev.myblockchain.cli.BlockchainNode;
import dev.myblockchain.core.Block;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.core.Wallet;
import dev.myblockchain.network.connection.PeerConnection;
import dev.myblockchain.network.message.payload.HandshakePayload;

/**
 * Controller cho giao diện đồ họa JavaFX (Light Web3 Dashboard).
 * Tách biệt hoàn toàn tầng View (FXML) và Model/Network (BlockchainNode).
 * Thiết kế theo chuẩn UI/UX Pro Max: Thread-safe, không block FX thread, phản hồi tức thời.
 */
public class BlockchainFxController implements Initializable {

    private BlockchainNode node;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    private Timeline refreshTimeline;

    // Header KPI
    @FXML private Label lblNodeId;
    @FXML private Label lblPort;
    @FXML private Label lblHeight;
    @FXML private Label lblDifficulty;
    @FXML private Label lblChainwork;
    @FXML private Label lblPeers;
    @FXML private Label lblMempool;

    // Wallet Card
    @FXML private Label lblBalance;
    @FXML private Label lblPending;
    @FXML private TextField txtAddress;
    @FXML private Button btnCopy;

    // Mining Card
    @FXML private Spinner<Integer> spnBatchSize;
    @FXML private Button btnMine;
    @FXML private ProgressBar progressMining;
    @FXML private Label lblMiningStatus;

    // Transfer Card
    @FXML private TextField txtReceiver;
    @FXML private TextField txtAmount;
    @FXML private Button btnSend;

    // Tab Pane & Blockchain Explorer
    @FXML private TabPane tabPaneMain;
    @FXML private TableView<Block> tblBlocks;
    @FXML private TableColumn<Block, Integer> colIndex;
    @FXML private TableColumn<Block, String> colTimestamp;
    @FXML private TableColumn<Block, Integer> colTxCount;
    @FXML private TableColumn<Block, Long> colNonce;
    @FXML private TableColumn<Block, Integer> colDiff;
    @FXML private TableColumn<Block, String> colHash;
    @FXML private TableColumn<Block, String> colPrevHash;
    @FXML private TextArea txtBlockDetails;

    // Mempool
    @FXML private TableView<Transaction> tblMempool;
    @FXML private TableColumn<Transaction, String> colTxId;
    @FXML private TableColumn<Transaction, String> colSender;
    @FXML private TableColumn<Transaction, String> colReceiver;
    @FXML private TableColumn<Transaction, Long> colAmount;
    @FXML private TableColumn<Transaction, String> colTxTimestamp;

    // Peers
    @FXML private TableView<PeerRowModel> tblPeers;
    @FXML private TableColumn<PeerRowModel, String> colPeerAddress;
    @FXML private TableColumn<PeerRowModel, String> colPeerNodeId;
    @FXML private TableColumn<PeerRowModel, String> colPeerHeight;
    @FXML private TableColumn<PeerRowModel, String> colPeerState;
    @FXML private TextField txtPeerHost;
    @FXML private TextField txtPeerPort;

    // Logs & Status
    @FXML private TextArea txtLogs;
    @FXML private Label lblStatus;
    @FXML private Label lblLastUpdated;

    // Observable data lists
    private final ObservableList<Block> blockList = FXCollections.observableArrayList();
    private final ObservableList<Transaction> mempoolList = FXCollections.observableArrayList();
    private final ObservableList<PeerRowModel> peerList = FXCollections.observableArrayList();

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        initTableColumns();
        initControls();
    }

    private void initTableColumns() {
        // Blockchain Table
        colIndex.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getIndex()).asObject());
        colTimestamp.setCellValueFactory(d -> new SimpleStringProperty(formatTimestamp(d.getValue().getTimestamp())));
        colTxCount.setCellValueFactory(d -> new SimpleIntegerProperty(
                d.getValue().getTransactions() != null ? d.getValue().getTransactions().size() : 0).asObject());
        colNonce.setCellValueFactory(d -> new SimpleLongProperty(d.getValue().getNonce()).asObject());
        colDiff.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getDifficulty()).asObject());
        colHash.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getHash()));
        colPrevHash.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPreviousHash()));

        colHash.getStyleClass().add("mono-cell");
        colPrevHash.getStyleClass().add("mono-cell");
        tblBlocks.setItems(blockList);

        // Block Inspector selection
        tblBlocks.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            inspectBlock(newVal);
        });

        // Mempool Table
        colTxId.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getTxId()));
        colSender.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFrom()));
        colReceiver.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getTo()));
        colAmount.setCellValueFactory(d -> new SimpleLongProperty(d.getValue().getAmount()).asObject());
        colTxTimestamp.setCellValueFactory(d -> new SimpleStringProperty(formatTimestamp(d.getValue().getTimestamp())));

        colTxId.getStyleClass().add("mono-cell");
        colSender.getStyleClass().add("mono-cell");
        colReceiver.getStyleClass().add("mono-cell");
        tblMempool.setItems(mempoolList);

        // Peer Table
        colPeerAddress.setCellValueFactory(d -> d.getValue().addressProperty());
        colPeerNodeId.setCellValueFactory(d -> d.getValue().nodeIdProperty());
        colPeerHeight.setCellValueFactory(d -> d.getValue().heightProperty());
        colPeerState.setCellValueFactory(d -> d.getValue().stateProperty());
        tblPeers.setItems(peerList);
    }

    private void initControls() {
        spnBatchSize.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 100, 10));
    }

    /**
     * Khởi tạo dữ liệu từ BlockchainNode Facade và thiết lập các bộ lắng nghe sự kiện
     */
    public void initData(BlockchainNode node) {
        this.node = node;

        // Lắng nghe log thời gian thực
        node.addLogListener(line -> {
            Platform.runLater(() -> {
                if (txtLogs != null) {
                    txtLogs.appendText(line + "\n");
                }
            });
        });

        // Nạp dữ liệu ban đầu
        refreshData();

        // Thiết lập bộ hẹn giờ làm mới dữ liệu định kỳ (mỗi 2.0 giây)
        refreshTimeline = new Timeline(new KeyFrame(Duration.seconds(2.0), e -> refreshData()));
        refreshTimeline.setCycleCount(Timeline.INDEFINITE);
        refreshTimeline.play();
    }

    /**
     * Cập nhật toàn bộ các chỉ số và bảng dữ liệu lên giao diện (luôn an toàn trên FX Thread)
     */
    @FXML
    public void handleRefreshData() {
        refreshData();
    }

    private void refreshData() {
        if (node == null) return;

        Platform.runLater(() -> {
            try {
                // Header KPI
                lblNodeId.setText(node.getNodeId());
                lblPort.setText(String.valueOf(node.getActualPort()));
                int chainSize = node.getChainSize();
                lblHeight.setText(chainSize + " blocks");
                lblDifficulty.setText(String.valueOf(node.getNextDifficulty()));
                lblChainwork.setText(String.valueOf(dev.myblockchain.core.Blockchain.calculateChainwork(node.getChain())));

                int activePeers = node.getActivePeers().size();
                lblPeers.setText(activePeers + " online");

                int mempoolCount = node.getMempool().size();
                lblMempool.setText(mempoolCount + " txs");

                // Wallet Card
                Wallet wallet = node.getActiveWallet();
                if (wallet != null) {
                    txtAddress.setText(wallet.getAddress());
                    long balance = node.getBalance(wallet.getAddress());
                    long available = node.getAvailableBalance(wallet.getAddress());
                    long pending = node.getPendingOutgoing(wallet.getAddress());

                    lblBalance.setText(String.valueOf(available));
                    lblPending.setText("Đang chờ xác nhận: " + pending + " coin | Tổng sổ cái: " + balance + " coin");
                }

                // Blockchain Table
                List<Block> currentChain = node.getChain();
                if (currentChain.size() != blockList.size()) {
                    blockList.setAll(currentChain);
                    if (tblBlocks.getSelectionModel().getSelectedItem() == null && !blockList.isEmpty()) {
                        tblBlocks.getSelectionModel().selectLast();
                    }
                }

                // Mempool Table
                List<Transaction> pendingTxs = node.getMempool().getAll();
                mempoolList.setAll(pendingTxs);

                // Peer Table
                List<PeerRowModel> peerRows = new ArrayList<>();
                for (Map.Entry<String, PeerConnection> entry : node.getActivePeers().entrySet()) {
                    PeerConnection conn = entry.getValue();
                    String address = conn.getRemoteAddress();
                    String pNodeId = "unknown";
                    int pHeight = 0;
                    HandshakePayload info = conn.getRemotePeerInfo();
                    if (info != null) {
                        pNodeId = info.nodeId();
                        pHeight = info.chainHeight();
                    }
                    peerRows.add(new PeerRowModel(address, pNodeId, pHeight + " blocks", conn.getState().name()));
                }
                peerList.setAll(peerRows);

                lblLastUpdated.setText("Cập nhật gần nhất: " + dateFormat.format(new Date()));

            } catch (Exception ex) {
                // Tránh throw lỗi ra ngoài vòng lặp timeline
            }
        });
    }

    private void inspectBlock(Block block) {
        if (block == null) {
            txtBlockDetails.setText("");
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("======================================================================\n");
        sb.append(String.format("KHỐI SỐ #%d | HASH: %s\n", block.getIndex(), block.getHash()));
        sb.append("======================================================================\n");
        sb.append("Thời gian tạo     : ").append(formatTimestamp(block.getTimestamp())).append("\n");
        sb.append("Mã Hash khối trước: ").append(block.getPreviousHash()).append("\n");
        sb.append("Merkle Root       : ").append(block.getMerkleRoot()).append("\n");
        sb.append("Độ khó PoW        : ").append(block.getDifficulty()).append("\n");
        sb.append("Nonce tìm được    : ").append(block.getNonce()).append("\n");
        sb.append("Số lượng giao dịch: ").append(block.getTransactions().size()).append("\n\n");

        sb.append("--- DANH SÁCH GIAO DỊCH TRONG KHỐI ---\n");
        for (int i = 0; i < block.getTransactions().size(); i++) {
            Transaction tx = block.getTransactions().get(i);
            String label = tx.isCoinbase() ? "[COINBASE]" : "[TRANSFER]";
            sb.append(String.format("[%d] %s TxID: %s\n", i + 1, label, tx.getTxId()));
            sb.append(String.format("    Từ   : %s\n", tx.getFrom()));
            sb.append(String.format("    Đến  : %s\n", tx.getTo()));
            sb.append(String.format("    Số coin: %d | Ký lúc: %s\n", tx.getAmount(), formatTimestamp(tx.getTimestamp())));
        }
        txtBlockDetails.setText(sb.toString());
    }

    @FXML
    public void handleNewWallet() {
        if (node == null) return;
        Wallet wallet = node.createNewWallet();
        refreshData();
        showInfoAlert("Tạo Ví Mới", "Tạo ví thành công!\nĐịa chỉ công khai: " + wallet.getAddress());
    }

    @FXML
    public void handleCopyAddress() {
        String addr = txtAddress.getText();
        if (addr != null && !addr.isBlank()) {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            ClipboardContent content = new ClipboardContent();
            content.putString(addr);
            clipboard.setContent(content);
            btnCopy.setText("✓ Đã copy");
            Timeline reset = new Timeline(new KeyFrame(Duration.seconds(2), e -> btnCopy.setText("Copy")));
            reset.play();
        }
    }

    @FXML
    public void handleMineBlock() {
        if (node == null) return;

        int batchSize = spnBatchSize.getValue();
        btnMine.setDisable(true);
        progressMining.setVisible(true);
        progressMining.setProgress(-1.0); // Indeterminate animated bar
        lblMiningStatus.setText("Trạng thái: Đang tính toán Proof of Work...");

        Task<Block> miningTask = new Task<>() {
            @Override
            protected Block call() throws Exception {
                return node.mineBlock(batchSize);
            }
        };

        miningTask.setOnSucceeded(e -> {
            Block block = miningTask.getValue();
            btnMine.setDisable(false);
            progressMining.setVisible(false);
            lblMiningStatus.setText("Trạng thái: Đào thành công Block #" + block.getIndex() + "!");
            refreshData();
            showInfoAlert("Đào Khối Thành Công",
                    String.format("Chúc mừng! Bạn đã giải mã thành công Block #%d\nNonce: %d\nHash: %s\nPhần thưởng 50 Coin đã được cộng vào ví!",
                            block.getIndex(), block.getNonce(), block.getHash()));
        });

        miningTask.setOnFailed(e -> {
            btnMine.setDisable(false);
            progressMining.setVisible(false);
            lblMiningStatus.setText("Trạng thái: Đào khối thất bại");
            Throwable err = miningTask.getException();
            showErrorAlert("Lỗi Đào Khối", "Không thể đào khối mới: " + (err != null ? err.getMessage() : "Lỗi không xác định"));
        });

        new Thread(miningTask, "miner-thread-fx").start();
    }

    @FXML
    public void handleSendTx() {
        if (node == null) return;

        String receiver = txtReceiver.getText();
        String amountStr = txtAmount.getText();

        if (receiver == null || receiver.trim().isEmpty()) {
            showErrorAlert("Lỗi Dữ Liệu", "Vui lòng nhập địa chỉ ví người nhận!");
            return;
        }

        long amount;
        try {
            amount = Long.parseLong(amountStr.trim());
            if (amount <= 0) {
                showErrorAlert("Lỗi Số Lượng", "Số lượng coin chuyển phải lớn hơn 0!");
                return;
            }
        } catch (NumberFormatException e) {
            showErrorAlert("Lỗi Định Dạng", "Số lượng coin phải là số nguyên dương hợp lệ!");
            return;
        }

        try {
            Transaction tx = node.sendTransaction(receiver.trim(), amount);
            txtReceiver.clear();
            txtAmount.clear();
            refreshData();
            showInfoAlert("Gửi Giao Dịch Thành Công",
                    String.format("Giao dịch đã được ký và gửi vào Mempool!\nTxID: %s\nSố lượng: %d COIN",
                            tx.getTxId(), tx.getAmount()));
        } catch (Exception e) {
            showErrorAlert("Giao Dịch Thất Bại", e.getMessage());
        }
    }

    @FXML
    public void handleConnectPeer() {
        if (node == null) return;

        String host = txtPeerHost.getText();
        String portStr = txtPeerPort.getText();

        if (host == null || host.trim().isEmpty() || portStr == null || portStr.trim().isEmpty()) {
            showErrorAlert("Lỗi Kết Nối", "Vui lòng nhập đầy đủ Host và Port của Peer!");
            return;
        }

        try {
            int port = Integer.parseInt(portStr.trim());
            node.connectPeer(host.trim(), port);
            txtPeerHost.clear();
            txtPeerPort.clear();
            refreshData();
            showInfoAlert("Đã Gửi Lời Mời Kết Nối", "Đang bắt tay (Handshake) với peer: " + host + ":" + port);
        } catch (NumberFormatException e) {
            showErrorAlert("Lỗi Cổng", "Port phải là số nguyên hợp lệ (ví dụ: 8000)!");
        } catch (Exception e) {
            showErrorAlert("Kết Nối Thất Bại", "Không thể kết nối tới peer: " + e.getMessage());
        }
    }

    @FXML
    public void handleClearLogs() {
        if (txtLogs != null) {
            txtLogs.clear();
        }
    }

    public void shutdown() {
        if (refreshTimeline != null) {
            refreshTimeline.stop();
        }
    }

    private String formatTimestamp(long timestamp) {
        return dateFormat.format(new Date(timestamp));
    }

    private void showInfoAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showErrorAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    /**
     * Model dòng cho bảng danh sách Peer
     */
    public static class PeerRowModel {
        private final SimpleStringProperty address;
        private final SimpleStringProperty nodeId;
        private final SimpleStringProperty height;
        private final SimpleStringProperty state;

        public PeerRowModel(String address, String nodeId, String height, String state) {
            this.address = new SimpleStringProperty(address);
            this.nodeId = new SimpleStringProperty(nodeId);
            this.height = new SimpleStringProperty(height);
            this.state = new SimpleStringProperty(state);
        }

        public SimpleStringProperty addressProperty() { return address; }
        public SimpleStringProperty nodeIdProperty() { return nodeId; }
        public SimpleStringProperty heightProperty() { return height; }
        public SimpleStringProperty stateProperty() { return state; }
    }
}
