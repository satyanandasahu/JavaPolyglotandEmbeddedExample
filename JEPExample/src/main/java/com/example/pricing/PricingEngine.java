package com.example.pricing;

import java.util.Scanner;
import jep.Interpreter;
import jep.SharedInterpreter;

public class PricingEngine {

    public double calculateDiscount(double orderTotal, int itemCount, String ruleScript) {
        try (Interpreter interp = new SharedInterpreter()) {
            interp.set("order_total", orderTotal);
            interp.set("item_count", itemCount);
            interp.set("discount", 0.0);

            interp.exec(ruleScript);

            Object rawDiscount = interp.getValue("discount");
            if (!(rawDiscount instanceof Number number)) {
                throw new IllegalStateException(
                        "Rule script must set numeric variable 'discount', got: " + rawDiscount);
            }
            return number.doubleValue();
        }
    }

    public static void main(String[] args) {
        double orderTotal = 4500.0;
        int itemCount = 6;
        StringBuilder scriptBuilder = new StringBuilder();

        System.out.println("Available variables in Python: order_total (" + orderTotal + "), item_count (" + itemCount + "), discount (default 0.0)");
        System.out.println("Enter your Python rule script setting 'discount' (end with 'END' on its own line):");

        try (Scanner scanner = new Scanner(System.in)) {
            while (scanner.hasNextLine()) {
                String line = scanner.nextLine();
                if ("END".equals(line.trim())) {
                    break;
                }
                scriptBuilder.append(line).append(System.lineSeparator());
            }
        }

        String ruleScript = scriptBuilder.toString();
        if (ruleScript.isBlank()) {
            System.out.println("No rule script entered. Exiting.");
            return;
        }

        PricingEngine engine = new PricingEngine();
        double discount = engine.calculateDiscount(orderTotal, itemCount, ruleScript);
        double finalPrice = orderTotal - discount;

        System.out.printf("Order Total: %.2f%n", orderTotal);
        System.out.printf("Discount:    %.2f%n", discount);
        System.out.printf("Final Price: %.2f%n", finalPrice);
    }
}