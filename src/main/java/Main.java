import dev.myblockchain.cli.BlockchainNode;
import dev.myblockchain.cli.NodeCli;
import dev.myblockchain.gui.BlockchainGui;
import dev.myblockchain.gui.fx.BlockchainFxApp;

public class Main {
    public static void main(String[] args) {
        int port = 8000;
        String nodeId = null;
        int difficulty = 2; // Độ khó mặc định thân thiện (2 số 0 đầu) để đào PoW nhanh trên GUI/CLI
        String seedPeer = null;
        boolean useGui = false;
        boolean useSwing = false;
        boolean isBootstrap = false;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.startsWith("--port=")) {
                port = Integer.parseInt(arg.substring(7));
            } else if (arg.equals("--port") || arg.equals("-p")) {
                if (i + 1 < args.length) port = Integer.parseInt(args[++i]);
            } else if (arg.startsWith("--node-id=")) {
                nodeId = arg.substring(10);
            } else if (arg.startsWith("--id=")) {
                nodeId = arg.substring(5);
            } else if (arg.equals("--node-id") || arg.equals("-id")) {
                if (i + 1 < args.length) nodeId = args[++i];
            } else if (arg.startsWith("--difficulty=")) {
                difficulty = Integer.parseInt(arg.substring(13));
            } else if (arg.startsWith("-d=")) {
                difficulty = Integer.parseInt(arg.substring(3));
            } else if (arg.equals("--difficulty") || arg.equals("-d")) {
                if (i + 1 < args.length) difficulty = Integer.parseInt(args[++i]);
            } else if (arg.startsWith("--peer=")) {
                seedPeer = arg.substring(7);
            } else if (arg.equals("--peer")) {
                if (i + 1 < args.length) seedPeer = args[++i];
            } else if (arg.equals("--gui") || arg.equals("-g") || arg.equals("--javafx")) {
                useGui = true;
            } else if (arg.equals("--swing")) {
                useSwing = true;
            } else if (arg.equals("--bootstrap") || arg.equals("--seed") || arg.equals("-b")) {
                isBootstrap = true;
            } else if (arg.equals("--help") || arg.equals("-h")) {
                System.out.println("CÁCH SỬ DỤNG: java -jar my-blockchain.jar [TÙY CHỌN]");
                System.out.println("  --gui, -g, --javafx      Mở giao diện đồ họa JavaFX (Light Web3 Dashboard)");
                System.out.println("  --swing                  Mở giao diện đồ họa Java Swing (Legacy)");
                System.out.println("  --bootstrap, -b          Chạy chế độ Bootstrap Seed Node (trung tâm điều phối danh bạ)");
                System.out.println("  --port, -p <cổng>        Cổng P2P lắng nghe (mặc định: 8000)");
                System.out.println("  --node-id, -id <tên>     Định danh của node (mặc định: node-<port>)");
                System.out.println("  --difficulty, -d <số>    Độ khó PoW ban đầu (mặc định: 2)");
                System.out.println("  --peer <host:port>       Địa chỉ Peer ban đầu để kết nối (tùy chọn)");
                return;
            }
        }

        if (nodeId == null || nodeId.isBlank()) {
            nodeId = isBootstrap ? "seed-bootstrap" : "node-" + port;
        }

        try {
            BlockchainNode node = new BlockchainNode(nodeId, port, difficulty);

            if (seedPeer != null && !seedPeer.isBlank()) {
                String[] parts = seedPeer.split(":");
                String peerHost = parts[0];
                int peerPort = parts.length > 1 ? Integer.parseInt(parts[1]) : 8000;
                node.addSeedNode(peerHost, peerPort);
            } else if (!isBootstrap && port != 8000) {
                // Mặc định kết nối tới Bootstrap Seed Node chuẩn (:8000)
                node.addSeedNode("127.0.0.1", 8000);
            }

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                System.out.println("\nĐang tắt Blockchain Node an toàn...");
                node.close();
            }));

            node.start();

            if (isBootstrap) {
                System.out.println("======================================================================");
                System.out.println("   🌟 BLOCKCHAIN BOOTSTRAP / SEED NODE ĐANG HOẠT ĐỘNG (PORT " + node.getActualPort() + ") 🌟");
                System.out.println("======================================================================");
                System.out.println(" Node ID     : " + node.getNodeId());
                System.out.println(" P2P Port    : " + node.getActualPort());
                System.out.println(" Chiều cao   : " + node.getChainSize() + " blocks");
                System.out.println(" Tệp danh bạ : " + node.getPersistencePath());
                System.out.println(" Trạng thái  : Sẵn sàng phục vụ kết nối và chia sẻ danh bạ peers");
                System.out.println(" Nhấn Ctrl+C để dừng Bootstrap Node an toàn");
                System.out.println("======================================================================");

                while (node.isRunning()) {
                    try {
                        Thread.sleep(15000);
                        int peers = node.getActivePeers().size();
                        System.out.println("[BOOTSTRAP HEARTBEAT] Đang phục vụ " + peers + " peer(s) kết nối | Chiều cao chuỗi: " + node.getChainSize());
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            } else if (useSwing) {
                System.out.println("Đang khởi động giao diện đồ họa Java Swing (Legacy)...");
                BlockchainGui.launch(node);
            } else if (useGui) {
                System.out.println("Đang khởi động giao diện đồ họa JavaFX (Light Web3 Dashboard)...");
                BlockchainFxApp.launchApp(node);
            } else {
                NodeCli cli = new NodeCli(node);
                cli.run();
            }

        } catch (Exception e) {
            System.err.println("Khởi động Node thất bại: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
