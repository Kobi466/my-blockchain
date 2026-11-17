package dev.myblockchain.gui;

import java.net.URL;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BlockchainFxTest {

    @Test
    @DisplayName("BlockchainFx: Kiểm tra các tài nguyên FXML và CSS Light Theme tồn tại trên classpath")
    void testResourcesExist() {
        URL fxmlUrl = getClass().getResource("/fxml/blockchain-view.fxml");
        assertNotNull(fxmlUrl, "Tệp giao diện FXML phải tồn tại tại /fxml/blockchain-view.fxml");

        URL cssUrl = getClass().getResource("/css/blockchain-light.css");
        assertNotNull(cssUrl, "Tệp CSS Light Theme phải tồn tại tại /css/blockchain-light.css");
    }
}
