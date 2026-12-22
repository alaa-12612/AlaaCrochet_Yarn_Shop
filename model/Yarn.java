package model;

import java.util.Arrays;
import java.util.List;

public class Yarn extends Product {

    private final String material;
    private final String color;

    public Yarn(int id, String material, String color, double price, int stock) {
        super(id, material + " Yarn - " + color, price, stock);
        this.material = material;
        this.color = color;
    }

    public String getMaterial() {
        return material;
    }

    public String getColor() {
        return color;
    }

    @Override
    public String getCategory() {
        return "Yarn";
    }

    @Override
    public String getDescription() {
        return material + " Yarn (" + color + ")";
        
    }

    @Override
    public List<String> getExtraFields() {
        return Arrays.asList(material, color);}
}