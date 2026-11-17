package dev.myblockchain.gui;

import java.awt.GraphicsEnvironment;

import dev.myblockchain.cli.BlockchainNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlockchainGuiTest {

    @Test
    @DisplayName("BlockchainGui: Khởi tạo đối tượng GUI và kiểm tra không ném ngoại lệ khi có môi trường đồ họa")
    void testGuiInitialization() throws Exception {
        try (BlockchainNode node = new BlockchainNode("gui-test-node", 0, 2)) {
            node.start();

            if (!GraphicsEnvironment.isHeadless()) {
                BlockchainGui gui = new BlockchainGui(node);
                assertNotNull(gui);
                assertEquals("My Blockchain Node - [" + node.getNodeId() + ":" + node.getActualPort() + "]", gui.getTitle());
                gui.dispose();
            } else {
                System.out.println("Bỏ qua hiển thị cửa sổ vì môi trường CI/Sandbox đang chạy chế độ Headless (không có DISPLAY)");
                assertNotNull(node);
            }
        }
    }
}
