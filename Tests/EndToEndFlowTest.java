import model.Product;
import service.CsvInventoryStorage;
import service.InventoryManager;
import service.OrderManager;
import service.ProductFactory;
import service.ShoppingCart;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public class EndToEndFlowTest {

    public static void main(String[] args) throws Exception {
        // Use a temporary CSV file so production inventory stays untouched
        Path testCsv = Paths.get("test_e2e_inventory_temp.csv");
        Path realOrdersFile = Paths.get("crochet_orders.txt");

        Files.deleteIfExists(testCsv);

        // Backup existing orders file content if it already exists
        boolean hadOrdersFileBefore = Files.exists(realOrdersFile);
        byte[] previousOrdersBytes = hadOrdersFileBefore ? Files.readAllBytes(realOrdersFile) : null;

        try {
            // 1. Set up inventory with temporary CSV storage and load it
            ProductFactory factory = new ProductFactory();
            CsvInventoryStorage storage = new CsvInventoryStorage(testCsv.toString(), factory);
            InventoryManager inventory = new InventoryManager(storage);
            inventory.loadInventory();

            // 2. Add sample Yarn and Tool products with unique IDs
            int yarnId = inventory.getNextProductId();
            Product yarn = factory.create("Yarn", yarnId, "Cotton Gold", 110.0, 12, List.of("Cotton", "Mint"));
            inventory.addProduct(yarn);

            int hookId = inventory.getNextProductId();
            Product hook = factory.create("Tool", hookId, "Soft Grip Hook", 80.0, 6, List.of());
            inventory.addProduct(hook);

            // 3. Add items to the cart and verify total price (4*110 + 2*80 = 600.0)
            ShoppingCart cart = new ShoppingCart();
            cart.addProduct(inventory.getProduct(yarnId), 4);
            cart.addProduct(inventory.getProduct(hookId), 2);
            double expectedTotal = 600.0;
            assertTrue(cart.calculateTotal() == expectedTotal, "Expected cart total to be 600.0");

           // 4. Confirm purchase (memory only), then save files exactly like the SwingWorker does
OrderManager orderManager = new OrderManager();
inventory.confirmPurchase(cart.getItems());

try {
    inventory.saveInventory();                                   // save stock to the CSV
    orderManager.saveOrder(cart.getItems(), cart.calculateTotal());
} catch (Exception saveEx) {
    inventory.rollbackPurchase(cart.getItems());                 // give the stock back
    inventory.saveInventory();                                   // keep the file in sync
    throw saveEx;
}

            cart.clear();
            assertTrue(cart.isEmpty(), "Cart should be empty after checkout");
            assertTrue(Files.exists(realOrdersFile), "crochet_orders.txt should exist after saving order");

            String ordersContent = Files.readString(realOrdersFile, StandardCharsets.UTF_8);
            assertTrue(ordersContent.contains("TOTAL: 600.0 EGP"), "Order file should contain total 600.0 EGP");

            // 5. Reload inventory from the temporary CSV to verify stock persisted
            InventoryManager reloadedInventory = new InventoryManager(storage);
            reloadedInventory.loadInventory();

            System.out.println("In-memory yarn stock after purchase: " + inventory.getProduct(yarnId).getStock());
            System.out.println("In-memory hook stock after purchase: " + inventory.getProduct(hookId).getStock());

            Product reloadedYarn = reloadedInventory.getProduct(yarnId);
            Product reloadedHook = reloadedInventory.getProduct(hookId);

            System.out.println("Reloaded yarn stock from CSV: " + (reloadedYarn != null ? reloadedYarn.getStock() : -1));
            System.out.println("Reloaded hook stock from CSV: " + (reloadedHook != null ? reloadedHook.getStock() : -1));

            assertTrue(reloadedYarn != null && reloadedYarn.getStock() == 8, "Yarn stock should persist as 8 after reload");
            assertTrue(reloadedHook != null && reloadedHook.getStock() == 4, "Hook stock should persist as 4 after reload");

            System.out.println("END-TO-END FLOW TEST PASSED!");
        } finally {
            // Clean up temporary CSV and restore original orders file state
            Files.deleteIfExists(testCsv);

            if (hadOrdersFileBefore) {
                Files.write(realOrdersFile, previousOrdersBytes);
            } else {
                Files.deleteIfExists(realOrdersFile);
            }
        }
    }

    // Simple assertion helper
    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Test failed: " + message);
        }
    }
}