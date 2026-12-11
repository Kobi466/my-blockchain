import java.nio.file.Path;

import dev.myblockchain.cli.BlockchainNode;
import dev.myblockchain.cli.NodeCli;
import dev.myblockchain.cli.NodeStorage;
import dev.myblockchain.gui.BlockchainGui;

public class Main {
    private static final int DEFAULT_CLI_DIFFICULTY = 6; // 6 số 0 hex (~16.7 triệu hash/block); chỉnh số này hoặc dùng -d <số>

    public static void main(String[] args) {
        int port = 8000;
        String nodeId = null;
        int difficulty = DEFAULT_CLI_DIFFICULTY;
        String seedPeer = null;
        boolean useGui = false;
        boolean isBootstrap = false;
        boolean enableLanDiscovery = true; // Mặc định tự động tìm kiếm Node trong mạng LAN (UDP Multicast)
        String externalHost = null;
        String dataDirArg = null;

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
            } else if (arg.startsWith("--external-host=")) {
                externalHost = arg.substring(16);
            } else if (arg.equals("--external-host")) {
                if (i + 1 < args.length) externalHost = args[++i];
            } else if (arg.startsWith("--data-dir=")) {
                dataDirArg = arg.substring(11);
            } else if (arg.equals("--data-dir")) {
                if (i + 1 < args.length) dataDirArg = args[++i];
            } else if (arg.equals("--lan")) {
                enableLanDiscovery = true;
            } else if (arg.equals("--no-lan")) {
                enableLanDiscovery = false;
            } else if (arg.equals("--gui") || arg.equals("-g")) {
                useGui = true;
            } else if (arg.equals("--bootstrap") || arg.equals("--seed") || arg.equals("-b")) {
                isBootstrap = true;
            } else if (arg.equals("--help") || arg.equals("-h")) {
                System.out.println("CÁCH SỬ DỤNG: java -jar my-blockchain.jar [TÙY CHỌN]");
                System.out.println("  --gui, -g                Mở giao diện đồ họa Java Swing");
                System.out.println("  --bootstrap, -b          Chạy chế độ Bootstrap Seed Node (trung tâm điều phối danh bạ)");
                System.out.println("  --port, -p <cổng>        Cổng P2P lắng nghe (mặc định: 8000)");
                System.out.println("  --node-id, -id <tên>     Định danh của node (mặc định: node-<port>-<id>)");
                System.out.println("  --difficulty, -d <số>    Độ khó PoW ban đầu (mặc định: " + DEFAULT_CLI_DIFFICULTY + ")");
                System.out.println("  --peer <host:port>       Địa chỉ Peer/Seed ban đầu để kết nối (tùy chọn)");
                System.out.println("  --no-lan                 Tắt tự động tìm kiếm Node trong mạng LAN (mặc định: bật)");
                System.out.println("  --external-host <host>   Địa chỉ IP quảng bá thủ công (mặc định tự nhận IP LAN)");
                System.out.println("  --data-dir <thư-mục>     Thư mục lưu bền vững ví/chuỗi/peers (mặc định: data/node-<port>)");
                return;
            }
        }

        try {
            Path dataDir = (dataDirArg != null && !dataDirArg.isBlank())
                    ? Path.of(dataDirArg)
                    : Path.of("data", isBootstrap ? "seed-bootstrap" : "node-" + port);

            if (nodeId == null || nodeId.isBlank()) {
                nodeId = NodeStorage.loadOrCreateNodeId(
                        dataDir,
                        isBootstrap ? "seed-bootstrap" : "node-" + port,
                        isBootstrap
                );
            }

            BlockchainNode node = new BlockchainNode(nodeId, port, difficulty, dataDir);
            node.setEnableLanDiscovery(enableLanDiscovery);
            if (externalHost != null && !externalHost.isBlank()) {
                node.setPublicHost(externalHost);
            }

            if (seedPeer != null && !seedPeer.isBlank()) {
                String[] parts = seedPeer.split(":");
                String peerHost = parts[0];
                int peerPort = parts.length > 1 ? Integer.parseInt(parts[1]) : 8000;
                node.addSeedNode(peerHost, peerPort);
            } else if (!isBootstrap && !enableLanDiscovery && port != 8000) {
                // Dự phòng khi tắt LAN Discovery: kết nối tới Bootstrap Seed Node local (:8000)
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
            } else if (useGui) {
                System.out.println("Đang khởi động giao diện đồ họa Java Swing...");
                BlockchainGui.launch(node);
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
