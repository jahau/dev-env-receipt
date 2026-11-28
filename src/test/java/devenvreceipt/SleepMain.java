package devenvreceipt;

/** Test helper process: sleeps far longer than any probe timeout. */
public final class SleepMain {
    private SleepMain() {
    }

    public static void main(String[] args) throws InterruptedException {
        Thread.sleep(60_000);
    }
}
