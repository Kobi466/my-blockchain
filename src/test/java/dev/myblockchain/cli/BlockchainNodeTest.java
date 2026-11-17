package dev.myblockchain.cli;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import dev.myblockchain.core.Block;
import dev.myblockchain.core.Transaction;
import dev.myblockchain.core.Wallet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlockchainNodeTest {

    @Test
    @DisplayName("BlockchainNode: Khởi động node, đào block và kiểm tra số dư ví")
    void testNodeMiningAndBalance() throws Exception {
        try (BlockchainNode node = new BlockchainNode("test-node-1", 0, 2)) {
            node.start();
            assertTrue(node.isRunning());
            assertEquals(1, node.getChainSize(), "Chuỗi mới khởi tạo phải có Genesis Block");
            assertEquals(0L, node.getBalance(node.getActiveWallet().getAddress()));

            // Đào 1 block để nhận thưởng Coinbase 50 coin
            Block block = node.mineBlock(10);
            assertNotNull(block);
            assertEquals(2, node.getChainSize());
            assertEquals(50L, node.getBalance(node.getActiveWallet().getAddress()));

            // Tạo ví người nhận và gửi 20 coin
            Wallet receiver = new Wallet();
            Transaction tx = node.sendTransaction(receiver.getAddress(), 20L);
            assertNotNull(tx);
            assertEquals(1, node.getMempool().size());

            // Đào block thứ 2 để đóng gói giao dịch
            Block block2 = node.mineBlock(10);
            assertNotNull(block2);
            assertEquals(3, node.getChainSize());
            assertEquals(0, node.getMempool().size(), "Mempool phải rỗng sau khi tx lên chuỗi");

            // Kiểm tra số dư: Người gửi nhận thêm 50 coin thưởng block 2: 50 - 20 + 50 = 80 coin
            assertEquals(80L, node.getBalance(node.getActiveWallet().getAddress()));
            assertEquals(20L, node.getBalance(receiver.getAddress()));
        }
    }

    @Test
    @DisplayName("BlockchainNode: Không cho phép gửi coin vượt quá số dư khả dụng")
    void testNodeSendTransactionInsufficientBalanceThrows() throws Exception {
        try (BlockchainNode node = new BlockchainNode("test-node-2", 0, 2)) {
            node.start();
            Wallet receiver = new Wallet();

            // Chưa có coin nào trong ví
            assertThrows(IllegalStateException.class, () -> node.sendTransaction(receiver.getAddress(), 10L));
        }
    }

    @Test
    @DisplayName("Chống âm coin: Không cho phép gửi dồn nhiều giao dịch vượt quá số dư khả dụng khi có pending txs")
    void testPreventNegativeBalanceWhenMultiplePendingTransactions() throws Exception {
        try (BlockchainNode node = new BlockchainNode("test-solvency-node", 0, 2)) {
            node.start();
            // 1. Đào 1 block để có 50 coin thưởng
            node.mineBlock(10);
            assertEquals(50L, node.getBalance(node.getActiveWallet().getAddress()));
            assertEquals(50L, node.getAvailableBalance(node.getActiveWallet().getAddress()));

            Wallet receiver = new Wallet();

            // 2. Gửi Tx 1 (20 coin) -> thành công, còn khả dụng 30 coin
            node.sendTransaction(receiver.getAddress(), 20L);
            assertEquals(20L, node.getMempool().getPendingOutgoing(node.getActiveWallet().getAddress()));
            assertEquals(30L, node.getAvailableBalance(node.getActiveWallet().getAddress()));

            // 3. Gửi Tx 2 (20 coin) -> thành công, còn khả dụng 10 coin
            node.sendTransaction(receiver.getAddress(), 20L);
            assertEquals(40L, node.getMempool().getPendingOutgoing(node.getActiveWallet().getAddress()));
            assertEquals(10L, node.getAvailableBalance(node.getActiveWallet().getAddress()));

            // 4. Thử gửi Tx 3 (20 coin) -> Phải BỊ TỪ CHỐI vì khả dụng chỉ còn 10 coin!
            IllegalStateException ex = assertThrows(IllegalStateException.class, () ->
                    node.sendTransaction(receiver.getAddress(), 20L)
            );
            assertTrue(ex.getMessage().contains("Số dư khả dụng không đủ"));

            // 5. Gửi Tx 4 đúng 10 coin khả dụng còn lại -> thành công
            node.sendTransaction(receiver.getAddress(), 10L);
            assertEquals(0L, node.getAvailableBalance(node.getActiveWallet().getAddress()));

            // 6. Đào block mới để xác nhận toàn bộ giao dịch vào chuỗi
            node.mineBlock(10);
            assertEquals(0, node.getMempool().size(), "Mempool phải được dọn sạch");
            // Số dư sau khi đào: 50 on-chain cũ - 50 chuyển + 50 phần thưởng đào block mới = 50 coin
            assertEquals(50L, node.getBalance(node.getActiveWallet().getAddress()));
            assertEquals(50L, node.getBalance(receiver.getAddress()));
            assertTrue(node.getBalance(node.getActiveWallet().getAddress()) >= 0, "Số dư tuyệt đối không được âm");
        }
    }

    @Test
    @DisplayName("NodeCli: Chạy REPL giả lập với input stream và kiểm tra output")
    void testNodeCliExecution() throws Exception {
        try (BlockchainNode node = new BlockchainNode("test-cli-node", 0, 2)) {
            node.start();

            String simulatedCommands = String.join("\n",
                    "help",
                    "status",
                    "wallet",
                    "mine 5",
                    "chain 5",
                    "mempool",
                    "peers",
                    "exit"
            ) + "\n";

            ByteArrayInputStream in = new ByteArrayInputStream(simulatedCommands.getBytes(StandardCharsets.UTF_8));
            ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(outBytes, true, StandardCharsets.UTF_8);

            NodeCli cli = new NodeCli(node, in, out);
            cli.run();

            String output = outBytes.toString(StandardCharsets.UTF_8);
            assertTrue(output.contains("DANH SÁCH LỆNH KHẢ DỤNG"));
            assertTrue(output.contains("TRẠNG THÁI NODE"));
            assertTrue(output.contains("THÔNG TIN VÍ HIỆN HÀNH"));
            assertTrue(output.contains("ĐÀO THÀNH CÔNG"));
            assertTrue(output.contains("CHUỖI BLOCKCHAIN"));
            assertTrue(output.contains("Đang tắt node..."));
        }
    }
}
