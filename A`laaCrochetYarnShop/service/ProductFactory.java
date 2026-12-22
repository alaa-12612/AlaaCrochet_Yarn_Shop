package service;

import model.CrochetTool;
import model.Product;
import model.Yarn;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry of "category -> how to build it".
 * Adding a new product type = one new register(...) call
 */
public class ProductFactory {

    @FunctionalInterface
    public interface Creator {
        Product create(int id, String name, double price, int stock, List<String> extra);
    }

    private final Map<String, Creator> creators = new HashMap<>();

    public ProductFactory() {
        register("Yarn", (id, name, price, stock, extra) -> {
            if (extra.size() < 2 || extra.get(0).trim().isEmpty() || extra.get(1).trim().isEmpty()) {
                throw new IllegalArgumentException("Yarn needs material and color.");
            }
            return new Yarn(id, extra.get(0).trim(), extra.get(1).trim(), price, stock);
        });
        register("Tool", (id, name, price, stock, extra) -> {
            if (name == null || name.trim().isEmpty()) {
                throw new IllegalArgumentException("Tool needs a name.");
            }
            return new CrochetTool(id, name.trim(), price, stock);
        });
    }
    //ocp
    public void register(String category, Creator creator) {
        creators.put(category, creator);
    }

    public Product create(String category, int id, String name, double price, int stock, List<String> extra) {
        Creator creator = creators.get(category);
        if (creator == null) {
            throw new IllegalArgumentException("Unknown product category: " + category);
        }
        return creator.create(id, name, price, stock, extra);
    }
}
