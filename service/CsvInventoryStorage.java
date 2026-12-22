package service;

import model.Product;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public class CsvInventoryStorage {

    private static final String HEADER = "id,category,name,price,stock,material,color";

    private final Path path;
    private final ProductFactory factory;

    public CsvInventoryStorage(String fileName, ProductFactory factory) {
        this.path = Paths.get(fileName);
        this.factory = factory;
    }

    public List<Product> load() throws IOException {
        List<Product> result = new ArrayList<>();
        if (!Files.exists(path)) return result;

        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (i == 0 && line.startsWith("\uFEFF")) line = line.substring(1);
            if (line.trim().isEmpty() || line.trim().equalsIgnoreCase(HEADER)) continue;
            try {
                result.add(parseProduct(line));
            } catch (RuntimeException e) {
                throw new IOException("Line " + (i + 1) + " in " + path + " is invalid: " + e.getMessage());
            }
        }
        return result;
    }

    public void save(Collection<Product> products) throws IOException {
        List<Product> sorted = new ArrayList<>(products);
        sorted.sort(Comparator.comparingInt(Product::getId));

        try (BufferedWriter out = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            out.write(HEADER);
            out.newLine();
            for (Product p : sorted) {
                List<String> cols = new ArrayList<>(List.of(
                    String.valueOf(p.getId()),
                    p.getCategory(),
                    p.getName(),
                    String.valueOf(p.getPrice()),
                    String.valueOf(p.getStock())
                ));
                cols.addAll(p.getExtraFields());

                String row = cols.stream().map(this::escape).collect(Collectors.joining(","));
                out.write(row);
                out.newLine();
            }
        }
    }

    private Product parseProduct(String line) {
        List<String> c = parseCsvLine(line);
        if (c.size() < 5) throw new IllegalArgumentException("expected at least 5 columns");

        List<String> extra = new ArrayList<>();
        for (int i = 5; i < c.size(); i++) extra.add(c.get(i).trim());

        return factory.create(
            c.get(1).trim(),
            Integer.parseInt(c.get(0).trim()),
            c.get(2).trim(),
            Double.parseDouble(c.get(3).trim()),
            Integer.parseInt(c.get(4).trim()),
            extra
        );
    }

    private String escape(String v) {
        if (v == null) return "";
        String s = v.replace("\"", "\"\"");
        return (s.contains(",") || s.contains("\"") || s.contains("\n")) ? "\"" + s + "\"" : s;
    }

    private List<String> parseCsvLine(String line) {
        List<String> res = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"' && quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                sb.append('"');
                i++;
            } else if (ch == '"') {
                quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                res.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(ch);
            }
        }
        res.add(sb.toString());
        return res;
    }
}