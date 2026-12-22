package service;

import model.CartItem;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class OrderManager {

    public void saveOrder(List<CartItem> items, double total) throws IOException {
        String date = LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        );

        try (PrintWriter writer = new PrintWriter(new FileWriter("crochet_orders.txt", true))) {
            writer.println("==================================");
            writer.println("CROCHET YARN SHOP ORDER");
            writer.println("Date: " + date);
            writer.println("----------------------------------");

            for (CartItem item : items) {
                writer.println(
                    item.getProduct().getDescription()
                    + " | Quantity: " + item.getQuantity()
                    + " | Price: " + item.getProduct().getPrice() + " EGP"
                    + " | Subtotal: " + item.getSubtotal() + " EGP"
                );
            }

            writer.println("----------------------------------");
            writer.println("TOTAL: " + total + " EGP");
            writer.println("==================================");
            writer.println();
        }
    }
}