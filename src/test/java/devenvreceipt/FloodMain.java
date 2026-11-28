package devenvreceipt;

/** Test helper process: prints far more output than a probe may capture, then a version line. */
public final class FloodMain {
    private FloodMain() {
    }

    public static void main(String[] args) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < 1000; i++) {
            line.append('x');
        }
        for (int i = 0; i < 500; i++) {
            System.out.println(line);
        }
        System.out.println("v9.9.9");
        System.out.println(System.getProperty("user.dir"));
    }
}
