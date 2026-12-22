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

public class CartEdgeCasesTest {

    public static void main(String[] args) throws Exception {
        // Use a temporary CSV file so real inventory data stays untouched
        Path testCsv = Paths.get("test_cart_edge_temp.csv");
        Files.deleteIfExists(testCsv);

        try {
            // Set up product factory, CSV storage, and inventory manager
            ProductFactory factory = new ProductFactory();
            CsvInventoryStorage storage = new CsvInventoryStorage(testCsv.toString(), factory);
            InventoryManager inventory = new InventoryManager(storage);
            inventory.loadInventory();

            // Create and add a sample yarn product with 6 units in stock
            Product yarn = factory.create(
                "Yarn",
                inventory.getNextProductId(),
                "Himalaya Dolphin",
                100.0,
                6,
                List.of("Chenille", "Baby Blue")
            );
            inventory.addProduct(yarn);

            ShoppingCart cart = new ShoppingCart();

            // 1. Add the same product twice and check that quantity and total accumulate
            cart.addProduct(yarn, 2);
            cart.addProduct(yarn, 3);
            assertTrue(getItemQuantity(cart, yarn.getId()) == 5, "Quantity should accumulate to 5");
            assertTrue(cart.calculateTotal() == 500.0, "Total should be 5 * 100.0 = 500.0");

            // Reject adding 2 more because 5 + 2 = 7 is greater than available stock (6)
            assertThrowsIllegalArgument(
                () -> cart.addProduct(yarn, 2),
                "Should reject when accumulated quantity exceeds available stock"
            );
            assertTrue(getItemQuantity(cart, yarn.getId()) == 5, "Quantity should stay 5 after rejected add");

            // 2. Verify adding to cart does not reduce stock, then test syncWithInventory
            assertTrue(inventory.getProduct(yarn.getId()).getStock() == 6, "Adding to cart alone should not deduct stock");

            // Update product stock to 3 and price to 120.0 in inventory
            Product reducedStockAndNewPrice = factory.create(
                "Yarn",
                yarn.getId(),
                "Himalaya Dolphin",
                120.0,
                3,
                List.of("Chenille", "Baby Blue")
            );
            inventory.updateProduct(reducedStockAndNewPrice);

            // Sync cart with updated stock and price
            boolean synced = cart.syncWithInventory(inventory);
            assertTrue(synced, "syncWithInventory should return true when stock/price changes");
            assertTrue(getItemQuantity(cart, yarn.getId()) == 3, "Cart quantity should clamp to new stock 3");
            assertTrue(cart.calculateTotal() == 360.0, "Cart total should update to 3 * 120.0 = 360.0");

            // 3. Remove items one by one until the last unit is removed
            cart.removeOne(yarn.getId()); // Quantity becomes 2
            cart.removeOne(yarn.getId()); // Quantity becomes 1
            assertTrue(getItemQuantity(cart, yarn.getId()) == 1, "Quantity should be 1 before removing last unit");
            assertTrue(!cart.isEmpty(), "Cart should not be empty while 1 unit remains");

            cart.removeOne(yarn.getId()); // Last unit removed -> product is removed from cart
            assertTrue(cart.isEmpty(), "Cart should be empty after removing the last unit with removeOne");
            assertTrue(cart.calculateTotal() == 0.0, "Total should be 0.0 when cart is empty");

            // Removing a product that is no longer in the cart should throw an error
            assertThrowsIllegalArgument(
                () -> cart.removeOne(yarn.getId()),
                "Should throw IllegalArgumentException when removing product no longer in cart"
            );

            System.out.println("CART EDGE CASES TESTS PASSED!");
        } finally {
            // Always delete the temporary CSV file after the test finishes
            Files.deleteIfExists(testCsv);
        }
    }

    // Helper to get the current quantity of a product in the cart
    private static int getItemQuantity(ShoppingCart cart, int productId) {
        for (CartItem item : cart.getItems()) {
            if (item.getProduct().getId() == productId) {
                return item.getQuantity();
            }
        }
        return 0;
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