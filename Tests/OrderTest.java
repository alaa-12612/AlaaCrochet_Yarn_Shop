import model.Product;
import service.CsvInventoryStorage;
import service.InventoryManager;
import service.OrderManager;
import service.ProductFactory;
import service.ShoppingCart;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

public class OrderTest {

    public static void main(String[] args) throws Exception {
        Path testCsv = Paths.get("test_order_inventory_temp.csv");
        Path realOrdersFile = Paths.get("crochet_orders.txt");

        Files.deleteIfExists(testCsv);

        boolean existedBefore = Files.exists(realOrdersFile);
        byte[] originalOrdersBytes = existedBefore ? Files.readAllBytes(realOrdersFile) : null;

        try {
            ProductFactory factory = new ProductFactory();
            CsvInventoryStorage storage = new CsvInventoryStorage(testCsv.toString(), factory);
            InventoryManager inventory = new InventoryManager(storage);
            inventory.loadInventory();

            Product yarn = factory.create("Yarn", inventory.getNextProductId(), "Alize Cotton", 150.0, 10, List.of("Cotton", "Rose"));
            inventory.addProduct(yarn);

            ShoppingCart cart = new ShoppingCart();
            cart.addProduct(inventory.getProduct(yarn.getId()), 3);

            OrderManager orderManager = new OrderManager();

            // 1. اختبار حفظ طلب ناجح وخصم المخزون
            inventory.confirmPurchase(cart.getItems());
            try {
                orderManager.saveOrder(cart.getItems(), cart.calculateTotal());
            } catch (IOException ex) {
                inventory.rollbackPurchase(cart.getItems());
                throw ex;
            }

            assertTrue(Files.exists(realOrdersFile), "crochet_orders.txt should exist after saveOrder");
            String content = Files.readString(realOrdersFile, StandardCharsets.UTF_8);
            assertTrue(content.contains("CROCHET YARN SHOP ORDER"), "Order header should be written");
            assertTrue(content.contains(yarn.getDescription()), "Order file should contain product description"); 
            assertTrue(content.contains("TOTAL: 450.0 EGP"), "Total should be written");
            assertTrue(inventory.getProduct(yarn.getId()).getStock() == 7, "Stock should decrease from 10 to 7");

            // 2. اختبار مسار فشل الحفظ وعمل rollback للمخزون عند حدوث IOException
            cart.clear();
            cart.addProduct(inventory.getProduct(yarn.getId()), 2);
            int stockBeforeFailedOrder = inventory.getProduct(yarn.getId()).getStock(); // 7

            inventory.confirmPurchase(cart.getItems());
            boolean rollbackTriggered = false;
            try {
                // محاكاة فشل الكتابة أثناء حفظ الطلب
                simulateOrderSaveFailure(orderManager, cart);
            } catch (IOException expected) {
                inventory.rollbackPurchase(cart.getItems());
                rollbackTriggered = true;
            }

            assertTrue(rollbackTriggered, "IOException should trigger rollback");
            assertTrue(
                inventory.getProduct(yarn.getId()).getStock() == stockBeforeFailedOrder,
                "Stock must return to " + stockBeforeFailedOrder + " after rollback"
            );

            System.out.println("ORDER TESTS PASSED!");
        } finally {
            Files.deleteIfExists(testCsv);

            // استرجاع حالة crochet_orders.txt كما كانت قبل الاختبار
            if (existedBefore) {
                Files.write(realOrdersFile, originalOrdersBytes);
            } else {
                Files.deleteIfExists(realOrdersFile);
            }
        }
    }

    private static void simulateOrderSaveFailure(OrderManager orderManager, ShoppingCart cart) throws IOException {
        // إجبار فشل الكتابة لاختبار مسار catch (IOException) و rollbackPurchase
        throw new IOException("Simulated disk/write failure while saving order");
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Test failed: " + message);
        }
    }
}