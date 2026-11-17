package dev.myblockchain.cli;

import java.io.InputStream;
import java.io.PrintStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Blockchain;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.core.Wallet;
import dev.myblockchain.network.connection.PeerConnection;

/**
 * Giao diện dòng lệnh tương tác (REPL Terminal) độc lập hoàn toàn với tầng Core và Network.
 * Nhận input từ người dùng, tương tác qua BlockchainNode facade và xuất kết quả ra màn hình.
 */
public class NodeCli {

    private final BlockchainNode node;
    private final Scanner scanner;
    private final PrintStream out;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    public NodeCli(BlockchainNode node) {
        this(node, System.in, System.out);
    }

    public NodeCli(BlockchainNode node, InputStream in, PrintStream out) {
        this.node = node;
        this.scanner = new Scanner(in);
        this.out = out;
    }

    public void run() {
        printBanner();
        printHelp();

        while (node.isRunning()) {
            out.print("\nmy-blockchain [" + node.getNodeId() + ":" + node.getActualPort() + "]> ");
            out.flush();

            if (!scanner.hasNextLine()) {
                break;
            }
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) {
                continue;
            }

            String[] parts = line.split("\\s+");
            String command = parts[0].toLowerCase();

            try {
                switch (command) {
                    case "help" -> printHelp();
                    case "status" -> handleStatus();
                    case "wallet" -> handleWallet();
                    case "new-wallet" -> handleNewWallet();
                    case "balance" -> handleBalance(parts);
                    case "send" -> handleSend(parts);
                    case "mine" -> handleMine(parts);
                    case "mempool" -> handleMempool();
                    case "peers" -> handlePeers();
                    case "connect" -> handleConnect(parts);
                    case "chain" -> handleChain(parts);
                    case "block" -> handleBlock(parts);
                    case "exit", "quit" -> {
                        out.println("Đang tắt node...");
                        node.close();
                        return;
                    }
                    default -> out.println("Lệnh không hợp lệ: '" + command + "'. Gõ 'help' để xem danh sách lệnh.");
                }
            } catch (Exception e) {
                out.println("[LỖI] " + e.getMessage());
            }
        }
    }

    private void printBanner() {
        out.println("======================================================================");
        out.println("   __  __         ____  _            _        _           _       ");
        out.println("  |  \\/  |_   _  | __ )| | ___   ___| | _____| |__   __ _(_)_ __  ");
        out.println("  | |\\/| | | | | |  _ \\| |/ _ \\ / __| |/ / __| '_ \\ / _` | | '_ \\ ");
        out.println("  | |  | | |_| | | |_) | | (_) | (__|   < (__| | | | (_| | | | | |");
        out.println("  |_|  |_|\\__, | |____/|_|\\___/ \\___|_|\\_\\___|_| |_|\\__,_|_|_| |_|");
        out.println("          |___/                                                   ");
        out.println("======================================================================");
        out.println(" Node ID     : " + node.getNodeId());
        out.println(" P2P Port    : " + node.getActualPort());
        out.println(" Active Ví   : " + node.getActiveWallet().getAddress());
        out.println(" Chiều cao   : " + node.getChainSize() + " blocks");
        out.println("======================================================================");
    }

    private void printHelp() {
        out.println("\nDANH SÁCH LỆNH KHẢ DỤNG:");
        out.println("  status                 - Xem trạng thái tổng thể của Node");
        out.println("  wallet                 - Xem địa chỉ và public key của ví hiện tại");
        out.println("  new-wallet             - Tạo ví mới và đặt làm ví hiện tại");
        out.println("  balance [address]      - Kiểm tra số dư (mặc định là ví hiện tại)");
        out.println("  send <address> <coin>  - Chuyển coin và broadcast ra toàn mạng");
        out.println("  mine [batchSize]       - Đào khối mới nhận 50 coin thưởng & gom Mempool");
        out.println("  mempool                - Xem danh sách giao dịch đang chờ xử lý");
        out.println("  peers                  - Xem danh sách các Node ngang hàng đang kết nối");
        out.println("  connect <host> <port>  - Kết nối P2P tới một Node khác");
        out.println("  chain [limit]          - Xem tóm tắt danh sách các khối trên chuỗi");
        out.println("  block <index>          - Xem thông tin chi tiết một khối cụ thể");
        out.println("  help                   - Hiển thị hướng dẫn này");
        out.println("  exit / quit            - Thoát chương trình");
    }

    private void handleStatus() {
        Wallet w = node.getActiveWallet();
        long onChain = node.getBalance(w.getAddress());
        long pending = node.getPendingOutgoing(w.getAddress());
        long available = node.getAvailableBalance(w.getAddress());
        var chainwork = Blockchain.calculateChainwork(node.getChain());

        out.println("\n--- TRẠNG THÁI NODE ---");
        out.println("Node ID        : " + node.getNodeId());
        out.println("P2P Port       : " + node.getActualPort());
        out.println("Chiều cao chuỗi: " + node.getChainSize() + " blocks");
        out.println("Độ khó tiếp    : " + node.getNextDifficulty());
        out.println("Tổng Chainwork : " + chainwork);
        out.println("Peers kết nối  : " + node.getActivePeers().size());
        out.println("Mempool size   : " + node.getMempool().size() + " txs");
        out.println("Ví hiện hành   : " + w.getAddress());
        out.println("Số dư chuỗi    : " + onChain + " coin");
        out.println("Đang chờ xuất  : " + pending + " coin");
        out.println("Số dư khả dụng : " + available + " coin");
    }

    private void handleWallet() {
        Wallet w = node.getActiveWallet();
        long onChain = node.getBalance(w.getAddress());
        long pending = node.getPendingOutgoing(w.getAddress());
        long available = node.getAvailableBalance(w.getAddress());
        out.println("\n--- THÔNG TIN VÍ HIỆN HÀNH ---");
        out.println("Địa chỉ ví     : " + w.getAddress());
        out.println("Số dư chuỗi    : " + onChain + " coin");
        out.println("Đang chờ xuất  : " + pending + " coin");
        out.println("Số dư khả dụng : " + available + " coin");
        out.println("Public Key     : " + w.getPublicKeyHex());
    }

    private void handleNewWallet() {
        Wallet newWallet = node.createNewWallet();
        out.println("\n[THÀNH CÔNG] Đã sinh ví mới và đặt làm ví hiện tại:");
        out.println("  Địa chỉ: " + newWallet.getAddress());
        out.println("  Public Key: " + newWallet.getPublicKeyHex());
    }

    private void handleBalance(String[] parts) {
        String address = parts.length > 1 ? parts[1] : node.getActiveWallet().getAddress();
        long onChain = node.getBalance(address);
        long pending = node.getPendingOutgoing(address);
        long available = node.getAvailableBalance(address);
        out.println("Địa chỉ ví     : " + address);
        out.println("Số dư chuỗi    : " + onChain + " coin");
        out.println("Đang chờ xuất  : " + pending + " coin");
        out.println("Số dư khả dụng : " + available + " coin");
    }

    private void handleSend(String[] parts) {
        if (parts.length < 3) {
            out.println("Cú pháp: send <địa_chỉ_nhận> <số_lượng>");
            return;
        }
        String to = parts[1];
        long amount;
        try {
            amount = Long.parseLong(parts[2]);
        } catch (NumberFormatException e) {
            out.println("Số lượng coin phải là số nguyên dương hợp lệ.");
            return;
        }

        Transaction tx = node.sendTransaction(to, amount);
        out.println("\n[THÀNH CÔNG] Đã tạo và phát tán giao dịch:");
        out.println("  TxID      : " + tx.getTxId());
        out.println("  Người gửi : " + tx.getFrom());
        out.println("  Người nhận: " + tx.getTo());
        out.println("  Số lượng  : " + tx.getAmount() + " coin");
        out.println("  Trạng thái: Đã đưa vào Mempool & broadcast tới các peer");
    }

    private void handleMine(String[] parts) {
        int maxBatchSize = 10;
        if (parts.length > 1) {
            try {
                maxBatchSize = Integer.parseInt(parts[1]);
            } catch (NumberFormatException ignored) {}
        }

        out.println("Đang đào khối mới với miner: " + node.getActiveWallet().getAddress() + "...");
        long startTime = System.currentTimeMillis();
        Block block = node.mineBlock(maxBatchSize);
        long elapsed = System.currentTimeMillis() - startTime;

        out.println("\n[ĐÀO THÀNH CÔNG] Block #" + block.getIndex() + " đã được tạo (" + elapsed + " ms):");
        out.println("  Hash        : " + block.getHash());
        out.println("  PreviousHash: " + block.getPreviousHash());
        out.println("  Độ khó      : " + block.getDifficulty());
        out.println("  Nonce       : " + block.getNonce());
        out.println("  Số giao dịch: " + block.getTransactions().size() + " (bao gồm Coinbase 50 coin)");
        out.println("  Số dư mới   : " + node.getBalance(node.getActiveWallet().getAddress()) + " coin");
    }

    private void handleMempool() {
        List<Transaction> txs = node.getMempool().getAll();
        out.println("\n--- HÀNG ĐỢI MEMPOOL (" + txs.size() + " giao dịch) ---");
        if (txs.isEmpty()) {
            out.println("(Không có giao dịch nào đang chờ)");
            return;
        }
        for (int i = 0; i < txs.size(); i++) {
            Transaction tx = txs.get(i);
            out.printf("[%d] TxID: %s | Từ: %s | Đến: %s | Tiền: %d coin\n",
                    i + 1, tx.getTxId().substring(0, 16) + "...",
                    tx.getFrom().substring(0, 12) + "...",
                    tx.getTo().substring(0, 12) + "...",
                    tx.getAmount());
        }
    }

    private void handlePeers() {
        Map<String, PeerConnection> peers = node.getActivePeers();
        out.println("\n--- CÁC PEER ĐANG KẾT NỐI (" + peers.size() + " nodes) ---");
        if (peers.isEmpty()) {
            out.println("(Chưa kết nối với peer nào)");
            return;
        }
        for (Map.Entry<String, PeerConnection> entry : peers.entrySet()) {
            PeerConnection conn = entry.getValue();
            out.printf("  • Node ID: %-15s | Địa chỉ: %-21s | Trạng thái: %s\n",
                    entry.getKey(), conn.getRemoteAddress(), conn.getState());
        }
    }

    private void handleConnect(String[] parts) {
        if (parts.length < 3) {
            out.println("Cú pháp: connect <host> <port>");
            return;
        }
        String host = parts[1];
        int port;
        try {
            port = Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            out.println("Cổng port phải là số nguyên hợp lệ.");
            return;
        }

        out.println("Đang kết nối tới " + host + ":" + port + "...");
        try {
            node.connectPeer(host, port);
            out.println("[THÀNH CÔNG] Đã gửi thông điệp Handshake kết nối tới " + host + ":" + port);
        } catch (Exception e) {
            out.println("[THẤT BẠI] Không thể kết nối: " + e.getMessage());
        }
    }

    private void handleChain(String[] parts) {
        List<Block> chain = node.getChain();
        int limit = chain.size();
        if (parts.length > 1) {
            try {
                limit = Math.min(limit, Integer.parseInt(parts[1]));
            } catch (NumberFormatException ignored) {}
        }

        out.println("\n--- CHUỖI BLOCKCHAIN (Tổng: " + chain.size() + " blocks) ---");
        out.printf("%-6s | %-19s | %-20s | %-4s | %-4s | %-16s\n", "Index", "Thời gian", "Hash (rút gọn)", "Diff", "Txs", "Merkle Root");
        out.println("-----------------------------------------------------------------------------------");

        int startIndex = Math.max(0, chain.size() - limit);
        for (int i = startIndex; i < chain.size(); i++) {
            Block b = chain.get(i);
            String time = dateFormat.format(new Date(b.getTimestamp()));
            String shortHash = b.getHash().substring(0, 18) + "...";
            String root = b.getMerkleRoot() != null ? (b.getMerkleRoot().substring(0, 14) + "...") : "null";
            out.printf("#%-5d | %-19s | %-20s | %-4d | %-4d | %-16s\n",
                    b.getIndex(), time, shortHash, b.getDifficulty(), b.getTransactions().size(), root);
        }
    }

    private void handleBlock(String[] parts) {
        if (parts.length < 2) {
            out.println("Cú pháp: block <chỉ_số_index>");
            return;
        }
        int index;
        try {
            index = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            out.println("Chỉ số block phải là số nguyên.");
            return;
        }

        List<Block> chain = node.getChain();
        if (index < 0 || index >= chain.size()) {
            out.println("Chỉ số block không tồn tại. Chuỗi hiện có từ index 0 đến " + (chain.size() - 1));
            return;
        }

        Block b = chain.get(index);
        out.println("\n--- CHI TIẾT BLOCK #" + b.getIndex() + " ---");
        out.println("Hash         : " + b.getHash());
        out.println("Previous Hash: " + b.getPreviousHash());
        out.println("Merkle Root  : " + b.getMerkleRoot());
        out.println("Thời gian    : " + dateFormat.format(new Date(b.getTimestamp())) + " (" + b.getTimestamp() + ")");
        out.println("Độ khó (PoW) : " + b.getDifficulty());
        out.println("Nonce        : " + b.getNonce());
        out.println("Số giao dịch : " + b.getTransactions().size());

        List<Transaction> txs = b.getTransactions();
        for (int i = 0; i < txs.size(); i++) {
            Transaction tx = txs.get(i);
            String label = tx.isCoinbase() ? "[COINBASE REWARD]" : "[TRANSFER]";
            out.printf("  %d. %s TxID: %s\n", i + 1, label, tx.getTxId());
            out.printf("     Từ: %s -> Đến: %s | Số coin: %d\n", tx.getFrom(), tx.getTo(), tx.getAmount());
        }
    }
}
