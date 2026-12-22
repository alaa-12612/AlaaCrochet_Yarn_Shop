import service.CsvInventoryStorage;
import service.InventoryManager;
import service.ProductFactory;
import ui.MainFrame;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public class CrochetYarnShop {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ProductFactory factory = new ProductFactory();
            InventoryManager inventory = new InventoryManager(new CsvInventoryStorage("inventory.csv", factory));

            try {
                inventory.loadInventory();
            } catch (RuntimeException e) {
                JOptionPane.showMessageDialog(null,
                    "Could not load inventory.csv:\n" + e.getMessage() + "\n\nThe application will close so your data is not overwritten.",
                    "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            new MainFrame(inventory, factory).setVisible(true);
        });
      
    }
}
