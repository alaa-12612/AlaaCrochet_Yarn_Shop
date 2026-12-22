import model.CartItem;
import model.Product;
import service.CsvInventoryStorage;
import service.InventoryManager;
import service.ProductFactory;
import service.ShoppingCart;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public class LogicTest {

    public static void main(String[] args) throws Exception {
        // Use a temporary CSV file so real inventory data stays untouched
        Path testCsv = Paths.get("test_inventory_temp.csv");
        Files.deleteIfExists(testCsv);

        try {
            // Set up factory, CSV storage, and inventory manager
            ProductFactory factory = new ProductFactory();
            CsvInventoryStorage storage = new CsvInventoryStorage(testCsv.toString(), factory);
            InventoryManager inventory = new InventoryManager(storage);

            // 1. Load from a file that does not exist yet
            inventory.loadInventory();
            assertTrue(inventory.getAllProducts().isEmpty(), "Inventory should start empty");

            // 2. Add products and save them to the CSV file with distinct IDs
            int yarnId = inventory.getNextProductId();
            Product yarn1 = factory.create("Yarn", yarnId, "Soft Cotton", 120.0, 10, List.of("Cotton", "Cream"));
            inventory.addProduct(yarn1);

            int hookId = inventory.getNextProductId();
            Product hook1 = factory.create("Tool", hookId, "Ergonomic Hook", 75.0, 5, List.of());
            inventory.addProduct(hook1);

            System.out.println("Added products with IDs: yarn=" + yarn1.getId() + ", hook=" + hook1.getId());
            assertTrue(yarn1.getId() != hook1.getId(), "Product IDs must be distinct");
            assertTrue(Files.exists(testCsv), "Test CSV file should be created after save");

            // 3. Reload inventory from the same temporary CSV file
            InventoryManager reloadedInventory = new InventoryManager(storage);
            reloadedInventory.loadInventory();
            assertTrue(reloadedInventory.getAllProducts().size() == 2, "Should reload 2 products from CSV");

            // 4. Update one product and delete the other
            Product updatedYarn = factory.create("Yarn", yarn1.getId(), "Soft Cotton", 140.0, 8, List.of("Cotton", "Cream"));
            reloadedInventory.updateProduct(updatedYarn);
            assertTrue(reloadedInventory.getProduct(yarn1.getId()).getPrice() == 140.0, "Price should be updated");

            reloadedInventory.deleteProduct(hook1.getId());
            assertTrue(reloadedInventory.getAllProducts().size() == 1, "Should have 1 product after delete");

            // 5. Test adding, removing, and calculating totals in ShoppingCart
            ShoppingCart cart = new ShoppingCart();
            assertTrue(cart.isEmpty(), "Cart should start empty");

            cart.addProduct(reloadedInventory.getProduct(yarn1.getId()), 3);
            assertTrue(cart.calculateTotal() == 420.0, "Cart total should be 3 * 140.0 = 420.0");

            cart.removeOne(yarn1.getId());
            assertTrue(cart.calculateTotal() == 280.0, "Cart total after removeOne should be 2 * 140.0 = 280.0");

            // 6. Test confirming a purchase (stock drops) and rolling it back (stock returns)
            reloadedInventory.confirmPurchase(cart.getItems());
            assertTrue(reloadedInventory.getProduct(yarn1.getId()).getStock() == 6, "Stock should drop from 8 to 6");

            reloadedInventory.rollbackPurchase(cart.getItems());
            assertTrue(reloadedInventory.getProduct(yarn1.getId()).getStock() == 8, "Stock should return to 8 after rollback");

            // 7. Verify purchasing more than available stock is rejected
            boolean rejectedOverStock = false;
            try {
                reloadedInventory.confirmPurchase(List.of(
                    new CartItem(reloadedInventory.getProduct(yarn1.getId()), 50)
                ));
            } catch (IllegalStateException expected) {
                rejectedOverStock = true;
            }
            assertTrue(rejectedOverStock, "Should reject purchase exceeding available stock");

            // 8. Verify syncWithInventory clears deleted products from the cart
            reloadedInventory.deleteProduct(yarn1.getId());
            boolean changed = cart.syncWithInventory(reloadedInventory);
            assertTrue(changed, "syncWithInventory should report change when product is deleted");
            assertTrue(cart.isEmpty(), "Cart should become empty when its only product is deleted");

            // 9. Verify invalid prices, negative stock, and invalid cart quantities are rejected
            Product validTarget = reloadedInventory.getProduct(hook1.getId());
            if (validTarget == null) {
                validTarget = factory.create("Tool", reloadedInventory.getNextProductId(), "Steel Hook", 50.0, 4, List.of());
                reloadedInventory.addProduct(validTarget);
            }

            assertThrowsIllegalArgument(() -> {
                Product zeroPrice = factory.create("Tool", reloadedInventory.getNextProductId(), "Zero Price Tool", 0.0, 3, List.of());
                reloadedInventory.addProduct(zeroPrice);
            }, "Should reject zero price");

            assertThrowsIllegalArgument(() -> {
                Product negativePrice = factory.create("Tool", reloadedInventory.getNextProductId(), "Negative Price Tool", -25.0, 3, List.of());
                reloadedInventory.addProduct(negativePrice);
            }, "Should reject negative price");

            assertThrowsIllegalArgument(() -> {
                Product negativeStock = factory.create("Tool", reloadedInventory.getNextProductId(), "Negative Stock Tool", 60.0, -3, List.of());
                reloadedInventory.addProduct(negativeStock);
            }, "Should reject negative stock");

            final Product cartProduct = validTarget;
            assertThrowsIllegalArgument(() -> cart.addProduct(cartProduct, 0), "Should reject zero quantity in cart");
            assertThrowsIllegalArgument(() -> cart.addProduct(cartProduct, -2), "Should reject negative quantity in cart");

            System.out.println("ALL LOGIC TESTS PASSED!");
        } finally {
            // Always clean up the temporary CSV file
            Files.deleteIfExists(testCsv);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    // Helper to check that an action throws IllegalArgumentException
    private static void assertThrowsIllegalArgument(ThrowingRunnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        } catch (Exception e) {
            throw new AssertionError("Test failed (" + message + "): expected IllegalArgumentException but got " + e);
        }
        throw new AssertionError("Test failed (" + message + "): expected IllegalArgumentException to be thrown");
    }

    // Simple assertion helper
    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Test failed: " + message);
        }
    }
}