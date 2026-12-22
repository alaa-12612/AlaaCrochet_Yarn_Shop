import javax.swing.SwingUtilities;
import service.CsvInventoryStorage;
import service.InventoryManager;
import service.ProductFactory;
import ui.MainFrame;

public class Maintest {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                ProductFactory productFactory = new ProductFactory();
                CsvInventoryStorage storage = new CsvInventoryStorage("inventory.csv", productFactory);
                InventoryManager inventory = new InventoryManager(storage);
                inventory.loadInventory(); 

MainFrame frame = new MainFrame(inventory, productFactory);

               
                frame.setLocationRelativeTo(null);
                frame.setVisible(true);

                System.out.println("UI launched successfully!");
            } catch (Exception e) {
                System.err.println("UI failed to launch: " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
}