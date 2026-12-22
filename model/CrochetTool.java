package model;

import java.util.Collections;
import java.util.List;

public class CrochetTool extends Product {

    public CrochetTool(int id, String name, double price, int stock) {
        super(id, name, price, stock);
    }

    @Override
    public String getCategory() {
        return "Tool";
    }

    @Override
    public String getDescription() {
        return getName();
    }

    @Override
    public List<String> getExtraFields() {
        return Collections.emptyList();
    }
}