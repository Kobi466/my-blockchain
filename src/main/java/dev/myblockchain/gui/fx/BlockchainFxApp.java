package dev.myblockchain.gui.fx;

import java.io.IOException;
import java.net.URL;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import dev.myblockchain.cli.BlockchainNode;

/**
 * Lớp khởi chạy ứng dụng đồ họa JavaFX (Bootstrap Stage).
 * Nạp giao diện FXML, áp dụng Style Sheet Light Mode và quản lý vòng đời đóng an toàn Node.
 */
public class BlockchainFxApp extends Application {

    private static BlockchainNode staticNode;
    private BlockchainFxController controller;

    /**
     * Điểm gọi tích hợp từ Main.java để khởi động giao diện JavaFX
     */
    public static void launchApp(BlockchainNode node) {
        staticNode = node;
        Application.launch(BlockchainFxApp.class);
    }

    @Override
    public void start(Stage primaryStage) throws IOException {
        URL fxmlUrl = getClass().getResource("/fxml/blockchain-view.fxml");
        if (fxmlUrl == null) {
            throw new IOException("Không tìm thấy tệp giao diện FXML tại /fxml/blockchain-view.fxml");
        }

        FXMLLoader loader = new FXMLLoader(fxmlUrl);
        Parent root = loader.load();

        controller = loader.getController();
        if (staticNode != null && controller != null) {
            controller.initData(staticNode);
        }

        Scene scene = new Scene(root, 1300, 840);

        URL cssUrl = getClass().getResource("/css/blockchain-light.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        String nodeTitle = (staticNode != null)
                ? String.format("My Blockchain Node - [%s:%d]", staticNode.getNodeId(), staticNode.getActualPort())
                : "My Blockchain Node - [JavaFX Web3 Dashboard]";

        primaryStage.setTitle(nodeTitle);
        primaryStage.setMinWidth(1080);
        primaryStage.setMinHeight(700);

        // Đảm bảo đóng ứng dụng và dọn dẹp kết nối an toàn khi người dùng nhấn nút tắt cửa sổ (X)
        primaryStage.setOnCloseRequest(e -> {
            if (controller != null) {
                controller.shutdown();
            }
            if (staticNode != null) {
                System.out.println("\nĐang tắt Blockchain Node an toàn từ JavaFX GUI...");
                staticNode.close();
            }
            Platform.exit();
            System.exit(0);
        });

        primaryStage.setScene(scene);
        primaryStage.show();
    }
}
