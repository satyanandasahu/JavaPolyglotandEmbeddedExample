import java.util.Scanner;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Value;

public class PricingEngine {

    public double calculateDiscount(String language, double orderTotal, int itemCount, String ruleScript) {
        try (Context context = Context.newBuilder(language).allowAllAccess(true).build()) {
            
			Value bindings = context.getBindings(language);
            bindings.putMember("order_total", orderTotal);
            bindings.putMember("item_count", itemCount);
            
			Value polyglot = context.getPolyglotBindings();
			polyglot.putMember("order_total", orderTotal);
			polyglot.putMember("item_count", itemCount);
			
			Value result = context.eval(language, ruleScript);
            return result.asDouble();
        }
    }

    public static void main(String[] args) {
		double orderTotal = 4500.0;
		int itemCount = 6;
		StringBuilder scriptBuilder = new StringBuilder();

		try (Scanner scanner = new Scanner(System.in)) {
			System.out.println("Choose your Polyglot - ruby, python, javascript");
			String language = scanner.nextLine().trim().toLowerCase();
			if (language.equalsIgnoreCase("javascript") || language.equalsIgnoreCase("js"))
				language = "js";

			System.out.println("Available variables in " + language + ": order_total (" + orderTotal + "), item_count (" + itemCount + ")");
			System.out.println("Enter your " + language + " rule script (end with 'END'):");

			while (scanner.hasNextLine()) {
				String line = scanner.nextLine();
				if ("END".equals(line.trim())) {
					break;
				}
				scriptBuilder.append(line).append(System.lineSeparator());
			}

			String ruleScript = scriptBuilder.toString();
			if (ruleScript.isBlank()) {
				System.out.println("No rule script entered. Exiting.");
				return;
			}

			try {
				PricingEngine engine = new PricingEngine();
				double discount = engine.calculateDiscount(language, orderTotal, itemCount, ruleScript);
				double finalPrice = orderTotal - discount;

				System.out.printf("Order Total: %.2f%n", orderTotal);
				System.out.printf("Discount:    %.2f%n", discount);
				System.out.printf("Final Price: %.2f%n", finalPrice);
			} catch (IllegalArgumentException e) {
				System.out.println("Unsupported language: " + language);
			}
		}
	}
}